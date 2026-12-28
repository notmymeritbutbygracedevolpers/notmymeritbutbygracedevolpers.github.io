package app.printnest.feature.hub

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.printnest.core.hub.Ages
import app.printnest.core.hub.Cover
import app.printnest.core.hub.Money
import app.printnest.core.hub.Motor
import app.printnest.core.hub.MotorAsk
import app.printnest.core.hub.MotorRates
import app.printnest.core.hub.MotorResult
import app.printnest.core.hub.Wheels
import app.printnest.core.parts.start
import app.printnest.core.policy.Day
import app.printnest.core.ui.BigButton
import app.printnest.core.ui.Glyph
import app.printnest.core.ui.Mishaps
import app.printnest.core.ui.Note
import app.printnest.core.ui.Panel
import app.printnest.core.ui.Pill
import app.printnest.core.ui.Pills
import app.printnest.core.ui.SectionTitle
import app.printnest.core.ui.Stepper
import app.printnest.core.ui.SwitchLine
import app.printnest.core.ui.ToolRow
import app.printnest.core.ui.TopBar
import app.printnest.hub.data.HubPrefs
import app.printnest.hub.data.today
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlin.math.roundToLong
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import app.printnest.core.ui.R as Ui

/** Months and days in words, for example "1 month, 12 days". */
@Composable
private fun span(months: Int, days: Int): String = listOfNotNull(
    if (months == 0) null else if (months == 1) stringResource(R.string.hub_1_month) else stringResource(R.string.hub_months, months), if (days == 0 && months > 0) null else if (days == 1) stringResource(R.string.hub_1_day) else stringResource(R.string.hub_days_2, days),
).joinToString(", ")

/** An exact age for a proposal form: today, or on any other day. */
@Composable
fun AgeScreen(onBack: () -> Unit) {
    var birth by rememberSaveable { mutableStateOf("") }
    var on by rememberSaveable { mutableStateOf("") }
    val born = Day.parse(birth)
    val day = Day.parse(on) ?: today()
    Scaffold(topBar = { TopBar(stringResource(R.string.hub_age), onBack) }, containerColor = MaterialTheme.colorScheme.background) { inside ->
        Column(Modifier.fillMaxSize().padding(inside).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            DayField(stringResource(R.string.hub_date_birth), born, { birth = it?.iso.orEmpty() }, Modifier.fillMaxWidth())
            DayField(stringResource(R.string.hub_age_day), day, { on = it?.iso.orEmpty() }, Modifier.fillMaxWidth())
            val age = born?.let { Ages.of(it, day) }
            if (born != null && age == null) Note(stringResource(R.string.hub_date_birth_lies_after_other), warning = true)
            if (age != null && born != null) {
                Panel(padding = 18.dp, container = MaterialTheme.colorScheme.primaryContainer) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        for ((n, name) in listOf(age.years to stringResource(R.string.hub_years), age.months to stringResource(R.string.hub_months_2), age.days to stringResource(R.string.hub_days))) Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("$n", style = MaterialTheme.typography.displayMedium, fontWeight = FontWeight.Bold)
                            Text(name, style = MaterialTheme.typography.titleMedium)
                        }
                    }
                }
                Panel(padding = 16.dp) {
                    for ((name, value) in listOf(
                        stringResource(R.string.hub_age_insurance_nearest_birthday) to stringResource(R.string.hub_years_2, age.nearest), stringResource(R.string.hub_born) to age.weekday, stringResource(R.string.hub_next_birthday) to "${age.nextBirthday.words()}, ${stringResource(R.string.hub_years_2, age.turning)}",
                        stringResource(R.string.hub_until_then) to span(age.untilMonths, age.untilDays), stringResource(R.string.hub_months_3) to "${age.allMonths}", stringResource(R.string.hub_weeks) to "${age.weeks}", stringResource(R.string.hub_days_3) to "${age.allDays}",
                        stringResource(R.string.hub_18_years_old) to Ages.turns(born, 18).words(), stringResource(R.string.hub_60_years_old) to Ages.turns(born, 60).words(),
                    )) Row { Text(name, Modifier.weight(0.55f), color = MaterialTheme.colorScheme.onSurfaceVariant); Text(value, Modifier.weight(0.45f), fontWeight = FontWeight.SemiBold) }
                }
            }
        }
    }
}

@HiltViewModel
class PremiumViewModel @Inject constructor(private val prefs: HubPrefs) : ViewModel(Mishaps.scope()) {
    val rates: StateFlow<MotorRates> = prefs.motorRates.map { MotorRates.read(it) }.stateIn(viewModelScope, SharingStarted.Eagerly, MotorRates())

