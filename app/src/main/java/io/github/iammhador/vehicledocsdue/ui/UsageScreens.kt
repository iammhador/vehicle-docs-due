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

private fun FuelEntry.fill() = Fill(date, odometer, milli, cost, full, if (unit in setOf("l", "gal_us", "gal_uk")) "l" else unit)

@Composable
fun UsageScreen(vm: AppViewModel) {
    val data by vm.data.collectAsStateWithLifecycle(); val prefs by vm.prefs.collectAsStateWithLifecycle(); val say = rememberSay()
    val v = data.vehicles.firstOrNull { it.id == vm.vehicleId } ?: data.firstVehicle(vm.today)
    var part by rememberSaveable { mutableIntStateOf(0) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).systemBarsPadding().padding(top = 18.dp, bottom = 110.dp), Arrangement.spacedBy(14.dp)) {
        Row(Modifier.padding(horizontal = 20.dp), Arrangement.spacedBy(8.dp)) { Choice(stringResource(R.string.fuel), part == 0) { part = 0 }; Choice(stringResource(R.string.servicing), part == 1) { part = 1 } }
        if (data.vehicles.size > 1) VehicleChips(data.vehicles, v?.id, { PaperStatus.NONE }, null) { vm.selectVehicle(it) }
        Column(Modifier.padding(horizontal = 20.dp), Arrangement.spacedBy(14.dp)) {
            if (v == null) { Quiet(stringResource(R.string.need_vehicle)); MainButton(stringResource(R.string.add_vehicle), icon = R.drawable.ic_plus) { vm.open(Go.vehicle(null)) } }
            else if (part == 0) FuelPart(vm, v, data.fuel.filter { it.vehicleId == v.id }, prefs, say) { vm.open(Go.fill(v.id)) }
            else {
                val jobs = data.services.filter { it.vehicleId == v.id }
                Text(stringResource(R.string.servicing), Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineLarge)
                if (jobs.isEmpty()) Quiet(stringResource(R.string.service_empty))
                jobs.forEach { ServiceRow(it, v, prefs, say, vm.today) { vm.open(Go.service(v.id, it.id)) } }
                MainButton(stringResource(R.string.add_service), icon = R.drawable.ic_plus) { vm.open(Go.service(v.id, null)) }
            }
        }
    }
}

@Composable
private fun FuelPart(vm: AppViewModel, v: Vehicle, rows: List<FuelEntry>, prefs: Prefs, say: Say, onAdd: () -> Unit) {
    val month = YearMonth.from(vm.today); val fills = remember(rows) { rows.map { it.fill() } }
    val sum = remember(fills, month) { FuelMath.summary(fills, month) }
    Column { Quiet(stringResource(R.string.this_month)); Rolling(say.money(sum.monthCost, prefs.currency), MaterialTheme.typography.displayMedium) }
    MainButton(stringResource(if (v.fuel == "electric") R.string.add_charge else R.string.add_fuel), icon = R.drawable.ic_plus, onClick = onAdd)
    if (rows.isEmpty()) { Quiet(stringResource(R.string.fuel_empty)); return }
    Bars(FuelMath.monthly(fills, month, 6), prefs, say)
    Row(Modifier.height(IntrinsicSize.Max), Arrangement.spacedBy(12.dp)) {
        val none = stringResource(R.string.not_yet)
        Stat(stringResource(R.string.cost_per, distanceUnit(prefs.distance)), sum.costPerMetre?.let { say.money(it * Units.toMetres(1.0, prefs.distance) / 100, prefs.currency) } ?: none, Color(0xFFFFD9C2), Modifier.weight(1f))
        val unit = if (sum.economyUnit == "l") prefs.volume else sum.economyUnit ?: prefs.volume
        Stat(stringResource(R.string.economy), sum.metresPerMilli?.let { stringResource(R.string.economy_value, say.number(it * Units.toMilli(1.0, unit) / Units.toMetres(1.0, prefs.distance)), distanceUnit(prefs.distance), stringResource(unitNames.getValue(unit))) } ?: none, Color(0xFFD3ECFF), Modifier.weight(1f))
    }
    if (sum.metresPerMilli == null) Quiet(stringResource(R.string.economy_help))
    Head(stringResource(R.string.history))
    var remove by remember { mutableStateOf<String?>(null) }
    remove?.let { Confirm(stringResource(R.string.delete_entry), stringResource(R.string.cannot_undo), stringResource(R.string.delete), { remove = null }) { vm.deleteFuel(it) } }
    var limit by rememberSaveable { mutableIntStateOf(20) }
    rows.take(limit).forEach { f ->
        Panel { Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(say.money(f.cost, prefs.currency), style = MaterialTheme.typography.titleMedium)
                Text(say.number(Units.fromMilli(f.milli, f.unit), 2) + " " + stringResource(unitNames[f.unit] ?: R.string.unit_l) + (f.odometer?.let { " · " + say.number(Units.fromMetres(it, prefs.distance), 0) + " " + distanceUnit(prefs.distance) } ?: ""), style = MaterialTheme.typography.bodyMedium)
                Quiet(say.date(f.date))
            }
            IconButton({ remove = f.id }, Modifier.size(48.dp)) { Ic(R.drawable.ic_trash, Ink.quiet, label = stringResource(R.string.delete_entry)) }
        } }
    }
    if (rows.size > limit) TextButton({ limit += 50 }) { Text(stringResource(R.string.show_more)) }
}

