package app.printnest.print.ipp

/** Value and delimiter tags from RFC 8010. */
object IppTag {
    const val OPERATION = 0x01
    const val JOB = 0x02
    const val END = 0x03
    const val PRINTER = 0x04
    const val UNSUPPORTED = 0x05

    const val UNSUPPORTED_VALUE = 0x10
    const val UNKNOWN = 0x12
    const val NO_VALUE = 0x13
    const val INTEGER = 0x21
    const val BOOLEAN = 0x22
    const val ENUM = 0x23
    const val OCTET_STRING = 0x30
    const val DATE_TIME = 0x31
    const val RESOLUTION = 0x32
    const val RANGE = 0x33
    const val BEGIN_COLLECTION = 0x34
    const val TEXT_WITH_LANGUAGE = 0x35
    const val NAME_WITH_LANGUAGE = 0x36
    const val END_COLLECTION = 0x37
    const val TEXT = 0x41
    const val NAME = 0x42
    const val KEYWORD = 0x44
    const val URI = 0x45
    const val URI_SCHEME = 0x46
    const val CHARSET = 0x47
    const val LANGUAGE = 0x48
    const val MIME_TYPE = 0x49
    const val MEMBER_NAME = 0x4A

    fun isDelimiter(tag: Int): Boolean = tag < 0x10
}

object IppOperation {
    const val PRINT_JOB = 0x0002
    const val VALIDATE_JOB = 0x0004
    const val CREATE_JOB = 0x0005
    const val SEND_DOCUMENT = 0x0006
    const val CANCEL_JOB = 0x0008
    const val GET_JOB_ATTRIBUTES = 0x0009
    const val GET_JOBS = 0x000A
    const val GET_PRINTER_ATTRIBUTES = 0x000B
    const val IDENTIFY_PRINTER = 0x003C
}

sealed interface IppValue {
    data class IntValue(val value: Int, val tag: Int = IppTag.INTEGER) : IppValue
    data class BoolValue(val value: Boolean) : IppValue
    data class TextValue(val value: String, val tag: Int, val language: String? = null) : IppValue
    data class Resolution(val x: Int, val y: Int, val dpi: Boolean = true) : IppValue
    data class Range(val low: Int, val high: Int) : IppValue
    data class Collection(val members: List<IppAttribute>) : IppValue
    data class Bytes(val value: List<Byte>, val tag: Int) : IppValue

    /** Out-of-band values such as `no-value` and `unknown`. */
    data class Empty(val tag: Int) : IppValue
}

data class IppAttribute(val name: String, val values: List<IppValue>) {
    constructor(name: String, value: IppValue) : this(name, listOf(value))

    val strings: List<String> get() = values.mapNotNull { (it as? IppValue.TextValue)?.value }
    val ints: List<Int> get() = values.mapNotNull { (it as? IppValue.IntValue)?.value }
    val collections: List<IppValue.Collection> get() = values.filterIsInstance<IppValue.Collection>()
}

data class IppGroup(val tag: Int, val attributes: List<IppAttribute>) {
    private val byName: Map<String, IppAttribute> by lazy { attributes.associateBy { it.name } }

    operator fun get(name: String): IppAttribute? = byName[name]
    fun string(name: String): String? = this[name]?.strings?.firstOrNull()
    fun strings(name: String): List<String> = this[name]?.strings.orEmpty()
    fun int(name: String): Int? = this[name]?.ints?.firstOrNull()
    fun boolean(name: String): Boolean? = (this[name]?.values?.firstOrNull() as? IppValue.BoolValue)?.value
}

data class IppMessage(
    /** Operation id in a request, status code in a response. */
    val code: Int,
    val requestId: Int,
    val groups: List<IppGroup>,
    val versionMajor: Int = 2,
    val versionMinor: Int = 0,
) {
    val isSuccess: Boolean get() = code in 0..0xFF
    fun group(tag: Int): IppGroup? = groups.firstOrNull { it.tag == tag }
    val statusMessage: String get() = group(IppTag.OPERATION)?.string("status-message").orEmpty()
}

object IppStatus {
    const val OK = 0x0000
    const val CLIENT_ERROR_NOT_FOUND = 0x0406
    const val CLIENT_ERROR_DOCUMENT_FORMAT = 0x040A
    const val CLIENT_ERROR_ATTRIBUTES = 0x040B
    const val CLIENT_ERROR_AUTHENTICATED = 0x0402
    const val CLIENT_ERROR_FORBIDDEN = 0x0403
    const val SERVER_ERROR_OPERATION = 0x0501
    const val SERVER_ERROR_VERSION = 0x0503
    const val SERVER_ERROR_NOT_ACCEPTING = 0x0506
    const val SERVER_ERROR_BUSY = 0x0507

    fun describe(code: Int): String = when (code) {
        in 0..0xFF -> "Accepted"
        0x0400 -> "The printer could not read the request."
        0x0401, CLIENT_ERROR_AUTHENTICATED, CLIENT_ERROR_FORBIDDEN -> "The printer asks for a sign-in or does not allow this phone to print."
        0x0404 -> "The printer cannot do this job right now."
        CLIENT_ERROR_NOT_FOUND -> "The printer does not know this address. Check the path, for example ipp/print."
        0x0408 -> "The document is too large for the printer."
        CLIENT_ERROR_DOCUMENT_FORMAT -> "The printer does not accept this document format."
        CLIENT_ERROR_ATTRIBUTES -> "The printer does not support one of the chosen settings."
        0x0411 -> "The printer could not read the document."
        0x0500 -> "The printer reported an internal error."
        SERVER_ERROR_OPERATION -> "The printer does not support this request."
        SERVER_ERROR_VERSION -> "The printer uses a different IPP version."
        0x0504, 0x0502 -> "The printer has a hardware problem or is not available."
        SERVER_ERROR_NOT_ACCEPTING -> "The printer is not accepting jobs. Check its panel."
        SERVER_ERROR_BUSY -> "The printer is busy. Try again in a moment."
        else -> "The printer answered with code 0x${code.toString(16).padStart(4, '0')}."
    }
}
