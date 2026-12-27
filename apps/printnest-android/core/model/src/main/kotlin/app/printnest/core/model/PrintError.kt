package app.printnest.core.model

/** Every failure a person can meet, in plain words, with something to do next. */
sealed class PrintError(val title: String, val message: String, val nextStep: String, val canRetry: Boolean = true) {

    data class PrinterUnreachable(val address: String) : PrintError(
        "Printer not found",
        "PrintNest could not connect to $address.",
        "Check that the printer is switched on and that this phone is on the same Wi-Fi network.",
    )

    data class ConnectionRefused(val address: String) : PrintError(
        "Connection refused",
        "The device at $address is there, but it does not accept this kind of connection.",
        "Open the printer details and run the connection check to find a port that works.",
    )

    data object Timeout : PrintError(
        "The printer stopped answering",
        "The connection was open but no reply came in time.",
        "Wake the printer, wait a few seconds and try again.",
    )

    data object ConnectionLost : PrintError(
        "Connection lost",
        "The printer disconnected while the job was being sent.",
        "Check the cable, Bluetooth or Wi-Fi and send the job again.",
    )

    data class HostBasedPrinter(val language: String) : PrintError(
        "This printer needs its own driver",
        "It only accepts a private language ($language), which no general app can produce.",
        "Use the maker's print service in the Android print dialog, save as PDF, or share the file to the maker's app.",
        canRetry = false,
    )

    data class NoSharedFormat(val formats: List<String>) : PrintError(
        "No shared format",
        "The printer does not list PDF, PWG Raster, Apple Raster or JPEG.",
        "Use the Android print dialog, save as PDF, or share the file to another app.",
        canRetry = false,
    )

    data object UnknownLanguage : PrintError(
        "Printer language not known",
        "The printer did not say which language it understands, so nothing was sent.",
        "Open the printer details, choose a language and print the one-page test.",
        canRetry = false,
    )

    data class PrinterRejectedJob(val detail: String) : PrintError(
        "The printer refused the job",
        detail.ifBlank { "The printer did not accept these settings." },
        "Try a different paper size or quality, or print with the default settings.",
    )

    data class PrinterNeedsAttention(val alert: PrinterAlert) : PrintError(
        alert.label,
        "The printer is waiting for you before it can go on.",
        "Fix this at the printer. The job continues by itself when the printer is ready.",
    )

    data object PrinterPaused : PrintError(
        "The printer is busy",
        "It is not taking more data at the moment.",
        "Check its lights, the paper and the ink. The job goes on by itself when the printer is ready.",
    )

    data class ScannerProblem(val problem: String, val help: String) : PrintError("The scan did not work", problem, help)

    data object PasswordNeeded : PrintError(
        "This PDF is locked",
        "The file needs a password before it can be opened.",
        "Enter the password to continue. It is used on this phone only and is not saved.",
    )

    data object WrongPassword : PrintError(
        "That password did not work",
        "The file is still locked.",
        "Check capital letters and try again.",
    )

    data object PrintingNotAllowed : PrintError(
        "Printing is not allowed",
        "The author of this PDF has switched printing off.",
        "Ask the author for a copy that can be printed.",
        canRetry = false,
    )

    data class CorruptFile(val name: String) : PrintError(
        "This file cannot be read",
        "$name is damaged or incomplete, or it is not the type its name says it is.",
        "Download it again, or open it in the app that made it and save a new copy.",
        canRetry = false,
    )

    data class UnsupportedFile(val name: String) : PrintError(
        "This file type is not supported",
        "PrintNest cannot open $name.",
        "Open the file in an app that supports it, choose Print there and pick PrintNest.",
        canRetry = false,
    )

    data object NoLetters : PrintError(
        "No letters found",
        "PrintNest could not read any letters in this file. It knows English letters and digits, not Malayalam.",
        "Try a sharper scan, or turn the pages into pictures instead.",
        canRetry = false,
    )

    data object FileGone : PrintError(
        "The file is no longer available",
        "The copy made for this job has been removed.",
        "Open the original file again and print it.",
        canRetry = false,
    )

    data object NotHandedOver : PrintError(
        "The file could not be opened",
        "The app that keeps this file did not hand it over.",
        "Open the file there once, for example to finish its download, and then choose it here again.",
        canRetry = false,
    )

    data object StorageFull : PrintError(
        "The phone is full",
        "There is not enough free storage to prepare this document.",
        "Delete something you no longer need, or clear the copies in the settings of PrintNest, and try again.",
    )

    data object BluetoothOff : PrintError(
        "Bluetooth is off",
        "The printer is connected with Bluetooth.",
        "Switch Bluetooth on and try again.",
    )

    data object UsbPermissionDenied : PrintError(
        "USB access not allowed",
        "Android needs your permission before an app can use a USB printer.",
        "Try again and choose Allow in the message that appears.",
    )

    data object UsbUnplugged : PrintError(
        "USB printer not connected",
        "The printer is not on the cable, or it is switched off.",
        "Connect the cable and switch the printer on. On some phones OTG has to be switched on in Settings first.",
    )

    data object UsbSwitchedOff : PrintError(
        "The USB cable is switched off",
        "PrintNest leaves the cable alone, because its switch on the first page is off.",
        "Switch USB cable (OTG) on, on the first page of PrintNest, and try again.",
    )

    data object UsbInUse : PrintError(
        "Another app has the printer",
        "A USB printer listens to one app at a time.",
        "Close the other printing app. If that does not help, pull the cable out, plug it in again and choose PrintNest.",
    )

    data class PermissionMissing(val what: String) : PrintError(
        "Permission needed",
        "PrintNest needs access to $what for this printer.",
        "Open the printer again and allow access when asked.",
    )

    data object CertificateChanged : PrintError(
        "Printer identity changed",
        "The security certificate is not the one saved for this printer. It may have been reset, or another device may be using its address.",
        "If you reset or replaced the printer, open its details and choose Trust again.",
        canRetry = false,
    )

    data class InvalidPageRange(val token: String) : PrintError(
        "Check the page range",
        "\"$token\" does not match the pages in this document.",
        "Use a form such as 1-3,5.",
        canRetry = false,
    )

    data object Interrupted : PrintError(
        "The job was interrupted",
        "PrintNest was closed before the job was finished, so part of it may have printed.",
        "Check the pages at the printer, then print again if any are missing.",
    )

    data object PrinterRemoved : PrintError(
        "Printer not saved any more",
        "The printer for this job has been removed from PrintNest.",
        "Open the document again and choose another printer.",
        canRetry = false,
    )

    data object NotEnoughMemory : PrintError(
        "Not enough memory",
        "This page is too large to prepare on this phone at this quality.",
        "Choose Normal or Draft quality and try again.",
    )

    data class Unexpected(val detail: String) : PrintError(
        "Something went wrong",
        detail.ifBlank { "The job could not be finished." },
        "Try again. If it happens every time, close PrintNest and open it again.",
    )
}

class PrintException(val error: PrintError, cause: Throwable? = null) : Exception("${error.title}: ${error.message}", cause)