@Composable private fun Stat(k: String, v: String, c: Color, modifier: Modifier) = Column(modifier.fillMaxHeight().clip(RoundedCornerShape(24.dp)).background(c).padding(16.dp).semantics(mergeDescendants = true) { }) { Text(k, style = MaterialTheme.typography.bodyMedium); Text(v, style = MaterialTheme.typography.titleLarge) }

@Composable
private fun Bars(months: List<Pair<YearMonth, Long>>, prefs: Prefs, say: Say) {
    val max = months.maxOf { it.second }.coerceAtLeast(1)
    val colours = listOf(Color(0xFF2F9E6E), Color(0xFF2D7FD3), Color(0xFF8E4EC6), Color(0xFFD9488B), Color(0xFF1B9AAA), Ink.orange)
    Panel { Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.Bottom) {
        months.forEachIndexed { i, (m, c) ->
            val h = remember { Animatable(0f) }; LaunchedEffect(c, max) { h.animateTo(c.toFloat() / max, spring(0.8f, 160f)) }
            val label = say.month(m) + ": " + say.money(c, prefs.currency)
            Column(Modifier.weight(1f).clearAndSetSemantics { contentDescription = label }, horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.height(130.dp), Alignment.BottomCenter) { Box(Modifier.fillMaxWidth().height((8 + 122 * h.value.coerceIn(0f, 1f)).dp).clip(RoundedCornerShape(12.dp, 12.dp, 6.dp, 6.dp)).background(if (c == 0L) Ink.line else colours[i % colours.size])) }
                Text(say.month(m), Modifier.padding(top = 6.dp), style = MaterialTheme.typography.labelMedium, maxLines = 1)
            }
        }
    } }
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
    var full by rememberSaveable { mutableStateOf(true) }; var date by rememberSaveable { mutableStateOf(vm.today.toEpochDay()) }
    val a = Units.parse(amount); val c = Units.parse(cost); val o = if (odo.isBlank()) null else Units.parseDistance(odo)
    val most = when (VehicleType.of(v.type).art) { Art.MOTORCYCLE -> 20f; Art.CNG -> 20f; Art.CAR -> 80f; else -> 300f } * if (unit.startsWith("gal")) 0.3f else 1f
    val metres = o?.let { Units.toMetres(it, prefs.distance) }
    val jump = metres != null && v.odometer != null && metres - v.odometer > 5_000_000
    val lower = metres != null && v.odometer != null && metres < v.odometer && date >= (v.odometerDate?.toEpochDay() ?: 0)
    Page(stringResource(if (v.fuel == "electric") R.string.add_charge else R.string.add_fuel), onClose, form = listOf(amount, cost, odo, full, date, unit), bottom = {
        if (a == null || a <= 0 || c == null) Quiet(stringResource(R.string.fuel_needs))
        MainButton(stringResource(R.string.save), enabled = a != null && a > 0 && c != null && (odo.isBlank() || o != null)) {
            vm.saveFuel(FuelEntry(vehicleId = v.id, date = LocalDate.ofEpochDay(date), odometer = metres, milli = Units.toMilli(a!!, unit), unit = unit, cost = Math.round(c!! * 100), full = full), onClose)
        }
    }) {
        Row(Modifier.fillMaxWidth(), Arrangement.Center, Alignment.Bottom) { Rolling(say.number(a ?: 0.0, 2), MaterialTheme.typography.displayLarge, modifier = Modifier.weight(1f, false)); Spacer(Modifier.width(8.dp)); Text(stringResource(unitNames.getValue(unit)), Modifier.padding(bottom = 12.dp), style = MaterialTheme.typography.titleLarge) }
        val label = stringResource(R.string.amount); val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
        val typed = (a ?: 0.0).toFloat().coerceIn(0f, most)
        val road = remember(most) { SliderState(value = typed, trackRange = 0f..most) }
        SideEffect { if (road.value != typed) road.value = typed }
        Slider(road, { amount = say.plain(Math.round(it * 2) / 2.0) }, Modifier.semantics { contentDescription = label },
            thumb = { ArtPicture(VehicleType.of(v.type).art, BodyColours[v.colour.mod(BodyColours.size)], Modifier.size(76.dp, 52.dp).offset(y = (-14).dp).graphicsLayer { if (rtl) scaleX = -1f }) },
            track = { Canvas(Modifier.fillMaxWidth().height(40.dp)) {
                drawRoundRect(Color(0xFF3B3E47), size = size, cornerRadius = CornerRadius(14.dp.toPx()))
                drawLine(Color(0xFFFFD35C), Offset(16.dp.toPx(), size.height / 2), Offset(size.width - 16.dp.toPx(), size.height / 2), 3.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(14.dp.toPx(), 12.dp.toPx())))
            } })
        if (units.size > 1) Choices(units, unit, { stringResource(unitNames.getValue(it)) }) { unit = it }
        Field(amount, { amount = it }, label, number = true, suffix = stringResource(unitNames.getValue(unit)), errorText = if (amount.isNotBlank() && a == null) stringResource(R.string.err_number) else null)
        Field(cost, { cost = it }, stringResource(R.string.total_cost), number = true, suffix = prefs.currency, errorText = if (cost.isNotBlank() && c == null) stringResource(R.string.err_number) else null)
        Field(odo, { odo = it }, stringResource(R.string.odometer_optional), number = true, suffix = distanceUnit(prefs.distance), errorText = if (odo.isNotBlank() && o == null) stringResource(R.string.err_number) else null)
        if (lower) Text(stringResource(R.string.odometer_lower, say.number(Units.fromMetres(v.odometer!!, prefs.distance), 0)), color = Ink.red)
        if (jump) Text(stringResource(R.string.odometer_jump, say.number(Units.fromMetres(v.odometer!!, prefs.distance), 0)), color = Ink.red)
        Toggle(stringResource(if (v.fuel == "electric") R.string.full_charge else R.string.full_tank), full, stringResource(R.string.full_detail)) { full = it }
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
    var name by rememberSaveable { mutableStateOf(old?.name.orEmpty()) }; var months by rememberSaveable { mutableStateOf(old?.everyMonths?.let { say.plain(it.toDouble(), 0) }.orEmpty()) }
    var far by rememberSaveable { mutableStateOf(dist(old?.everyMetres)) }; var date by rememberSaveable { mutableStateOf((old?.lastDate ?: vm.today).toEpochDay()) }
    var odo by rememberSaveable { mutableStateOf(dist(old?.lastOdometer ?: v.odometer)) }
    var remove by remember { mutableStateOf(false) }; var doing by rememberSaveable { mutableStateOf(false) }
    if (remove) Confirm(stringResource(R.string.delete_service), stringResource(R.string.cannot_undo), stringResource(R.string.delete), { remove = false }) { vm.deleteService(id!!) {} }
    if (doing && old != null) DoneDialog(vm, old, v, prefs, say) { doing = false }
    val m = Units.parse(months)?.toInt()?.takeIf { it in 1..240 }; val f = Units.parseDistance(far)?.takeIf { it > 0 }?.let { Units.toMetres(it, prefs.distance) }; val o = Units.parseDistance(odo)?.let { Units.toMetres(it, prefs.distance) }
    val bad = (months.isNotBlank() && m == null) || (far.isNotBlank() && f == null) || (odo.isNotBlank() && o == null) ||
        (f != null && o == null) // a distance can only be counted from a known odometer
    Page(old?.name ?: stringResource(R.string.add_service), vm::back, form = listOf(name, months, far, date, odo), bottom = {
        if (old != null) MainButton(stringResource(R.string.service_done), icon = R.drawable.ic_check) { doing = true }
        val save = { vm.saveService((old ?: ServiceJob(vehicleId = v.id, name = name, everyMonths = m, everyMetres = f, lastDate = vm.today, lastOdometer = o)).copy(name = name.trim(), everyMonths = m, everyMetres = f, lastDate = LocalDate.ofEpochDay(date), lastOdometer = o)) { vm.back() }; Unit }
        val ok = name.isNotBlank() && !bad && (m != null || f != null)
        if (old == null) MainButton(stringResource(R.string.save), enabled = ok, onClick = save) else if (ok) SoftButton(stringResource(R.string.save_changes), Modifier.fillMaxWidth(), onClick = save)
    }) {
        if (old == null) { val ideas = listOf(R.string.job_oil, R.string.job_tyres, R.string.job_brakes, R.string.job_filter, R.string.job_chain, R.string.job_general).map { stringResource(it) }; Choices(ideas, name, { it }) { name = it } }
        else { ServiceRow(old, v, prefs, say, vm.today) { doing = true } }
        Field(name, { name = it.take(60) }, stringResource(R.string.service_name))
        Head(stringResource(R.string.repeat_every)); Quiet(stringResource(R.string.whichever_first))
        Field(months, { months = it }, stringResource(R.string.months), number = true, errorText = if (months.isNotBlank() && m == null) stringResource(R.string.err_number) else null)
        Field(far, { far = it }, stringResource(R.string.distance), number = true, suffix = distanceUnit(prefs.distance), errorText = if (far.isNotBlank() && f == null) stringResource(R.string.err_number) else null)
        Head(stringResource(R.string.last_done))
        DateRow(stringResource(R.string.date), LocalDate.ofEpochDay(date), say) { date = it.toEpochDay() }
        Field(odo, { odo = it }, stringResource(R.string.odometer), number = true, suffix = distanceUnit(prefs.distance), errorText = if ((odo.isNotBlank() || f != null) && o == null) stringResource(R.string.err_need_odometer) else null)
        val log = data.serviceLog.filter { it.serviceId == id }
        if (log.isNotEmpty()) { Head(stringResource(R.string.history)); log.forEach { l -> Panel { Text(say.date(l.date), style = MaterialTheme.typography.titleMedium); l.odometer?.let { Text(say.number(Units.fromMetres(it, prefs.distance), 0) + " " + distanceUnit(prefs.distance)) }; l.cost?.let { Text(say.money(it, prefs.currency)) } } } }
        if (old != null) SoftButton(stringResource(R.string.delete_service), icon = R.drawable.ic_trash, colour = Ink.red) { remove = true }
    }
}

