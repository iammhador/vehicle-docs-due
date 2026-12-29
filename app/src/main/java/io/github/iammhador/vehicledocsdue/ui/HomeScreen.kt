package io.github.iammhador.vehicledocsdue.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.*
import androidx.compose.ui.platform.*
import androidx.compose.ui.res.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.iammhador.vehicledocsdue.R
import io.github.iammhador.vehicledocsdue.data.*
import io.github.iammhador.vehicledocsdue.domain.*
import io.github.iammhador.vehicledocsdue.reminders.Reminders

@Composable
fun VehicleChips(vehicles: List<Vehicle>, chosen: String?, status: (Vehicle) -> PaperStatus, onAdd: (() -> Unit)?, onPick: (String) -> Unit) {
    // Scrolls sideways only, so the page itself never jumps.
    val scroll = rememberScrollState(); val starts = remember { mutableStateMapOf<String, Int>() }; val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val margin = with(LocalDensity.current) { 60.dp.roundToPx() }
    LaunchedEffect(chosen, starts[chosen]) { starts[chosen]?.let { scroll.animateScrollTo((it - margin).coerceAtLeast(0)) } }
    Row(Modifier.fillMaxWidth().horizontalScroll(scroll).padding(horizontal = 20.dp), Arrangement.spacedBy(8.dp)) {
        vehicles.forEach { v ->
            val s = status(v)
            val mark: (@Composable () -> Unit)? = if (s == PaperStatus.SOON || s == PaperStatus.EXPIRED) { { Box(Modifier.size(22.dp).clip(CircleShape).background(s.colour()), Alignment.Center) { Ic(s.icon(), s.on(), 14.dp, statusWord(s)) } } } else null
            Choice(v.nickname, v.id == chosen, Modifier.onPlaced { val row = it.parentLayoutCoordinates?.size?.width ?: 0; val x = it.positionInParent().x.toInt(); starts[v.id] = if (rtl) row - x - it.size.width else x }, icon = mark) { onPick(v.id) }
        }
        if (onAdd != null) Surface(onAdd, Modifier.size(48.dp), shape = RoundedCornerShape(16.dp), color = Ink.soft) { Box(contentAlignment = Alignment.Center) { Ic(R.drawable.ic_plus, label = stringResource(R.string.add_vehicle)) } }
    }
}

@Composable
fun RoadSign(status: PaperStatus, title: String, detail: String?, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null) {
    val c by animateColorAsState(status.colour(), label = "sign")
    val on = status.on()
    // Two rods hold the sign from above the screen.
    Column(modifier.drawBehind {
        for (x in listOf(0.2f, 0.8f)) drawRect(Brush.horizontalGradient(listOf(Color(0xFFD5DAE0), Color(0xFF7D8590)), size.width * x - 3.dp.toPx(), size.width * x + 3.dp.toPx()),
            androidx.compose.ui.geometry.Offset(size.width * x - 3.dp.toPx(), -120.dp.toPx()), androidx.compose.ui.geometry.Size(6.dp.toPx(), 130.dp.toPx()))
    }, horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.fillMaxWidth().shadow(8.dp, RoundedCornerShape(18.dp)).clip(RoundedCornerShape(18.dp)).background(c).then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(4.dp).border(2.5.dp, on, RoundedCornerShape(14.dp)).padding(16.dp, 12.dp).semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
            Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
            Ic(status.icon(), on, 34.dp)
            Column(Modifier.weight(1f)) {
                Text(title, color = on, style = MaterialTheme.typography.headlineMedium)
                if (detail != null) Text(detail, color = on, style = MaterialTheme.typography.bodyLarge)
            }
        }
    }
}

