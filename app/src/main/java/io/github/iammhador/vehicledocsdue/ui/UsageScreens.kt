package io.github.iammhador.vehicledocsdue.ui

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.iammhador.vehicledocsdue.R
import io.github.iammhador.vehicledocsdue.data.*
import io.github.iammhador.vehicledocsdue.domain.*
import java.time.LocalDate
import java.time.YearMonth

private fun FuelEntry.fill() = Fill(date, odometer, milli, cost, full, if (unit in setOf("l", "gal_us", "gal_uk")) "l" else unit, updatedAt, missed)

@Composable
fun UsageScreen(vm: AppViewModel) {
    val data by vm.data.collectAsStateWithLifecycle(); val prefs by vm.prefs.collectAsStateWithLifecycle(); val say = rememberSay()
    val v = data.vehicles.firstOrNull { it.id == vm.vehicleId } ?: data.firstVehicle(vm.today)
    var part by rememberSaveable { mutableIntStateOf(0) }
    val rows = data.fuel.filter { it.vehicleId == v?.id }; val jobs = data.services.filter { it.vehicleId == v?.id }
    val addText = stringResource(if (part == 1) R.string.add_service else if (v?.fuel == "electric") R.string.add_charge else R.string.add_fuel)
    val add = { if (v != null) vm.open(if (part == 0) Go.fill(v.id) else Go.service(v.id, null)) }
    val due = remember(data, vm.today) { data.dueServices(vm.today).groupBy { it.second.id }.mapValues { (_, l) -> if (l.any { (s, x) -> s.dueState(x, vm.today).overdue }) PaperStatus.EXPIRED else PaperStatus.SOON } }
    var reading by rememberSaveable { mutableStateOf<String?>(null) } // the vehicle the open dialog is about
    val empty = v == null || (if (part == 0) rows.isEmpty() else jobs.isEmpty())
    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.systemBars.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top)).verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
      Column(Modifier.widthIn(max = 640.dp).fillMaxWidth().padding(bottom = 24.dp), Arrangement.spacedBy(12.dp)) {
        TabTitle(stringResource(if (part == 0) R.string.fuel else R.string.servicing), if (empty) null else stringResource(R.string.add), Modifier.padding(start = 16.dp, end = 8.dp), add)
        Segments(listOf(0, 1), part, { stringResource(if (it == 0) R.string.fuel else R.string.servicing) }, Modifier.padding(horizontal = 16.dp)) { part = it }
        if (data.vehicles.size > 1) VehicleChips(data.vehicles, v?.id, { x -> if (part == 0) PaperStatus.NONE else due[x.id] ?: PaperStatus.NONE }, null) { vm.selectVehicle(it) }
        Column(Modifier.padding(horizontal = 16.dp), Arrangement.spacedBy(12.dp)) {
            if (v == null) EmptyState(R.drawable.ic_car, stringResource(R.string.need_vehicle), null) { MainButton(stringResource(R.string.add_vehicle), icon = R.drawable.ic_plus) { vm.open(Go.vehicle(null)) } }
            else if (empty) EmptyState(if (part == 0) R.drawable.ic_fuel else R.drawable.ic_wrench, addText, stringResource(if (part == 0) R.string.fuel_empty else R.string.service_empty)) { MainButton(addText, icon = R.drawable.ic_plus, onClick = add) }
            else if (part == 0) FuelPart(vm, rows, prefs, say)
            else {
                Group(*jobs.map<ServiceJob, @Composable () -> Unit> { j -> { ServiceRow(j, v, prefs, say, vm.today) { vm.open(Go.service(v.id, j.id)) } } }.toTypedArray(), inset = 68.dp)
                // A service by distance is only right with a fresh reading, so this must be quick.
                Group({ SettingRow(stringResource(R.string.update_odometer), v.odometer?.let { m -> say.number(Units.fromMetres(m, prefs.distance), 0) + " " + distanceUnit(prefs.distance) + v.odometerDate?.let { " · " + say.date(it) }.orEmpty() }) { reading = v.id } })
                if (reading == v.id) OdometerDialog(vm, v, prefs, say) { reading = null }
            }
        }
      }
    }
}