@Composable
private fun DoneDialog(vm: AppViewModel, s: ServiceJob, v: Vehicle, prefs: Prefs, say: Say, onClose: () -> Unit) {
    var date by rememberSaveable { mutableStateOf(vm.today.toEpochDay()) }; var odo by rememberSaveable { mutableStateOf(v.odometer?.let { say.plain(Units.fromMetres(it, prefs.distance), 0) }.orEmpty()) }; var cost by rememberSaveable { mutableStateOf("") }
    val o = Units.parseDistance(odo); val c = Units.parse(cost)
    AlertDialog(onClose, confirmButton = { TextButton({ onClose(); vm.serviceDone(s, LocalDate.ofEpochDay(date), o?.let { Units.toMetres(it, prefs.distance) }, c?.let { Math.round(it * 100) }) { vm.back() } }, enabled = (odo.isBlank() || o != null) && (cost.isBlank() || c != null)) { Text(stringResource(R.string.save)) } },
        dismissButton = { TextButton(onClose) { Text(stringResource(R.string.cancel)) } }, title = { Text(stringResource(R.string.service_done), style = MaterialTheme.typography.titleLarge) }, text = {
            Column(Modifier.verticalScroll(rememberScrollState()), Arrangement.spacedBy(10.dp)) {
                DateRow(stringResource(R.string.date), LocalDate.ofEpochDay(date), say) { date = it.toEpochDay() }
                Field(odo, { odo = it }, stringResource(R.string.odometer), number = true, suffix = distanceUnit(prefs.distance)); Field(cost, { cost = it }, stringResource(R.string.cost_optional), number = true, suffix = prefs.currency)
            }
        })
}