@Composable
fun HomeScreen(vm: AppViewModel) {
    val data by vm.data.collectAsStateWithLifecycle()
    val prefs by vm.prefs.collectAsStateWithLifecycle()
    val say = rememberSay(); val today = vm.today
    val vehicle = data.vehicles.firstOrNull { it.id == vm.vehicleId } ?: data.firstVehicle(today)
    // Stay on this vehicle, also when another one becomes more urgent.
    LaunchedEffect(vehicle?.id) { if (vm.vehicleId == null && vehicle != null) vm.selectVehicle(vehicle.id) }
    val country = vm.app.countries[vehicle?.country]
    val papers = vehicle?.let { data.papersOf(it.id) }.orEmpty()
    val undated = papers.filter { !it.finished && it.expiry == null }.let { all -> all.filter { !it.optional }.ifEmpty { if (papers.all { it.finished || it.expiry == null }) all else emptyList() } }
    val status = if (papers.isNotEmpty() && papers.all { it.finished }) PaperStatus.VALID else papers.status(today)
    val next = papers.mostUrgent(today)
    val moving = rememberMoving(prefs.simpleScene)
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val list by rememberUpdatedState(data.vehicles); val current by rememberUpdatedState(vehicle)
    val scroll = rememberScrollState(); val skyEnd = with(LocalDensity.current) { 300.dp.toPx() }
    val past by remember { derivedStateOf { scroll.value > skyEnd } } // the sky has moved away behind the clock
    DarkBars(sky(status).dark && !past)
    val worldLabel = stringResource(R.string.swipe_vehicle)

    Box(Modifier.fillMaxSize()) {
    Column(Modifier.fillMaxSize().verticalScroll(scroll).navigationBarsPadding()) {
        Box(Modifier.fillMaxWidth().pointerInput(rtl) {
            var sum = 0f
            detectHorizontalDragGestures({ sum = 0f }, onDragEnd = {
                val i = list.indexOfFirst { it.id == current?.id }
                val step = if (sum < -80.dp.toPx()) 1 else if (sum > 80.dp.toPx()) -1 else 0
                list.getOrNull(i + if (rtl) -step else step)?.let { if (step != 0) vm.selectVehicle(it.id) }
            }) { _, x -> sum += x }
        }) {
            LittleWorld(status, VehicleType.of(vehicle?.type ?: "motorcycle").art, BodyColours[(vehicle?.colour ?: 0).mod(BodyColours.size)], moving, Modifier.matchParentSize())
            Column(Modifier.statusBarsPadding().padding(20.dp, 14.dp, 20.dp, 0.dp).widthIn(max = 560.dp).align(Alignment.TopCenter)) {
                val title: String; val detail: String?
                val nextName = next?.title(country, say.lang).orEmpty()
                val left = next?.expiry?.let { daysLeft(it, today) }
                when {
                    // Never say that all is well while a date is missing.
                    undated.isNotEmpty() && status in setOf(PaperStatus.NONE, PaperStatus.VALID) -> { title = pluralStringResource(R.plurals.papers_no_date, undated.size, undated.size); detail = stringResource(R.string.no_date_detail) }
                    status == PaperStatus.NONE -> { title = stringResource(R.string.sign_add_first); detail = stringResource(R.string.sign_add_first_detail) }
                    status == PaperStatus.VALID -> { title = stringResource(R.string.sign_all_valid); detail = left?.let { stringResource(R.string.sign_next, nextName, daysText(it)) } }
                    else -> { title = nextName; detail = left?.let { daysText(it) } }
                }
                RoadSign(if (undated.isNotEmpty() && status == PaperStatus.VALID) PaperStatus.NONE else status, title, detail) { if (undated.isNotEmpty() && status in setOf(PaperStatus.NONE, PaperStatus.VALID)) vm.open(Go.paper(undated[0].id)) else if (next != null) vm.open(Go.paper(next.id)) else if (vehicle != null) vm.open(Go.newPaper(vehicle.id)) else vm.open(Go.vehicle(null)) }
                Spacer(Modifier.height(262.dp))
            }
        }
        Column(Modifier.offset(y = (-26).dp).clip(RoundedCornerShape(30.dp, 30.dp)).background(Ink.paper).padding(top = 18.dp, bottom = 100.dp), Arrangement.spacedBy(14.dp)) {
            Box(Modifier.semantics { contentDescription = worldLabel }) { VehicleChips(data.vehicles, vehicle?.id, { data.status(it.id, today) }, { vm.open(Go.vehicle(null)) }) { vm.selectVehicle(it) } }
            Column(Modifier.padding(horizontal = 20.dp), Arrangement.spacedBy(14.dp)) {
                if (prefs.dataDamaged) Panel(colour = Ink.redSoft) {
                    Text(stringResource(R.string.data_damaged), style = MaterialTheme.typography.titleMedium); Text(stringResource(R.string.data_damaged_detail))
                    MainButton(stringResource(R.string.restore), Modifier.padding(top = 10.dp)) { vm.restore = RestoreState.Idle; vm.open(Go.RESTORE) }
                    TextButton({ vm.settings { it.copy(dataDamaged = false) } }) { Text(stringResource(R.string.start_again)) }
                }
                NotifyWarning(vm)
                // The road sign is about the vehicle. A driver's own papers must not wait at the bottom of the page.
                data.drivers.forEach { d ->
                    val s = data.status(d.id, today)
                    if (s == PaperStatus.EXPIRED || s == PaperStatus.SOON) Panel(colour = s.soft(), onClick = { vm.open(Go.driver(d.id)) }) {
                        val worst = data.papersOf(d.id).mostUrgent(today)
                        Row(verticalAlignment = Alignment.CenterVertically) { Ic(s.icon()); Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(d.name, style = MaterialTheme.typography.titleMedium)
                                worst?.expiry?.let { Text(worst.title(vm.app.countries[d.country], say.lang) + " · " + daysText(daysLeft(it, today)), style = MaterialTheme.typography.bodyMedium) }
                            }; Ic(R.drawable.ic_next, Ink.quiet) }
                    }
                }
                if (makerTip() != null && !prefs.seenCheck && data.papers.any { it.expiry != null }) Panel(colour = Ink.yellowSoft, onClick = { vm.open(Go.CHECK) }) {
                    Row(verticalAlignment = Alignment.CenterVertically) { Ic(R.drawable.ic_bell); Spacer(Modifier.width(12.dp)); Text(stringResource(R.string.tip_title), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium); Ic(R.drawable.ic_next, Ink.quiet) }
                }
                if (vehicle == null) MainButton(stringResource(R.string.add_vehicle), icon = R.drawable.ic_plus) { vm.open(Go.vehicle(null)) }
                else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f), Arrangement.spacedBy(6.dp)) {
                            Text(vehicle.nickname, Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineMedium)
                            if (vehicle.plate.isNotBlank()) Plate(vehicle.plate)
                        }
                        IconButton({ vm.open(Go.vehicle(vehicle.id)) }, Modifier.size(52.dp)) { Ic(R.drawable.ic_edit, label = stringResource(R.string.edit_vehicle)) }
                    }
                    papers.forEach { PaperRow(it, it.title(country, say.lang), say, today) { vm.open(Go.paper(it.id)) } }
                    MainButton(stringResource(R.string.add_paper), icon = R.drawable.ic_plus) { vm.open(Go.newPaper(vehicle.id)) }

                    // Photos and dates live only on this phone until they are backed up.
                    if (data.papers.size > 1 && prefs.changedSinceBackup && prefs.autoFolder == null && System.currentTimeMillis() - prefs.lastBackup > 30L * 86_400_000) Panel(colour = Ink.yellowSoft, onClick = { vm.open(Go.BACKUP) }) {
                        Row(verticalAlignment = Alignment.CenterVertically) { Ic(R.drawable.ic_cloud); Spacer(Modifier.width(12.dp)); Column(Modifier.weight(1f)) { Text(stringResource(R.string.save_cloud), style = MaterialTheme.typography.titleMedium); Text(stringResource(R.string.last_backup, ago(prefs.lastBackup, say)), style = MaterialTheme.typography.bodyMedium) }; Ic(R.drawable.ic_next, Ink.quiet) }
                    }
                    val missing = country?.let { CountryRules.suggestions(it, vehicle.facts()) }.orEmpty().filter { s -> papers.none { it.templateId == s.template.id } }
                    if (missing.isNotEmpty()) {
                        Head(stringResource(R.string.suggested_for, countryName(country!!, say)))
                        missing.forEach { s ->
                            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).border(1.5.dp, Ink.line, RoundedCornerShape(18.dp)).clickable { vm.open(Go.newPaper(vehicle.id, s.template.id)) }.heightIn(min = 56.dp).padding(16.dp, 10.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(s.template.names.inLanguage(say.lang), style = MaterialTheme.typography.bodyLarge)
                                    if (s.rule.status == "suspended") Quiet(stringResource(R.string.suspended)) else if (s.rule.optional) Quiet(stringResource(R.string.optional))
                                }
                                Ic(R.drawable.ic_plus, Ink.orange)
                            }
                        }
                    }
                    val jobs = data.services.filter { it.vehicleId == vehicle.id }
                    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                        Head(stringResource(R.string.servicing), Modifier.weight(1f))
                        TextButton({ vm.open(Go.service(vehicle.id, null)) }) { Text(stringResource(R.string.add_service)) }
                    }
                    if (jobs.isEmpty()) Quiet(stringResource(R.string.service_hint))
                    jobs.forEach { ServiceRow(it, vehicle, prefs, say, today) { vm.open(Go.service(vehicle.id, it.id)) } }
                }
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                    Head(stringResource(R.string.drivers), Modifier.weight(1f))
                    TextButton({ vm.open(Go.driver(null)) }) { Text(stringResource(R.string.add_driver)) }
                }
                if (data.drivers.isEmpty()) Quiet(stringResource(R.string.drivers_empty))
                data.drivers.forEach { d ->
                    val s = data.status(d.id, today)
                    Panel(onClick = { vm.open(Go.driver(d.id)) }) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Ic(R.drawable.ic_person); Spacer(Modifier.width(12.dp)); Column(Modifier.weight(1f)) { Text(d.name, style = MaterialTheme.typography.titleMedium); StatusPill(s, statusWord(s), Modifier.padding(top = 6.dp)) }
                        }
                    }
                }
            }
        }
    }
    if (past) Box(Modifier.fillMaxWidth().windowInsetsTopHeight(WindowInsets.statusBars).background(Ink.paper))
    }
}