@Composable
private fun FuelPart(vm: AppViewModel, rows: List<FuelEntry>, prefs: Prefs, say: Say) {
    val month = YearMonth.from(vm.today); val fills = remember(rows) { rows.map { it.fill() } }
    val sum = remember(fills, month) { FuelMath.summary(fills, month) }
    val months = remember(fills, month) { FuelMath.monthly(fills, month, 6) }
    var shown by remember(month, rows) { mutableStateOf(month) }
    val cost = months.firstOrNull { it.first == shown }?.second ?: sum.monthCost
    Column { Quiet(if (shown == month) stringResource(R.string.this_month) else say.month(shown)); Rolling(say.money(cost, prefs.currency), MaterialTheme.typography.displayMedium) }
    val none = stringResource(R.string.not_yet); val unit = if (sum.economyUnit == "l") prefs.volume else sum.economyUnit ?: prefs.volume
    Group({ Bars(months, month, shown, prefs, say) { shown = it } },
        { ValueRow(stringResource(R.string.cost_per, distanceUnit(prefs.distance)), sum.costPerMetre?.let { say.money(it * Units.toMetres(1.0, prefs.distance) / 100, prefs.currency) } ?: none) },
        { ValueRow(stringResource(R.string.economy), sum.metresPerMilli?.let { stringResource(R.string.economy_value, say.number(it * Units.toMilli(1.0, unit) / Units.toMetres(1.0, prefs.distance)), distanceUnit(prefs.distance), stringResource(unitNames.getValue(unit))) } ?: none) })
    if (sum.metresPerMilli == null) Quiet(stringResource(if (sum.mixed) R.string.economy_mixed else R.string.economy_help))
    Head(stringResource(R.string.history))
    var opened by remember { mutableStateOf<FuelEntry?>(null) }
    fun words(f: FuelEntry, unit: String, far: String) = say.number(Units.fromMilli(f.milli, f.unit), 2) + " " + unit + (f.odometer?.let { " · " + say.number(Units.fromMetres(it, prefs.distance), 0) + " " + far } ?: "")
    val far = distanceUnit(prefs.distance)
    opened?.let { f -> Confirm(stringResource(R.string.delete_entry), stringResource(R.string.cannot_undo), stringResource(R.string.delete), { opened = null }, what = say.money(f.cost, prefs.currency) + "\n" + say.date(f.date) + "\n" + words(f, stringResource(unitNames[f.unit] ?: R.string.unit_l), far)) { vm.deleteFuel(f.id) } }
    var limit by rememberSaveable { mutableIntStateOf(20) }
    Group(*rows.take(limit).map<FuelEntry, @Composable () -> Unit> { f -> { GroupRow(say.money(f.cost, prefs.currency), words(f, stringResource(unitNames[f.unit] ?: R.string.unit_l), far), onClick = { opened = f }, minHeight = 64.dp) { Text(say.date(f.date), color = Ink.quiet, style = MaterialTheme.typography.bodySmall) } } }.toTypedArray())
    if (rows.size > limit) WordButton(stringResource(R.string.show_more)) { limit += 50 }
}

