package io.github.iammhador.vehicledocsdue.ui

import android.content.Context
import android.telephony.TelephonyManager
import androidx.appcompat.app.AppCompatDelegate
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import androidx.core.os.LocaleListCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.iammhador.vehicledocsdue.R
import io.github.iammhador.vehicledocsdue.data.*
import io.github.iammhador.vehicledocsdue.domain.*
import java.time.LocalDate

@Composable
fun ArtPicture(art: Art, colour: Color, modifier: Modifier) = Canvas(modifier) {
    val k = minOf(size.width / 176f, size.height / 104f)
    translate(size.width / 2, size.height * 0.93f) { scale(k, k, Offset.Zero) { vehicle(art, colour, 12f, false) } }
}

/** The usual use and fuel of a type, so the right papers are offered. Both can be changed. */
fun usualUse(type: String) = if (type in setOf("taxi", "bus", "schoolbus", "truck", "tanker", "cng", "autorickshaw", "erickshaw", "cargo3w")) "commercial" else "private"
fun usualFuel(type: String) = when (type) {
    "cng", "autorickshaw" -> "cng"; "bus", "schoolbus", "truck", "tanker", "tractor", "construction" -> "diesel"; "ebike", "erickshaw" -> "electric"; else -> "petrol"
}

/** Two vehicles never get the same automatic name. */
fun freeName(typed: String, plate: String, typeName: String, others: List<Vehicle>): String {
    if (typed.isNotBlank()) return typed.trim()
    val used = others.map { it.nickname }.toSet()
    if (typeName !in used) return typeName
    if (plate.isNotBlank() && plate.trim() !in used) return plate.trim()
    return generateSequence(2) { it + 1 }.map { "$typeName $it" }.first { it !in used }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TypeGrid(chosen: VehicleType?, colour: Int, onPick: (VehicleType) -> Unit) {
    val main = listOf(VehicleType.MOTORCYCLE, VehicleType.CAR, VehicleType.CNG, VehicleType.BUS, VehicleType.TRUCK)
    var all by rememberSaveable { mutableStateOf(chosen != null && chosen !in main) }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        FlowRow(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp), Arrangement.spacedBy(10.dp), maxItemsInEachRow = 2) {
            main.forEachIndexed { i, t ->
                val on = t == chosen
                Column(Modifier.weight(1f).clip(RoundedCornerShape(24.dp)).background(if (on) Ink.orangeSoft else Ink.card).border(if (on) 3.dp else 1.5.dp, if (on) Ink.orange else Ink.line, RoundedCornerShape(24.dp))
                    .clickable(role = Role.RadioButton) { onPick(t) }.semantics(mergeDescendants = true) { selected = on }.padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    ArtPicture(t.art, BodyColours[if (on) colour.mod(BodyColours.size) else i], Modifier.fillMaxWidth().height(84.dp))
                    Text(stringResource(typeNames.getValue(t)), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
                }
            }
            if (!all) Box(Modifier.weight(1f).heightIn(min = 124.dp).clip(RoundedCornerShape(24.dp)).background(Ink.soft).clickable { all = true }.padding(12.dp), Alignment.Center) { Text(stringResource(R.string.more_types), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center) }
        }
        if (all) Choices(VehicleType.entries.filter { it !in main }, chosen, { stringResource(typeNames.getValue(it)) }, onPick)
    }
}

/** Uses the SIM or phone settings only. Nothing is looked up. */
fun guessCountry(c: Context, known: Set<String>): String {
    val t = c.getSystemService(TelephonyManager::class.java)
    return listOfNotNull(t?.simCountryIso, t?.networkCountryIso, c.resources.configuration.locales[0].country, java.util.Locale.getDefault().country).map { it.uppercase(java.util.Locale.ROOT) }.firstOrNull { it in known } ?: "BD"
}

@Composable
fun CountryPick(vm: AppViewModel, code: String, region: String?, say: Say, onChange: (String, String?) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val k = vm.app.countries[code]
    if (open) PickDialog(stringResource(R.string.country), remember(say.lang) { vm.app.countries.all.values.map { it.code to countryName(it, say) }.sortedWith(compareBy(java.text.Collator.getInstance(say.locale)) { it.second }) } + ("XX" to stringResource(R.string.other_country)), true, { open = false }) { onChange(it, null) }
    PickRow(stringResource(R.string.country), k?.let { countryName(it, say) } ?: stringResource(R.string.other_country)) { open = true }
    if (k != null && k.regions.isNotEmpty()) { Quiet(stringResource(R.string.region)); Choices(k.regions + "", region ?: "", { if (it.isEmpty()) stringResource(R.string.other_region) else regionNames[it] ?: it }) { onChange(code, it.ifEmpty { null }) } }
    if (k == null) Quiet(stringResource(R.string.other_country_detail)) else if (k.status != "ready") Quiet(stringResource(if (k.status == "none") R.string.country_none else R.string.country_confirm))
}
fun countryName(k: Country, say: Say): String = java.util.Locale("", k.code).getDisplayCountry(say.locale).ifBlank { k.names.inLanguage(say.lang) }