    fun set(rates: MotorRates) {
        viewModelScope.launch { prefs.setMotorRates(rates.words()) }
    }
}

/** An estimate of a motor premium, to be told on the phone at once. */
@Composable
fun PremiumScreen(onBack: () -> Unit, viewModel: PremiumViewModel = hiltViewModel()) {
    val rates by viewModel.rates.collectAsStateWithLifecycle()
    var a by remember { mutableStateOf(MotorAsk(idv = 0)) }
    var size by rememberSaveable { mutableStateOf("1197") }
    var price by rememberSaveable { mutableStateOf(0L) }
    var correcting by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val ask = a.copy(size = size.toIntOrNull() ?: 0)
    val result = Motor.work(ask, rates)
    val words = words(ask, result)
    Scaffold(
        topBar = { TopBar(stringResource(R.string.hub_motor_premium), onBack) { IconButton({ correcting = true }) { Glyph(Ui.drawable.ic_tune, label = stringResource(R.string.hub_prices_tax)) } } },
        bottomBar = {
            Surface(color = MaterialTheme.colorScheme.surfaceContainer, shadowElevation = 12.dp) {
                Row(Modifier.navigationBarsPadding().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.hub_together_tax), style = MaterialTheme.typography.labelMedium)
                        Text(Money.rupees(result.total * 100), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                    }
                    IconButton({ context.copy(words) }) { Glyph(Ui.drawable.ic_content_copy, label = stringResource(R.string.hub_copy)) }
                    BigButton(stringResource(R.string.hub_send), { context.start(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, words), null)) }, icon = Ui.drawable.ic_send)
                }
            }
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { inside ->
        Column(Modifier.fillMaxSize().padding(inside).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Pills(Wheels.entries, a.wheels, { a = a.copy(wheels = it); size = if (it == Wheels.BIKE) "110" else "1197" }, { it.label })
            Pills(Cover.entries, a.cover, { a = a.copy(cover = it) }, { it.label })
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                WordField(if (a.electric) stringResource(R.string.hub_motor_kw) else stringResource(R.string.hub_engine_cc), size, { t -> size = t.filter { it.isDigit() }.take(5) }, Modifier.weight(1f), type = KeyboardType.Number)
                Pill(stringResource(R.string.hub_electric), a.electric) { a = a.copy(electric = !a.electric); size = if (a.electric) "30" else if (a.wheels == Wheels.BIKE) "110" else "1197" }
            }
            Stepper(a.years.toInt(), { a = a.copy(years = it.toDouble()) }, 0..25, stringResource(R.string.hub_age_vehicle_years))
            Pills(listOf(false, true), a.bigCity, { a = a.copy(bigCity = it) }, { if (it) stringResource(R.string.hub_registered_big_city) else stringResource(R.string.hub_everywhere_else) })
            if (a.cover != Cover.LIABILITY) {
                SectionTitle(stringResource(R.string.hub_own_damage))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    MoneyField(stringResource(R.string.hub_insured_value_idv), a.idv * 100, { a = a.copy(idv = it / 100) }, Modifier.weight(1f))
                    MoneyField(stringResource(R.string.hub_price_when_new), price * 100, { price = it / 100; if (price > 0) a = a.copy(idv = Motor.value(price, a.years)) }, Modifier.weight(1f))
                }
                Text(stringResource(R.string.hub_insured_value_follows_from_price), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(stringResource(R.string.hub_no_claim_bonus), style = MaterialTheme.typography.titleMedium)
                ToolRow { Motor.BONUS.forEach { b -> Pill("$b %", a.noClaim == b) { a = a.copy(noClaim = b) } } }
                Text(stringResource(R.string.hub_discount_company), style = MaterialTheme.typography.titleMedium)
                ToolRow { listOf(0, 20, 30, 40, 50, 60, 70, 80).forEach { d -> Pill("$d %", a.discount.toInt() == d) { a = a.copy(discount = d.toDouble()) } } }
                SwitchLine(stringResource(R.string.hub_zero_depreciation), a.zeroDep, { a = a.copy(zeroDep = it) }, subtitle = stringResource(R.string.hub_counted_value, "0.4"))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    MoneyField(stringResource(R.string.hub_other_add_ons), a.otherAddOns * 100, { a = a.copy(otherAddOns = it / 100) }, Modifier.weight(1f))
                    MoneyField(stringResource(R.string.hub_value_gas_kit), a.gasKit * 100, { a = a.copy(gasKit = it / 100) }, Modifier.weight(1f))
                }
            }
            if (a.cover != Cover.DAMAGE) {
                SectionTitle(stringResource(R.string.hub_third_party_persons))
                SwitchLine(stringResource(R.string.hub_accident_cover_owner), a.ownerAccident, { a = a.copy(ownerAccident = it) })
                SwitchLine(stringResource(R.string.hub_paid_driver), a.paidDriver, { a = a.copy(paidDriver = it) })
                Stepper(a.passengers, { a = a.copy(passengers = it) }, 0..9, stringResource(R.string.hub_passengers_accident_cover))
            }
            Panel(padding = 16.dp) {
                result.items.forEach { i -> Row { Text(i.label, Modifier.weight(1f)); Text(Money.rupees((i.rupees * 100).roundToLong()), fontWeight = FontWeight.Medium) } }
                Row { Text(stringResource(R.string.hub_tax_gst, plain(rates.tax)), Modifier.weight(1f)); Text(Money.rupees((result.tax * 100).roundToLong()), fontWeight = FontWeight.Medium) }
                Row { Text(stringResource(R.string.hub_total), Modifier.weight(1f), fontWeight = FontWeight.Bold); Text(Money.rupees(result.total * 100), fontWeight = FontWeight.Bold) }
            }
            Note(stringResource(R.string.hub_estimate_portal_insurer_gives_binding), icon = Ui.drawable.ic_info)
        }
        if (correcting) RatesSheet(rates, { correcting = false }, viewModel::set)
    }
}

