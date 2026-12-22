package app.printnest.print.ipp

import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.EOFException
import java.io.IOException
import java.io.InputStream

class IppFormatException(message: String) : IOException(message)

/** Writes IPP messages in the RFC 8010 binary form. */
object IppEncoder {
    fun encode(message: IppMessage): ByteArray {
        val buffer = ByteArrayOutputStream(512)
        val out = DataOutputStream(buffer)
        out.writeByte(message.versionMajor)
        out.writeByte(message.versionMinor)
        out.writeShort(message.code)
        out.writeInt(message.requestId)
        for (group in message.groups) {
            out.writeByte(group.tag)
            for (attribute in group.attributes) writeAttribute(out, attribute.name, attribute.values)
        }
        out.writeByte(IppTag.END)
        out.flush()
        return buffer.toByteArray()
    }

    private fun writeAttribute(out: DataOutputStream, name: String, values: List<IppValue>) {
        values.forEachIndexed { index, value -> writeValue(out, if (index == 0) name else "", value) }
    }

    private fun writeValue(out: DataOutputStream, name: String, value: IppValue) {
        when (value) {
            is IppValue.IntValue -> header(out, value.tag, name, 4).also { out.writeInt(value.value) }
            is IppValue.BoolValue -> header(out, IppTag.BOOLEAN, name, 1).also { out.writeByte(if (value.value) 1 else 0) }
            is IppValue.TextValue -> writeText(out, name, value)
            is IppValue.Resolution -> {
                header(out, IppTag.RESOLUTION, name, 9)
                out.writeInt(value.x)
                out.writeInt(value.y)
                out.writeByte(if (value.dpi) 3 else 4)
            }
            is IppValue.Range -> {
                header(out, IppTag.RANGE, name, 8)
                out.writeInt(value.low)
                out.writeInt(value.high)
            }
            is IppValue.Collection -> {
                header(out, IppTag.BEGIN_COLLECTION, name, 0)
                for (member in value.members) {
                    val memberName = member.name.toByteArray(Charsets.UTF_8)
                    header(out, IppTag.MEMBER_NAME, "", memberName.size)
                    out.write(memberName)
                    member.values.forEach { writeValue(out, "", it) }
                }
                header(out, IppTag.END_COLLECTION, "", 0)
            }
            is IppValue.Bytes -> {
                header(out, value.tag, name, value.value.size)
                out.write(value.value.toByteArray())
            }
            is IppValue.Empty -> header(out, value.tag, name, 0)
        }
    }

    private fun writeText(out: DataOutputStream, name: String, value: IppValue.TextValue) {
        val text = value.value.toByteArray(Charsets.UTF_8)
        val language = value.language
        if (language == null) {
            header(out, value.tag, name, text.size)
            out.write(text)
            return
        }
        val lang = language.toByteArray(Charsets.UTF_8)
        val tag = if (value.tag == IppTag.NAME) IppTag.NAME_WITH_LANGUAGE else IppTag.TEXT_WITH_LANGUAGE
        header(out, tag, name, lang.size + text.size + 4)
        out.writeShort(lang.size)
        out.write(lang)
        out.writeShort(text.size)
        out.write(text)
    }

    private fun header(out: DataOutputStream, tag: Int, name: String, valueLength: Int) {
        require(valueLength <= MAX_VALUE) { "IPP value is too long: $valueLength bytes" }
        val bytes = name.toByteArray(Charsets.UTF_8)
        out.writeByte(tag)
        out.writeShort(bytes.size)
        out.write(bytes)
        out.writeShort(valueLength)
    }

    private const val MAX_VALUE = 0x7FFF
}

/** Reads IPP messages. Any malformed input ends in [IppFormatException], never in a crash or endless loop. */
object IppDecoder {
    fun decode(bytes: ByteArray): IppMessage = decode(bytes.inputStream())

    fun decode(input: InputStream): IppMessage {
        val data = DataInputStream(input)
        return try {
            readMessage(data)
        } catch (e: EOFException) {
            throw IppFormatException("The IPP message ended too early").apply { initCause(e) }
        }
    }