val languages = listOf("en" to "English", "bn" to "বাংলা", "hi" to "हिन्दी", "ar" to "العربية")
/** English without a country means American dates, where 11/01 is 1 November. Only people in the US want that. */
fun setLanguage(tag: String, country: String) = AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(if (tag != "en") tag else if (country == "US") "en-US" else "en-GB"))

@Composable
fun Onboarding(vm: AppViewModel) {
    val c = LocalContext.current; val say = rememberSay(); val ask = rememberNotifyAsk()
    var step by rememberSaveable { mutableIntStateOf(0) }
    var type by rememberSaveable { mutableStateOf("") }
    var code by rememberSaveable { mutableStateOf(guessCountry(c, vm.app.countries.all.keys)) }
    var region by rememberSaveable { mutableStateOf<String?>(null) }
    var nick by rememberSaveable { mutableStateOf("") }
    var plate by rememberSaveable { mutableStateOf("") }
    var paper by rememberSaveable { mutableStateOf<String?>(null) }
    var expiry by rememberSaveable { mutableStateOf<Long?>(null) }
    BackHandler(step > 0) { step-- }
    if (step == 0) return Box(Modifier.fillMaxSize()) {
        LittleWorld(PaperStatus.VALID, Art.MOTORCYCLE, BodyColours[0], rememberMoving(false), Modifier.fillMaxSize())
        Column(Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(24.dp), Arrangement.spacedBy(12.dp)) {
            Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) { languages.forEach { (t, n) -> Choice(n, say.lang == t) { setLanguage(t, code) } } }
            Spacer(Modifier.height(4.dp))
            Text(stringResource(R.string.app_name), Modifier.semantics { heading() }, style = MaterialTheme.typography.displayMedium)
            Text(stringResource(R.string.welcome), style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(6.dp))
            MainButton(stringResource(R.string.im_new)) { step = 1 }
            SoftButton(stringResource(R.string.have_backup), Modifier.fillMaxWidth(), R.drawable.ic_cloud) { vm.restore = RestoreState.Idle; vm.open(Go.RESTORE) }
            Text(stringResource(R.string.welcome_private), style = MaterialTheme.typography.bodyMedium)
        }
    }
    val typeName = typeNames[VehicleType.of(type)]?.let { stringResource(it) }.orEmpty()
    val v = Vehicle(id = rememberSaveable { newId() }, type = type, use = usualUse(type), fuel = usualFuel(type),
        nickname = nick.trim().ifBlank { typeName }, plate = plate.trim(), country = code, region = region)
    fun finish(p: Paper?) {
        val k = vm.app.countries[code]
        vm.saveVehicle(v, listOfNotNull(p)) {
            vm.settings { it.copy(onboarded = true, country = code, currency = k?.currency ?: it.currency, distance = k?.distance ?: "km", volume = k?.volume ?: "l") }
            vm.tab(Go.HOME)
            if (p != null && io.github.iammhador.vehicledocsdue.reminders.Reminders.canNotify(c)) vm.message = R.string.reminder_set
        }
    }
    when (step) {
        1 -> Page(stringResource(R.string.ask_vehicle), { step = 0 }, bottom = { MainButton(stringResource(R.string.next), enabled = type.isNotEmpty()) { step = 2 } }) { TypeGrid(type.ifEmpty { null }?.let(VehicleType::of), 0) { type = it.key } }
        2 -> Page(stringResource(R.string.ask_country), { step = 1 }, bottom = { MainButton(stringResource(R.string.next)) { step = 3 } }) {
            CountryPick(vm, code, region, say) { a, b -> code = a; region = b; paper = null }
            Field(nick, { nick = it.take(40) }, stringResource(R.string.nickname_optional)); Field(plate, { plate = it.take(30) }, stringResource(R.string.plate_optional))
        }
        else -> {
            val k = vm.app.countries[code]
            val options = k?.let { CountryRules.suggestions(it, v.facts()) }.orEmpty().sortedBy { it.rule.optional }
            val id = paper ?: options.firstOrNull()?.template?.id ?: ""
            var open by remember { mutableStateOf("") }
            val own = stringResource(R.string.my_paper)
            val name = options.firstOrNull { it.template.id == id }?.template?.names?.inLanguage(say.lang) ?: own
            if (open == "paper") PickDialog(stringResource(R.string.which_paper), options.map { it.template.id to it.template.names.inLanguage(say.lang) } + ("" to own), false, { open = "" }) { paper = it }
            if (open == "date") DateDialog(expiry?.let(LocalDate::ofEpochDay), { open = "" }) { expiry = it.toEpochDay() }
            Page(stringResource(R.string.ask_date), { step = 2 }, bottom = {
                MainButton(stringResource(R.string.set_first), enabled = expiry != null, icon = R.drawable.ic_bell) {
                    val r = options.firstOrNull { it.template.id == id }?.rule
                    ask { finish(Paper(ownerType = "vehicle", ownerId = v.id, templateId = id.ifEmpty { null }, name = name, expiry = LocalDate.ofEpochDay(expiry!!), optional = r?.optional == true)) }
                }
                TextButton({ finish(null) }, Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text(stringResource(R.string.skip)) }
            }) {
                Sentence(stringResource(R.string.first_sentence), listOf(
                    { Slot(name, true, stringResource(R.string.which_paper)) { open = "paper" } },
                    { Slot(expiry?.let { say.date(LocalDate.ofEpochDay(it)) } ?: stringResource(R.string.slot_date), expiry != null, stringResource(R.string.expiry_date)) { open = "date" } }))
                Quiet(stringResource(R.string.first_detail))
            }
        }
    }
}