private fun plain(v: Double): String = if (v == Math.rint(v)) v.toLong().toString() else v.toString()

private fun words(ask: MotorAsk, result: MotorResult): String = buildString {
    appendLine("${ask.wheels.label}, ${ask.size} ${if (ask.electric) "kW" else "cc"}, ${ask.cover.label}")
    if (ask.cover != Cover.LIABILITY && ask.idv > 0) appendLine("Insured value: ${Money.rupees(ask.idv * 100)}")
    if (ask.cover != Cover.LIABILITY && ask.noClaim > 0) appendLine("No claim bonus: ${ask.noClaim} %")
    append("Premium with tax: ${Money.rupees(result.total * 100)} (estimate)")
}

internal fun Context.copy(text: String) = getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("PrintNest", text))

/** The notified prices change from time to time. Everything that was typed here counts from now on. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RatesSheet(start: MotorRates, onDismiss: () -> Unit, onSave: (MotorRates) -> Unit) {
    var r by remember { mutableStateOf(start) }
    var tax by rememberSaveable { mutableStateOf(plain(start.tax)) }
    ModalBottomSheet(onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(horizontal = 16.dp).padding(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(stringResource(R.string.hub_prices_tax), style = MaterialTheme.typography.headlineSmall)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                WordField(stringResource(R.string.hub_tax_gst_percent), tax, { t -> tax = t; t.toDoubleOrNull()?.takeIf { it in 0.0..100.0 }?.let { r = r.copy(tax = it) } }, Modifier.weight(1f), type = KeyboardType.Decimal)
                MoneyField(stringResource(R.string.hub_owner_accident), r.ownerAccident * 100, { r = r.copy(ownerAccident = it / 100) }, Modifier.weight(1f))
            }
            Prices(stringResource(R.string.hub_cars_third_party), "cc", r.car) { r = r.copy(car = it) }
            Prices(stringResource(R.string.hub_two_wheelers_third_party), "cc", r.bike) { r = r.copy(bike = it) }
            Prices(stringResource(R.string.hub_electric_cars_third_party), "kW", r.electricCar) { r = r.copy(electricCar = it) }
            Prices(stringResource(R.string.hub_electric_two_wheelers_third_party), "kW", r.electricBike) { r = r.copy(electricBike = it) }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                BigButton(stringResource(R.string.hub_as_was), { r = MotorRates(); tax = plain(r.tax) }, Modifier.weight(1f), tonal = true)
                BigButton(stringResource(R.string.hub_save), { onSave(r); onDismiss() }, Modifier.weight(1f), icon = Ui.drawable.ic_check)
            }
        }
    }
}

@Composable
private fun Prices(title: String, unit: String, list: List<Pair<Int, Long>>, onChange: (List<Pair<Int, Long>>) -> Unit) {
    Text(title, style = MaterialTheme.typography.titleMedium)
    list.chunked(2).forEachIndexed { row, pair ->
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            pair.forEachIndexed { i, (to, price) ->
                val at = row * 2 + i
                MoneyField(if (to == MotorRates.ANY) stringResource(R.string.hub_larger) else stringResource(R.string.hub_up, to, unit), price * 100, { v -> onChange(list.mapIndexed { k, old -> if (k == at) to to v / 100 else old }) }, Modifier.weight(1f))
            }
            if (pair.size == 1) Box(Modifier.weight(1f))
        }
    }
}