@Composable
private fun Bars(months: List<Pair<YearMonth, Long>>, now: YearMonth, shown: YearMonth, prefs: Prefs, say: Say, onPick: (YearMonth) -> Unit) {
    val max = months.maxOf { it.second }.coerceAtLeast(1); val top = months.firstOrNull { it.second == max }?.first
    Row(Modifier.fillMaxWidth().padding(8.dp, 12.dp, 8.dp, 8.dp), verticalAlignment = Alignment.Bottom) {
        months.forEach { (m, c) ->
            val h = remember { Animatable(0f) }; LaunchedEffect(c, max) { h.animateTo(c.toFloat() / max, tween(300, easing = FastOutSlowInEasing)) }
            val label = say.month(m) + ": " + say.money(c, prefs.currency)
            Column(Modifier.weight(1f).clickable { onPick(m) }.clearAndSetSemantics { contentDescription = label; selected = m == shown; onClick { onPick(m); true } }, horizontalAlignment = Alignment.CenterHorizontally) {
                Column(Modifier.height(142.dp), Arrangement.Bottom, Alignment.CenterHorizontally) {
                    if (c > 0 && (m == top || m == now)) Text(say.money(c / 100 * 100, prefs.currency), style = MaterialTheme.typography.labelSmall.tabular().let { if (roomy()) it else it.copy(fontSize = it.fontSize / androidx.compose.ui.platform.LocalDensity.current.fontScale) }, maxLines = 1, softWrap = false, overflow = androidx.compose.ui.text.style.TextOverflow.Visible)
                    Spacer(Modifier.height(4.dp))
                    if (c > 0) Box(Modifier.widthIn(max = 28.dp).fillMaxWidth(0.62f).height((4 + 110 * h.value.coerceIn(0f, 1f)).dp).clip(RoundedCornerShape(4.dp, 4.dp)).background(if (m == now) Ink.orange else Ink.bar))
                }
                HorizontalDivider(thickness = 1.dp, color = Ink.line)
                Text(say.month(m), Modifier.padding(vertical = 6.dp), if (m == shown) Ink.text else Ink.quiet, style = MaterialTheme.typography.labelSmall, maxLines = 1)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FillScreen(vm: AppViewModel, vehicleId: String) {
    val data by vm.data.collectAsStateWithLifecycle(); val prefs by vm.prefs.collectAsStateWithLifecycle(); val say = rememberSay()
    val v = data.vehicles.firstOrNull { it.id == vehicleId } ?: return Gone(vm)
    val last = data.fuel.firstOrNull { it.vehicleId == v.id }; val onClose: () -> Unit = { vm.back() }
    val units = when (v.fuel) { "electric" -> listOf("kwh"); "cng" -> listOf("m3", "kg", prefs.volume); "hybrid" -> listOf(prefs.volume, "kwh"); else -> listOf(prefs.volume) }
    var unit by rememberSaveable { mutableStateOf(last?.unit?.takeIf { it in units } ?: units[0]) }
    var amount by rememberSaveable { mutableStateOf("") }; var cost by rememberSaveable { mutableStateOf("") }; var odo by rememberSaveable { mutableStateOf("") }
    var full by rememberSaveable { mutableStateOf(true) }; var missed by rememberSaveable { mutableStateOf(false) }; var date by rememberSaveable { mutableStateOf(vm.today.toEpochDay()) }
    val a = Units.parseAmount(amount); val c = money(cost, prefs.currency); val o = if (odo.isBlank()) null else Units.parseDistance(odo)
    val most = when (VehicleType.of(v.type).art) { Art.MOTORCYCLE -> 20f; Art.CNG -> 20f; Art.CAR -> 80f; else -> 300f } * if (unit.startsWith("gal")) 0.3f else 1f
    val metres = o?.let { Units.toMetres(it, prefs.distance) }
    val jump = metres != null && v.odometer != null && metres - v.odometer > 5_000_000
    val lower = metres != null && v.odometer != null && metres < v.odometer && date >= (v.odometerDate?.toEpochDay() ?: 0)
    Page(stringResource(if (v.fuel == "electric") R.string.add_charge else R.string.add_fuel), onClose, about = v.label, form = listOf(amount, cost, odo, full, missed, date, unit), bottom = {
        if (a == null || a <= 0 || c == null) Quiet(stringResource(R.string.fuel_needs))
        MainButton(stringResource(R.string.save), enabled = a != null && a > 0 && c != null && (odo.isBlank() || o != null)) {
            vm.saveFuel(FuelEntry(vehicleId = v.id, date = LocalDate.ofEpochDay(date), odometer = metres, milli = Units.toMilli(a!!, unit), unit = unit, cost = Math.round(c!! * 100), full = full, missed = missed && last != null), onClose)
        }
    }) {
        Row(Modifier.fillMaxWidth(), Arrangement.Center, Alignment.Bottom) { Rolling(say.number(a ?: 0.0, 2), MaterialTheme.typography.displayLarge, modifier = Modifier.weight(1f, false)); Spacer(Modifier.width(8.dp)); Text(stringResource(unitNames.getValue(unit)), Modifier.padding(bottom = 12.dp), style = MaterialTheme.typography.titleLarge) }
        val label = stringResource(R.string.amount); val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
        val typed = (a ?: 0.0).toFloat().coerceIn(0f, most)
        val road = remember(most) { SliderState(value = typed, trackRange = 0f..most) }
        val spokenAmount = say.number(a ?: 0.0, 2) + " " + stringResource(unitNames.getValue(unit))
        SideEffect { if (road.value != typed) road.value = typed }
        Slider(road, { amount = say.plain(Math.round(it * 2) / 2.0) }, Modifier.semantics { contentDescription = label; stateDescription = spokenAmount },
            thumb = { ArtPicture(VehicleType.of(v.type).art, BodyColours[v.colour.mod(BodyColours.size)], Modifier.size(72.dp, 48.dp).offset(y = (-12).dp).graphicsLayer { if (rtl) scaleX = -1f }) },
            track = { Canvas(Modifier.fillMaxWidth().height(32.dp)) {
                drawRoundRect(Ink.asphalt, size = size, cornerRadius = CornerRadius(8.dp.toPx())); val side = 8.dp.toPx()
                for (y in listOf(4.dp.toPx(), size.height - 4.dp.toPx())) drawLine(Ink.roadLine, Offset(side, y), Offset(size.width - side, y), 1.5.dp.toPx())
                for (k in 1..4) drawLine(Ink.roadLine, Offset(size.width * k / 5, size.height - 10.dp.toPx()), Offset(size.width * k / 5, size.height - 4.dp.toPx()), 1.5.dp.toPx())
            } })
        if (units.size > 1) Choices(units, unit, { stringResource(unitNames.getValue(it)) }) { unit = it }
        Field(amount, { amount = it }, label, number = true, suffix = stringResource(unitNames.getValue(unit)), errorText = if (amount.isNotBlank() && a == null) stringResource(R.string.err_number) else null)
        Field(cost, { cost = it }, stringResource(R.string.total_cost), number = true, suffix = prefs.currency, errorText = if (cost.isNotBlank() && c == null) stringResource(R.string.err_number) else null)
        Field(odo, { odo = it }, stringResource(R.string.odometer_optional), number = true, suffix = distanceUnit(prefs.distance), errorText = if (odo.isNotBlank() && o == null) stringResource(R.string.err_number) else null)
        if (lower) Warn(stringResource(R.string.odometer_lower, say.number(Units.fromMetres(v.odometer!!, prefs.distance), 0)))
        if (jump) Warn(stringResource(R.string.odometer_jump, say.number(Units.fromMetres(v.odometer!!, prefs.distance), 0)))
        Toggle(stringResource(if (v.fuel == "electric") R.string.full_charge else R.string.full_tank), full, stringResource(R.string.full_detail)) { full = it }
        if (last != null) Toggle(stringResource(R.string.missed_fill), missed, stringResource(R.string.missed_detail)) { missed = it }
        DateRow(stringResource(R.string.date), LocalDate.ofEpochDay(date), say) { date = it.toEpochDay() }
    }
}

@Composable
fun ServiceScreen(vm: AppViewModel, vehicleId: String, id: String?) {
    val data by vm.data.collectAsStateWithLifecycle(); val prefs by vm.prefs.collectAsStateWithLifecycle(); val say = rememberSay()
    val v = data.vehicles.firstOrNull { it.id == vehicleId } ?: return Gone(vm)
    val old = data.services.firstOrNull { it.id == id }
    if (id != null && old == null) return Gone(vm)
    fun dist(m: Long?) = m?.let { say.plain(Units.fromMetres(it, prefs.distance), 0) }.orEmpty()
    // The fields show whole numbers. A field nobody touched keeps the exact distance.
    fun metres(text: String, was: Long?) = if (was != null && text == dist(was)) was else Units.parseDistance(text)?.let { Units.toMetres(it, prefs.distance) }
    var name by rememberSaveable { mutableStateOf(old?.name.orEmpty()) }; var months by rememberSaveable { mutableStateOf(old?.everyMonths?.let { say.plain(it.toDouble(), 0) }.orEmpty()) }
    var far by rememberSaveable { mutableStateOf(dist(old?.everyMetres)) }; var date by rememberSaveable { mutableStateOf((old?.lastDate ?: vm.today).toEpochDay()) }
    var odo by rememberSaveable { mutableStateOf(dist(old?.lastOdometer ?: v.odometer)) }
    val start = rememberSaveable { listOf(name, months, far, date, odo).toString() }
    var remove by remember { mutableStateOf(false) }; var doing by rememberSaveable { mutableStateOf(false) }
    if (remove) Confirm(stringResource(R.string.delete_service), stringResource(R.string.delete_service_detail), stringResource(R.string.delete), { remove = false }, what = old?.name.orEmpty() + " · " + v.label) { vm.deleteService(id!!) {} }
    if (doing && old != null) DoneDialog(vm, old, v, prefs, say) { doing = false }
    val m = Units.parse(months)?.toInt()?.takeIf { it in 1..240 }; val f = metres(far, old?.everyMetres)?.takeIf { it > 0 }; val o = metres(odo, old?.lastOdometer ?: v.odometer)
    val bad = (months.isNotBlank() && m == null) || (far.isNotBlank() && f == null) || (odo.isNotBlank() && o == null) ||
        (f != null && o == null) // a distance can only be counted from a known odometer
    Page(old?.name ?: stringResource(R.string.add_service), vm::back, about = v.label, form = listOf(name, months, far, date, odo), bottom = {
        // Unsaved changes come first, or they would be lost.
        if (old != null) MainButton(stringResource(R.string.service_done), enabled = listOf(name, months, far, date, odo).toString() == start, icon = R.drawable.ic_check) { doing = true }
        val save = { vm.saveService((old ?: ServiceJob(vehicleId = v.id, name = name, everyMonths = m, everyMetres = f, lastDate = vm.today, lastOdometer = o)).copy(name = name.trim(), everyMonths = m, everyMetres = f, lastDate = LocalDate.ofEpochDay(date), lastOdometer = o)) { vm.back() }; Unit }
        val ok = name.isNotBlank() && !bad && (m != null || f != null)
        if (old == null) MainButton(stringResource(R.string.save), enabled = ok, onClick = save) else if (ok && listOf(name, months, far, date, odo).toString() != start) SoftButton(stringResource(R.string.save_changes), Modifier.fillMaxWidth(), onClick = save)
    }) {
        if (old == null) { val ideas = listOf(R.string.job_oil, R.string.job_tyres, R.string.job_brakes, R.string.job_filter, R.string.job_chain, R.string.job_general).map { stringResource(it) }; Choices(ideas, name, { it }) { name = it } }
        else Group({ ServiceRow(old, v, prefs, say, vm.today, onClick = if (listOf(name, months, far, date, odo).toString() == start && !old.dueState(v, vm.today).ask) ({ doing = true }) else null) })
        Field(name, { name = it.take(60) }, stringResource(R.string.service_name))
        Head(stringResource(R.string.repeat_every)); Quiet(stringResource(R.string.whichever_first))
        Field(months, { months = it }, stringResource(R.string.months), number = true, errorText = if (months.isNotBlank() && m == null) stringResource(R.string.err_number) else null)
        Field(far, { far = it }, stringResource(R.string.distance), number = true, suffix = distanceUnit(prefs.distance), errorText = if (far.isNotBlank() && f == null) stringResource(R.string.err_number) else null)
        Head(stringResource(R.string.last_done))
        DateRow(stringResource(R.string.date), LocalDate.ofEpochDay(date), say) { date = it.toEpochDay() }
        Field(odo, { odo = it }, stringResource(R.string.odometer), number = true, suffix = distanceUnit(prefs.distance), errorText = if ((odo.isNotBlank() || f != null) && o == null) stringResource(R.string.err_need_odometer) else null)
        if (o != null && v.odometer != null && o != old?.lastOdometer && o - v.odometer > 5_000_000) Warn(stringResource(R.string.odometer_jump, say.number(Units.fromMetres(v.odometer, prefs.distance), 0)))
        val log = data.serviceLog.filter { it.serviceId == id }
        if (log.isNotEmpty()) { Head(stringResource(R.string.history)); Group(*log.map<ServiceLog, @Composable () -> Unit> { l -> { GroupRow(say.date(l.date), l.odometer?.let { say.number(Units.fromMetres(it, prefs.distance), 0) + " " + distanceUnit(prefs.distance) }, minHeight = 56.dp, end = l.cost?.let { { Text(say.money(it, prefs.currency), style = MaterialTheme.typography.bodyLarge.tabular()) } }) } }.toTypedArray()) }
        if (old != null) DeleteButton(stringResource(R.string.delete_service).trimEnd('?', '؟')) { remove = true }
    }
}

@Composable
private fun OdometerDialog(vm: AppViewModel, v: Vehicle, prefs: Prefs, say: Say, onClose: () -> Unit) {
    var odo by rememberSaveable { mutableStateOf("") }; val o = Units.parseDistance(odo)?.let { Units.toMetres(it, prefs.distance) }
    AlertDialog(onClose, confirmButton = { TextButton({ onClose(); vm.saveVehicle(v.copy(odometer = o, odometerDate = vm.today)) }, enabled = o != null) { Text(stringResource(R.string.save)) } },
        dismissButton = { TextButton(onClose) { Text(stringResource(R.string.cancel)) } }, title = { Text(stringResource(R.string.update_odometer), style = MaterialTheme.typography.headlineSmall) }, text = {
            Column(Modifier.verticalScroll(rememberScrollState()), Arrangement.spacedBy(10.dp)) {
                Quiet(v.label)
                Field(odo, { odo = it }, stringResource(R.string.odometer), number = true, suffix = distanceUnit(prefs.distance), errorText = if (odo.isNotBlank() && o == null) stringResource(R.string.err_number) else null)
                if (o != null && v.odometer != null && o < v.odometer) Warn(stringResource(R.string.odometer_lower, say.number(Units.fromMetres(v.odometer, prefs.distance), 0)))
                if (o != null && v.odometer != null && o - v.odometer > 5_000_000) Warn(stringResource(R.string.odometer_jump, say.number(Units.fromMetres(v.odometer, prefs.distance), 0)))
            }
        })
}

@Composable
private fun DoneDialog(vm: AppViewModel, s: ServiceJob, v: Vehicle, prefs: Prefs, say: Say, onClose: () -> Unit) {
    var date by rememberSaveable { mutableStateOf(vm.today.toEpochDay()) }; val shownOdo = v.odometer?.let { say.plain(Units.fromMetres(it, prefs.distance), 0) }.orEmpty(); var odo by rememberSaveable { mutableStateOf(shownOdo) }; var cost by rememberSaveable { mutableStateOf("") }
    val o = Units.parseDistance(odo); val c = money(cost, prefs.currency)
    AlertDialog(onClose, confirmButton = { TextButton({ onClose(); vm.serviceDone(s, LocalDate.ofEpochDay(date), if (odo == shownOdo) v.odometer else o?.let { Units.toMetres(it, prefs.distance) }, c?.let { Math.round(it * 100) }) { vm.back() } }, enabled = (odo.isBlank() || o != null) && (cost.isBlank() || c != null)) { Text(stringResource(R.string.save)) } },
        dismissButton = { TextButton(onClose) { Text(stringResource(R.string.cancel)) } }, title = { Text(stringResource(R.string.service_done), style = MaterialTheme.typography.headlineSmall) }, text = {
            Column(Modifier.verticalScroll(rememberScrollState()), Arrangement.spacedBy(10.dp)) {
                Quiet(s.name + " · " + v.label)
                DateRow(stringResource(R.string.date), LocalDate.ofEpochDay(date), say) { date = it.toEpochDay() }
                Field(odo, { odo = it }, stringResource(R.string.odometer), number = true, suffix = distanceUnit(prefs.distance))
                val far = o?.let { Units.toMetres(it, prefs.distance) }
                if (odo != shownOdo && far != null && v.odometer != null) {
                    if (far < v.odometer && date >= (v.odometerDate?.toEpochDay() ?: 0)) Warn(stringResource(R.string.odometer_lower, shownOdo)) else if (far - v.odometer > 5_000_000) Warn(stringResource(R.string.odometer_jump, shownOdo))
                }
                Field(cost, { cost = it }, stringResource(R.string.cost_optional), number = true, suffix = prefs.currency)
            }
        })
}