@Composable
fun VehicleScreen(vm: AppViewModel, id: String?) {
    val data by vm.data.collectAsStateWithLifecycle(); val prefs by vm.prefs.collectAsStateWithLifecycle()
    val old = data.vehicles.firstOrNull { it.id == id }
    if (id != null && old == null) return Gone(vm)
    val say = rememberSay()
    var type by rememberSaveable { mutableStateOf(old?.type.orEmpty()) }; var use by rememberSaveable { mutableStateOf(old?.use ?: "private") }
    var fuel by rememberSaveable { mutableStateOf(old?.fuel ?: "petrol") }; var nick by rememberSaveable { mutableStateOf(old?.nickname.orEmpty()) }
    var plate by rememberSaveable { mutableStateOf(old?.plate.orEmpty()) }; var code by rememberSaveable { mutableStateOf(old?.country ?: prefs.country) }
    var region by rememberSaveable { mutableStateOf(old?.region) }; var reg by rememberSaveable { mutableStateOf(old?.registered?.toEpochDay()) }
    var year by rememberSaveable { mutableStateOf(old?.manufactureYear?.toString().orEmpty()) }; var colour by rememberSaveable { mutableIntStateOf(old?.colour ?: data.vehicles.size) }
    var odo by rememberSaveable { mutableStateOf(old?.odometer?.let { say.plain(Units.fromMetres(it, prefs.distance), 0) }.orEmpty()) }
    var remove by remember { mutableStateOf(false) }
    if (remove) Confirm(stringResource(R.string.delete_vehicle), stringResource(R.string.delete_vehicle_detail), stringResource(R.string.delete), { remove = false }) { vm.deleteVehicle(id!!) { vm.tab(Go.HOME) } }
    val y = if (year.isBlank()) null else Units.parse(year)?.toInt()
    val yearBad = year.isNotBlank() && (y == null || y !in 1900..vm.today.year + 1)
    val metres = if (odo.isBlank()) null else Units.parseDistance(odo)?.let { Units.toMetres(it, prefs.distance) }; val odoBad = odo.isNotBlank() && metres == null
    val typeName = typeNames[VehicleType.of(type)]?.let { stringResource(it) }.orEmpty()
    Page(stringResource(if (old == null) R.string.add_vehicle else R.string.edit_vehicle), vm::back, bottom = {
        MainButton(stringResource(R.string.save), enabled = type.isNotEmpty() && !yearBad && !odoBad) {
            val b = old ?: Vehicle(type = type, use = use, fuel = fuel, nickname = nick, plate = plate, country = code)
            vm.saveVehicle(b.copy(type = type, use = use, fuel = fuel, nickname = freeName(nick, plate, typeName, data.vehicles.filter { it.id != id }), plate = plate.trim(), country = code, region = region, registered = reg?.let(LocalDate::ofEpochDay), manufactureYear = y, colour = colour,
                odometer = metres, odometerDate = if (metres != old?.odometer) vm.today else old?.odometerDate)) { vm.back() }
        }
    }, form = listOf(type, use, fuel, nick, plate, code, region, reg, year, colour, odo)) {
        TypeGrid(type.ifEmpty { null }?.let(VehicleType::of), colour) { if (old == null) { use = usualUse(it.key); fuel = usualFuel(it.key) }; type = it.key }
        Quiet(stringResource(R.string.colour))
        Flow2 { BodyColours.forEachIndexed { i, k -> val on = colour.mod(BodyColours.size) == i; val l = stringResource(R.string.colour_n, i + 1); Box(Modifier.size(48.dp).clip(CircleShape).background(k).border(if (on) 4.dp else 1.dp, if (on) Ink.text else Ink.line, CircleShape).clickable(role = Role.RadioButton) { colour = i }.semantics { contentDescription = l; selected = on }) } }
        Field(nick, { nick = it.take(40) }, stringResource(R.string.nickname_optional)); Field(plate, { plate = it.take(30) }, stringResource(R.string.plate_optional))
        Quiet(stringResource(R.string.used_for)); Choices(VehicleUse.entries, VehicleUse.of(use), { stringResource(useNames.getValue(it)) }) { use = it.key }
        Quiet(stringResource(R.string.fuel_type)); Choices(Fuel.entries, Fuel.of(fuel), { stringResource(fuelNames.getValue(it)) }) { fuel = it.key }
        CountryPick(vm, code, region, say) { a, b -> code = a; region = b }
        Head(stringResource(R.string.helps_dates))
        DateRow(stringResource(R.string.registered_optional), reg?.let(LocalDate::ofEpochDay), say, { reg = null }) { reg = it.toEpochDay() }
        Field(year, { year = it.take(4) }, stringResource(R.string.year_optional), number = true, errorText = if (yearBad) stringResource(R.string.err_year) else null)
        Field(odo, { odo = it }, stringResource(R.string.odometer_optional), number = true, suffix = distanceUnit(prefs.distance), errorText = if (odoBad) stringResource(R.string.err_number) else null)
        if (old != null) SoftButton(stringResource(R.string.delete_vehicle), icon = R.drawable.ic_trash, colour = Ink.red) { remove = true }
    }
}

