package app.printnest.print.ipp

import app.printnest.core.model.LinkFactory
import java.io.IOException
import java.io.OutputStream
import java.util.concurrent.atomic.AtomicInteger

/** Raised when a printer answers with an IPP error status. */
class IppStatusException(val status: Int, val detail: String) :
    IOException(if (detail.isBlank()) IppStatus.describe(status) else "${IppStatus.describe(status)} ($detail)")

data class IppJobStatus(
    val state: Int,
    val reasons: List<String>,
    val message: String,
    val sheetsCompleted: Int,
) {
    val isFinished: Boolean get() = state >= STATE_CANCELED

    companion object {
        const val STATE_PENDING = 3
        const val STATE_HELD = 4
        const val STATE_PROCESSING = 5
        const val STATE_STOPPED = 6
        const val STATE_CANCELED = 7
        const val STATE_ABORTED = 8
        const val STATE_COMPLETED = 9
    }
}

/**
 * IPP client for one printer. [printerUri] is the `ipp://` address used inside messages,
 * [path] the HTTP path it is posted to.
 */
class IppClient(
    links: LinkFactory,
    private val printerUri: String,
    private val path: String,
    hostHeader: String,
    private val userName: String = "PrintNest",
) {
    private val http = HttpOverLink(links, hostHeader)
    private val nextId = AtomicInteger(1)

    /** Version 1.1 is used after a printer refuses 2.0. */
    @Volatile private var minorVersion: Pair<Int, Int> = 2 to 0

    fun getPrinterAttributes(requested: List<String> = PRINTER_ATTRIBUTES): IppGroup {
        val response = try {
            send(IppOperation.GET_PRINTER_ATTRIBUTES, listOf(keywords("requested-attributes", requested)))
        } catch (e: IppStatusException) {
            // Some older printers refuse a list that names attributes they do not know.
            if (e.status !in RETRY_WITHOUT_LIST) throw e
            send(IppOperation.GET_PRINTER_ATTRIBUTES, listOf(keywords("requested-attributes", listOf("all"))))
        }
        return response.group(IppTag.PRINTER) ?: IppGroup(IppTag.PRINTER, emptyList())
    }

    fun validateJob(title: String, format: String, jobAttributes: List<IppAttribute>): IppMessage =
        send(IppOperation.VALIDATE_JOB, listOf(jobName(title), mime(format)), jobAttributes)

    /** Sends a whole document in one request and returns the job id. */
    fun printJob(title: String, format: String, jobAttributes: List<IppAttribute>, document: (OutputStream) -> Unit): Int {
        val response = send(IppOperation.PRINT_JOB, listOf(jobName(title), mime(format)), jobAttributes, document)
        return jobId(response)
    }

    fun createJob(title: String, jobAttributes: List<IppAttribute>): Int =
        jobId(send(IppOperation.CREATE_JOB, listOf(jobName(title)), jobAttributes))

    fun sendDocument(jobId: Int, format: String, last: Boolean, document: (OutputStream) -> Unit) {
        val attributes = listOf(
            IppAttribute("job-id", IppValue.IntValue(jobId)),
            userName(),
            mime(format),
            IppAttribute("last-document", IppValue.BoolValue(last)),
        )
        send(IppOperation.SEND_DOCUMENT, attributes, emptyList(), document, addUser = false)
    }

    fun getJobStatus(jobId: Int): IppJobStatus {
        val requested = listOf("job-state", "job-state-reasons", "job-state-message", "job-media-sheets-completed", "job-impressions-completed")
        val response = send(
            IppOperation.GET_JOB_ATTRIBUTES,
            listOf(IppAttribute("job-id", IppValue.IntValue(jobId)), userName(), keywords("requested-attributes", requested)),
            addUser = false,
        )
        val job = response.group(IppTag.JOB) ?: throw IOException("The printer did not describe the job")
        return IppJobStatus(
            state = job.int("job-state") ?: IppJobStatus.STATE_PROCESSING,
            reasons = job.strings("job-state-reasons"),
            message = job.string("job-state-message").orEmpty(),
            sheetsCompleted = job.int("job-media-sheets-completed") ?: job.int("job-impressions-completed") ?: 0,
        )
    }

    fun cancelJob(jobId: Int) {
        send(IppOperation.CANCEL_JOB, listOf(IppAttribute("job-id", IppValue.IntValue(jobId)), userName()), addUser = false)
    }

    /** Makes the printer flash or beep, where it can. */
    fun identify() {
        send(IppOperation.IDENTIFY_PRINTER, emptyList())
    }

    private fun send(
        operation: Int,
        operationAttributes: List<IppAttribute>,
        jobAttributes: List<IppAttribute> = emptyList(),
        document: ((OutputStream) -> Unit)? = null,
        addUser: Boolean = true,
    ): IppMessage {
        val first = exchange(operation, operationAttributes, jobAttributes, document, addUser)
        val versionRefused = first.code == IppStatus.SERVER_ERROR_VERSION && minorVersion == 2 to 0
        val response = if (versionRefused) {
            minorVersion = 1 to 1
            exchange(operation, operationAttributes, jobAttributes, document, addUser)
        } else {
            first
        }
        if (!response.isSuccess) throw IppStatusException(response.code, response.statusMessage)
        return response
    }

    private fun exchange(
        operation: Int,
        operationAttributes: List<IppAttribute>,
        jobAttributes: List<IppAttribute>,
        document: ((OutputStream) -> Unit)?,
        addUser: Boolean,
    ): IppMessage {
        val requestId = nextId.getAndIncrement()
        // The order of the first attributes is fixed by RFC 8011: charset, language, target, then the user.
        val operationGroup = buildList {
            add(IppAttribute("attributes-charset", IppValue.TextValue("utf-8", IppTag.CHARSET)))
            add(IppAttribute("attributes-natural-language", IppValue.TextValue("en", IppTag.LANGUAGE)))
            add(IppAttribute("printer-uri", IppValue.TextValue(printerUri, IppTag.URI)))
            if (addUser) add(userName())
            addAll(operationAttributes)
        }
        val groups = buildList {
            add(IppGroup(IppTag.OPERATION, operationGroup))
            if (jobAttributes.isNotEmpty()) add(IppGroup(IppTag.JOB, jobAttributes))
        }
        val request = IppEncoder.encode(IppMessage(operation, requestId, groups, minorVersion.first, minorVersion.second))
        val response = http.post(path, CONTENT_TYPE) { out ->
            out.write(request)
            document?.invoke(out)
        }
        if (response.status != 200) throw HttpStatusException(response.status, httpMessage(response.status))
        return IppDecoder.decode(response.body)
    }

    private fun jobId(response: IppMessage): Int =
        response.group(IppTag.JOB)?.int("job-id") ?: throw IOException("The printer did not return a job number")

    private fun userName() = IppAttribute("requesting-user-name", IppValue.TextValue(userName, IppTag.NAME))
    private fun jobName(title: String) = IppAttribute("job-name", IppValue.TextValue(limitUtf8(title.ifBlank { "Document" }, MAX_NAME), IppTag.NAME))
    private fun mime(format: String) = IppAttribute("document-format", IppValue.TextValue(format, IppTag.MIME_TYPE))
    private fun keywords(name: String, values: List<String>) = IppAttribute(name, values.map { IppValue.TextValue(it, IppTag.KEYWORD) })

    companion object {
        const val CONTENT_TYPE = "application/ipp"
        private const val MAX_NAME = 255
        private val RETRY_WITHOUT_LIST = setOf(0x0400, IppStatus.CLIENT_ERROR_ATTRIBUTES)

        /** Cuts text to a byte limit without splitting a character. */
        internal fun limitUtf8(text: String, maxBytes: Int): String {
            var end = text.length
            while (text.substring(0, end).toByteArray(Charsets.UTF_8).size > maxBytes) {
                end--
                if (end > 0 && Character.isHighSurrogate(text[end - 1])) end--
            }
            return text.substring(0, end)
        }

        private fun httpMessage(status: Int): String = when (status) {
            401, 403 -> "The printer asks for a sign-in or does not allow this phone to print."
            404 -> "The printer does not know this address. Check the path, for example ipp/print."
            426 -> "The printer only accepts secure connections. Add it as a secure (IPPS) printer."
            in 500..599 -> "The printer reported an internal error ($status)."
            else -> "The printer answered with HTTP status $status."
        }

        val PRINTER_ATTRIBUTES: List<String> = listOf(
            "printer-make-and-model", "printer-name", "printer-info", "printer-location", "printer-uuid", "printer-state", "printer-state-reasons",
            "printer-state-message", "printer-is-accepting-jobs", "document-format-supported", "media-supported",
            "media-ready", "media-col-ready", "media-col-database", "media-default", "media-source-supported", "media-type-supported",
            "media-left-margin-supported", "media-top-margin-supported", "media-right-margin-supported", "media-bottom-margin-supported",
            "color-supported", "print-color-mode-supported", "sides-supported", "copies-supported", "page-ranges-supported",
            "printer-resolution-supported", "print-quality-supported", "operations-supported", "urf-supported",
            "pwg-raster-document-resolution-supported", "pwg-raster-document-type-supported", "pwg-raster-document-sheet-back",
            "marker-names", "marker-levels", "marker-colors", "printer-supply", "printer-device-id", "ipp-versions-supported",
        )
    }
}
