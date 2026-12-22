package app.printnest.print.net

import app.printnest.core.model.ConnectionType
import app.printnest.core.model.LanguageGuess
import app.printnest.core.model.OutputFormat
import app.printnest.core.model.PrinterEndpoint
import app.printnest.print.ipp.IppGroup
import app.printnest.print.ipp.IppMapping
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import java.io.IOException
import java.net.InetAddress
import java.net.UnknownHostException

enum class CheckStep(val label: String) {
    ADDRESS("Find the address"),
    PORT("Open the connection"),
    PROTOCOL("Talk to the printer"),
    FORMAT("Agree on a format"),
}

enum class CheckOutcome { RUNNING, PASS, WARN, FAIL, SKIPPED }

data class CheckResult(val step: CheckStep, val outcome: CheckOutcome, val detail: String)

/** Walks through a network connection one step at a time and says where it stops. Nothing is printed. */
class ConnectionCheck(private val endpoint: PrinterEndpoint, private val pinned: String?) {

    fun run(): Flow<CheckResult> = flow {
        for (step in CheckStep.entries) {
            emit(CheckResult(step, CheckOutcome.RUNNING, ""))
            val result = when (step) {
                CheckStep.ADDRESS -> address()
                CheckStep.PORT -> port()
                CheckStep.PROTOCOL -> protocol()
                CheckStep.FORMAT -> format()
            }
            emit(result)
            if (result.outcome == CheckOutcome.FAIL) {
                CheckStep.entries.drop(step.ordinal + 1).forEach { emit(CheckResult(it, CheckOutcome.SKIPPED, "Not checked")) }
                return@flow
            }
        }
    }.flowOn(Dispatchers.IO)

    private var attributes: IppGroup? = null
    private var identified: Identified? = null

    private fun address(): CheckResult = try {
        val found = InetAddress.getByName(endpoint.host.trim('[', ']')).hostAddress.orEmpty()
        CheckResult(CheckStep.ADDRESS, CheckOutcome.PASS, found)
    } catch (_: UnknownHostException) {
        CheckResult(CheckStep.ADDRESS, CheckOutcome.FAIL, "No device called ${endpoint.host} was found on this network.")
    }

    private fun port(): CheckResult = try {
        TcpLinkFactory(endpoint.host, endpoint.port).open().close()
        CheckResult(CheckStep.PORT, CheckOutcome.PASS, "Port ${endpoint.port} is open")
    } catch (e: IOException) {
        CheckResult(CheckStep.PORT, CheckOutcome.FAIL, ErrorMapper.map(e, endpoint.displayAddress).message)
    }

    private fun protocol(): CheckResult {
        if (!endpoint.isIpp) {
            identified = NetworkIdentifier.identify(SnmpClient(endpoint.host))
            val model = identified?.makeAndModel
            return if (model.isNullOrBlank()) {
                CheckResult(CheckStep.PROTOCOL, CheckOutcome.WARN, "The port is open. ${endpoint.type.label} gives no answer, and the printer does not share its details.")
            } else {
                CheckResult(CheckStep.PROTOCOL, CheckOutcome.PASS, model)
            }
        }
        return try {
            val client = IppSessions.client(endpoint, IppSessions.links(endpoint, pinned) {})
            attributes = client.getPrinterAttributes()
            CheckResult(CheckStep.PROTOCOL, CheckOutcome.PASS, "IPP answered: ${attributes?.string("printer-make-and-model") ?: "printer"}")
        } catch (e: IOException) {
            CheckResult(CheckStep.PROTOCOL, CheckOutcome.FAIL, ErrorMapper.map(e, endpoint.displayAddress).message)
        }
    }

    private fun format(): CheckResult {
        val group = attributes
        if (endpoint.type == ConnectionType.RAW_9100 || endpoint.type == ConnectionType.LPD || group == null) return directFormat()
        val caps = IppMapping.capabilities(group)
        val best = listOf(OutputFormat.PDF, OutputFormat.PWG_RASTER, OutputFormat.URF, OutputFormat.JPEG).firstOrNull { caps.supportsFormat(it.mime) }
        return if (best != null) {
            CheckResult(CheckStep.FORMAT, CheckOutcome.PASS, "Pages will be sent as ${best.label}")
        } else {
            CheckResult(CheckStep.FORMAT, CheckOutcome.FAIL, "The printer lists: ${caps.formats.joinToString().ifBlank { "nothing" }}. PrintNest can use none of these.")
        }
    }

    private fun directFormat(): CheckResult = when (val guess = identified?.language) {
        is LanguageGuess.Known -> CheckResult(CheckStep.FORMAT, CheckOutcome.PASS, "The printer reports ${guess.language.label}")
        is LanguageGuess.HostBased -> CheckResult(CheckStep.FORMAT, CheckOutcome.FAIL, "It only accepts a private language (${guess.name}).")
        else -> CheckResult(CheckStep.FORMAT, CheckOutcome.WARN, "The language is not known. Choose it in the printer details and print the test page.")
    }
}