    private fun readMessage(data: DataInputStream): IppMessage {
        val major = data.readUnsignedByte()
        val minor = data.readUnsignedByte()
        if (major !in 1..2) throw IppFormatException("Not an IPP message (version $major.$minor)")
        val code = data.readUnsignedShort()
        val requestId = data.readInt()
        val groups = ArrayList<IppGroup>()
        var tag = data.readUnsignedByte()
        var total = 0
        while (tag != IppTag.END) {
            if (!IppTag.isDelimiter(tag)) throw IppFormatException("Expected a group, found tag 0x${tag.toString(16)}")
            val groupTag = tag
            val attributes = ArrayList<IppAttribute>()
            tag = data.readUnsignedByte()
            while (!IppTag.isDelimiter(tag)) {
                if (++total > MAX_ATTRIBUTES) throw IppFormatException("Too many attributes")
                val name = readString(data)
                val value = readValue(data, tag, 0)
                if (name.isEmpty()) {
                    val last = attributes.removeLastOrNull() ?: throw IppFormatException("A value came before any attribute name")
                    attributes += last.copy(values = last.values + value)
                } else {
                    attributes += IppAttribute(name, value)
                }
                tag = data.readUnsignedByte()
            }
            groups += IppGroup(groupTag, attributes)
        }
        return IppMessage(code, requestId, groups, major, minor)
    }

    private fun readValue(data: DataInputStream, tag: Int, depth: Int): IppValue {
        val length = data.readUnsignedShort()
        if (tag == IppTag.BEGIN_COLLECTION) {
            skip(data, length)
            return readCollection(data, depth + 1)
        }
        val raw = ByteArray(length)
        data.readFully(raw)
        return decodeValue(tag, raw)
    }

    private fun decodeValue(tag: Int, raw: ByteArray): IppValue {
        val d = DataInputStream(raw.inputStream())
        return when {
            tag in IppTag.UNSUPPORTED_VALUE..0x1F -> IppValue.Empty(tag)
            (tag == IppTag.INTEGER || tag == IppTag.ENUM) && raw.size == 4 -> IppValue.IntValue(d.readInt(), tag)
            tag == IppTag.BOOLEAN && raw.size == 1 -> IppValue.BoolValue(raw[0].toInt() != 0)
            tag == IppTag.RESOLUTION && raw.size == 9 -> {
                val x = d.readInt()
                val y = d.readInt()
                IppValue.Resolution(x, y, d.readUnsignedByte() == 3)
            }
            tag == IppTag.RANGE && raw.size == 8 -> IppValue.Range(d.readInt(), d.readInt())
            tag == IppTag.TEXT_WITH_LANGUAGE || tag == IppTag.NAME_WITH_LANGUAGE -> {
                val lang = readString(d)
                val text = readString(d)
                IppValue.TextValue(text, if (tag == IppTag.NAME_WITH_LANGUAGE) IppTag.NAME else IppTag.TEXT, lang)
            }
            tag in 0x40..0x5F -> IppValue.TextValue(String(raw, Charsets.UTF_8), tag)
            else -> IppValue.Bytes(raw.toList(), tag)
        }
    }

    private fun readCollection(data: DataInputStream, depth: Int): IppValue.Collection {
        if (depth > MAX_DEPTH) throw IppFormatException("Collections are nested too deeply")
        val members = ArrayList<IppAttribute>()
        while (true) {
            val tag = data.readUnsignedByte()
            readString(data)
            when (tag) {
                IppTag.END_COLLECTION -> {
                    skip(data, data.readUnsignedShort())
                    return IppValue.Collection(members.filter { it.values.isNotEmpty() })
                }
                IppTag.MEMBER_NAME -> members += IppAttribute(readString(data), emptyList())
                else -> {
                    if (IppTag.isDelimiter(tag)) throw IppFormatException("A collection was not closed")
                    val value = readValue(data, tag, depth)
                    val last = members.removeLastOrNull() ?: throw IppFormatException("A collection value has no name")
                    members += last.copy(values = last.values + value)
                }
            }
        }
    }

    private fun readString(data: DataInputStream): String {
        val length = data.readUnsignedShort()
        val raw = ByteArray(length)
        data.readFully(raw)
        return String(raw, Charsets.UTF_8)
    }

    private fun skip(data: DataInputStream, length: Int) = data.readFully(ByteArray(length))

    private const val MAX_ATTRIBUTES = 20_000
    private const val MAX_DEPTH = 16
}