@Composable
fun DriverScreen(vm: AppViewModel, id: String?) {
    val data by vm.data.collectAsStateWithLifecycle(); val prefs by vm.prefs.collectAsStateWithLifecycle(); val say = rememberSay()
    val old = data.drivers.firstOrNull { it.id == id }
    if (id != null && old == null) return Gone(vm)
    val fresh = rememberSaveable { newId() }
    var name by rememberSaveable { mutableStateOf(old?.name.orEmpty()) }; var notes by rememberSaveable { mutableStateOf(old?.notes.orEmpty()) }
    var code by rememberSaveable { mutableStateOf(old?.country ?: prefs.country) }; var remove by remember { mutableStateOf(false) }
    if (remove) Confirm(stringResource(R.string.delete_driver), stringResource(R.string.delete_driver_detail), stringResource(R.string.delete), { remove = false }) { vm.deleteDriver(id!!) {} }
    val changed = old == null || name.trim() != old.name || notes.trim() != old.notes || code != old.country
    Page(old?.name ?: stringResource(R.string.add_driver), vm::back, bottom = { if (changed) MainButton(stringResource(R.string.save), enabled = name.isNotBlank()) { vm.saveDriver((old ?: Driver(id = fresh, name = name, country = code)).copy(name = name.trim(), notes = notes.trim(), country = code)) { vm.back(); if (old == null) vm.open(Go.driver(fresh)) } } }, form = listOf(name, notes, code)) {
        if (old != null) {
            val k = vm.app.countries[old.country]; val papers = data.papersOf(old.id)
            if (papers.isEmpty()) Quiet(stringResource(R.string.driver_papers_empty))
            papers.forEach { PaperRow(it, it.title(k, say.lang), say, vm.today) { vm.open(Go.paper(it.id)) } }
            MainButton(stringResource(R.string.add_paper), icon = R.drawable.ic_plus) { vm.open(Go.newPaper(old.id, if (papers.isEmpty() && k?.papers?.any { it.id == "licence" } == true) "licence" else null)) }
            Head(stringResource(R.string.more_details))
        }
        Field(name, { name = it.take(60) }, stringResource(R.string.driver_name)); Field(notes, { notes = it }, stringResource(R.string.notes_optional), lines = 2)
        CountryPick(vm, code, null, say) { a, _ -> code = a }
        if (old != null) SoftButton(stringResource(R.string.delete_driver), icon = R.drawable.ic_trash, colour = Ink.red) { remove = true }
    }
}
