package app.printnest.print.net

import app.printnest.core.model.Ieee1284DeviceId
import app.printnest.core.model.LanguageDetector
import app.printnest.core.model.LanguageGuess
import app.printnest.core.model.PrinterAlert
import app.printnest.core.model.PrinterState
import app.printnest.core.model.PrinterStatus
import app.printnest.core.model.SupplyLevel
import java.io.IOException

data class Identified(val makeAndModel: String, val language: LanguageGuess, val color: Boolean?, val supplies: List<SupplyLevel>, val status: PrinterStatus)

/** Learns what a port 9100 or LPD printer is by reading SNMP values. Nothing is ever sent to its print port. */
object NetworkIdentifier {

    fun identify(client: SnmpClient): Identified? = try {
        val deviceId = (client.get(SnmpClient.DEVICE_ID) as? SnmpValue.Text)?.string?.let(Ieee1284DeviceId::parse)
        val description = (client.get(SnmpClient.DEVICE_DESCRIPTION) as? SnmpValue.Text)?.string
        if (deviceId == null && description == null) null else describe(client, deviceId, description.orEmpty())
    } catch (_: IOException) {
        // No SNMP on this printer. The caller then asks the user for the language.
        null
    }

    private fun describe(client: SnmpClient, deviceId: Ieee1284DeviceId?, description: String): Identified {
        val names = deviceId?.commandSets.orEmpty().ifEmpty {
            client.walk(SnmpClient.INTERPRETERS).filterIsInstance<SnmpValue.Text>().map { it.string }
        }
        val supplies = supplies(client)
        val colourSupply = supplies.any { s -> listOf("cyan", "magenta", "yellow", "tri-color", "tri-colour").any { it in s.name.lowercase() } }
        val language = LanguageDetector.fromCommandSets(names.flatMap { n -> listOf(n) + n.split(' ', ',').filter { it.length > 2 } })
        return Identified(
            deviceId?.makeAndModel?.ifBlank { null } ?: description.substringBefore(';').substringBefore(',').trim(),
            language, if (supplies.isEmpty()) null else colourSupply, supplies, status(client, supplies),
        )
    }

    fun status(client: SnmpClient, supplies: List<SupplyLevel> = emptyList()): PrinterStatus {
        val state = when ((client.get(SnmpClient.PRINTER_STATUS) as? SnmpValue.Number)?.value) {
            3L -> PrinterState.READY
            4L, 5L -> PrinterState.BUSY
            else -> PrinterState.UNKNOWN
        }
        val bits = (client.get(SnmpClient.ERROR_STATE) as? SnmpValue.Text)?.bytes.orEmpty()
        return PrinterStatus(state, alerts(bits), supplies)
    }

    /** hrPrinterDetectedErrorState: the first bit is the highest bit of the first byte. */
    internal fun alerts(bits: List<Byte>): List<PrinterAlert> {
        val order = listOf(
            PrinterAlert.PAPER_LOW, PrinterAlert.PAPER_OUT, PrinterAlert.INK_LOW, PrinterAlert.INK_EMPTY, PrinterAlert.DOOR_OPEN,
            PrinterAlert.PAPER_JAM, PrinterAlert.PAUSED, PrinterAlert.OTHER, PrinterAlert.TRAY_MISSING,
        )
        return order.filterIndexed { i, _ -> (bits.getOrElse(i / 8) { 0 }.toInt() and (0x80 shr (i % 8))) != 0 }.sortedByDescending { it.blocking }
    }

    private fun supplies(client: SnmpClient): List<SupplyLevel> {
        val names = client.walk(SnmpClient.SUPPLY_NAMES).filterIsInstance<SnmpValue.Text>().map { it.string }
        if (names.isEmpty()) return emptyList()
        val max = client.walk(SnmpClient.SUPPLY_MAX).filterIsInstance<SnmpValue.Number>().map { it.value }
        val level = client.walk(SnmpClient.SUPPLY_LEVEL).filterIsInstance<SnmpValue.Number>().map { it.value }
        return names.mapIndexed { i, name ->
            val top = max.getOrElse(i) { -1 }
            val now = level.getOrElse(i) { -1 }
            SupplyLevel(name, colour(name), if (top > 0 && now >= 0) (now * 100 / top).toInt().coerceIn(0, 100) else null)
        }
    }

    private fun colour(name: String): String? {
        val n = name.lowercase()
        return when {
            "cyan" in n -> "#00AEEF"
            "magenta" in n -> "#EC008C"
            "yellow" in n -> "#FFD400"
            "black" in n -> "#231F20"
            else -> null
        }
    }
}