@Composable
fun statusWord(s: PaperStatus) = stringResource(when (s) { PaperStatus.VALID -> R.string.status_valid; PaperStatus.SOON -> R.string.status_soon; PaperStatus.EXPIRED -> R.string.status_expired; PaperStatus.NONE -> R.string.status_none })

@Composable
fun PaperRow(p: Paper, title: String, say: Say, today: java.time.LocalDate, onClick: () -> Unit) {
    val s = if (p.finished) PaperStatus.VALID else statusOf(p.expiry, today)
    Panel(onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(48.dp).clip(RoundedCornerShape(16.dp)).background(s.soft()), Alignment.Center) { Ic(if (p.expiry == null && !p.finished) R.drawable.ic_calendar else s.icon(), Ink.text) }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(if (p.finished) stringResource(R.string.finished) else p.expiry?.let { daysText(daysLeft(it, today)) } ?: stringResource(R.string.no_date), style = MaterialTheme.typography.bodyMedium)
                if (p.expiry != null && !p.finished) Quiet(say.date(p.expiry))
            }
            Ic(R.drawable.ic_next, Ink.quiet)
        }
    }
}

@Composable
fun ServiceRow(s: ServiceJob, v: Vehicle, prefs: Prefs, say: Say, today: java.time.LocalDate, onClick: () -> Unit) {
    val due = s.dueState(v, today)
    val st = if (due.overdue) PaperStatus.EXPIRED else if (due.soon) PaperStatus.SOON else PaperStatus.VALID
    Panel(onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(48.dp).clip(RoundedCornerShape(16.dp)).background(st.soft()), Alignment.Center) { Ic(R.drawable.ic_wrench) }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(s.name, style = MaterialTheme.typography.titleMedium)
                due.date?.let { Text(say.date(it), style = MaterialTheme.typography.bodyMedium) }
                due.metresLeft?.let { m ->
                    val n = say.number(Units.fromMetres(kotlin.math.abs(m), prefs.distance), 0) + " " + distanceUnit(prefs.distance)
                    Text(stringResource(if (m > 0) R.string.distance_left else R.string.distance_over, n), style = MaterialTheme.typography.bodyMedium)
                }
                // Under the name, so that large text does not squeeze it.
                StatusPill(st, stringResource(if (due.overdue) R.string.service_overdue else if (due.soon) R.string.status_soon else R.string.service_ok), Modifier.padding(top = 6.dp))
            }
        }
    }
}

/** Shown when reminders cannot be delivered at all. */
@Composable
fun NotifyWarning(vm: AppViewModel) {
    val c = LocalContext.current
    val ok = resumed(true) { Reminders.canNotify(c) }
    val data by vm.data.collectAsStateWithLifecycle()
    if (!ok && data.papers.any { it.expiry != null }) Panel(colour = Ink.redSoft, onClick = { vm.open(Go.CHECK) }) {
        Row(verticalAlignment = Alignment.CenterVertically) { Ic(R.drawable.ic_bell, Ink.red); Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) { Text(stringResource(R.string.notify_off), style = MaterialTheme.typography.titleMedium); Text(stringResource(R.string.notify_off_detail), style = MaterialTheme.typography.bodyMedium) } }
    }
}
