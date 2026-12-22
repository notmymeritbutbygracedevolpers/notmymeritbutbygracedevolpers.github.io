package app.printnest.core.model

/**
 * Life of a print job.
 *
 * SENT is the honest end state for connections that cannot confirm paper came out
 * (port 9100, LPD, Bluetooth, USB). PRINTED is only used when an IPP printer reports it.
 */
enum class JobState(val label: String, val finished: Boolean) {
    QUEUED("Waiting", false),
    PREPARING("Preparing pages", false),
    SENDING("Sending", false),
    PRINTING("Printing", false),
    NEEDS_ATTENTION("Needs attention", false),
    SENT("Sent", true),
    PRINTED("Printed", true),
    CANCELLED("Cancelled", true),
    FAILED("Failed", true),
    ;

    fun canMoveTo(next: JobState): Boolean = next in TRANSITIONS.getValue(this)

    companion object {
        private val TRANSITIONS: Map<JobState, Set<JobState>> = mapOf(
            QUEUED to setOf(PREPARING, CANCELLED, FAILED),
            PREPARING to setOf(SENDING, CANCELLED, FAILED),
            SENDING to setOf(PRINTING, NEEDS_ATTENTION, SENT, PRINTED, CANCELLED, FAILED),
            PRINTING to setOf(NEEDS_ATTENTION, SENT, PRINTED, CANCELLED, FAILED),
            NEEDS_ATTENTION to setOf(SENDING, PRINTING, SENT, PRINTED, CANCELLED, FAILED),
            // A finished job can only go back to the queue, which is what Retry and Reprint do.
            SENT to setOf(QUEUED),
            PRINTED to setOf(QUEUED),
            CANCELLED to setOf(QUEUED),
            FAILED to setOf(QUEUED),
        )
    }
}

data class PrintJob(
    val id: Long,
    val title: String,
    val printerId: String,
    val printerName: String,
    val documentPath: String,
    val pageCount: Int,
    val settings: PrintSettings,
    val state: JobState,
    val sheetsDone: Int = 0,
    val sheetsTotal: Int = 0,
    val errorTitle: String = "",
    val errorMessage: String = "",
    val errorNextStep: String = "",
    /** False when trying again cannot help, for example because the file is gone. */
    val canRetry: Boolean = true,
    val format: String = "",
    val createdAt: Long = 0,
    val finishedAt: Long = 0,
) {
    val progress: Float get() = if (sheetsTotal <= 0) 0f else (sheetsDone.toFloat() / sheetsTotal).coerceIn(0f, 1f)
}
