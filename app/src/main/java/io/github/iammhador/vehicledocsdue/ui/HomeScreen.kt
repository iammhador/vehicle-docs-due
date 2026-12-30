package io.github.iammhador.vehicledocsdue.ui

import androidx.compose.ui.text.style.TextOverflow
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
    Row(Modifier.fillMaxWidth().horizontalScroll(scroll).padding(horizontal = 16.dp), Arrangement.spacedBy(8.dp)) {
        vehicles.forEach { v ->
            val s = status(v)
            val mark: (@Composable () -> Unit)? = if (s == PaperStatus.SOON || s == PaperStatus.EXPIRED) { { StatusMark(s) } } else null
            Choice(v.nickname, v.id == chosen, Modifier.onPlaced { val row = it.parentLayoutCoordinates?.size?.width ?: 0; val x = it.positionInParent().x.toInt(); starts[v.id] = if (rtl) row - x - it.size.width else x }, icon = mark) { onPick(v.id) }
        }
        if (onAdd != null) Surface(onAdd, shape = R12, color = Ink.card, border = BorderStroke(1.dp, Ink.line)) { Box(Modifier.size(40.dp), Alignment.Center) { Ic(R.drawable.ic_plus, size = 20.dp, label = stringResource(R.string.add_vehicle)) } }
    }
}

/** The one bold thing in the app: a sign hanging from a gantry over the road. */
@Composable
fun RoadSign(status: PaperStatus, title: String, detail: String?, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null) {
    val c by animateColorAsState(status.colour(), label = "sign")
    val on = status.on()
    Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.fillMaxWidth().height(4.dp).background(Ink.beam)) { Box(Modifier.fillMaxWidth().height(1.dp).background(Ink.beamLight)) }
        Row(Modifier.padding(horizontal = 16.dp).widthIn(max = 560.dp).fillMaxWidth().drawBehind {
            // Two hangers, and nothing that crosses the clock.
            for (x in listOf(0.22f, 0.78f)) drawRect(Ink.beam, androidx.compose.ui.geometry.Offset(size.width * x - 3.dp.toPx(), 0f), androidx.compose.ui.geometry.Size(6.dp.toPx(), 9.dp.toPx()))
        }.padding(top = 8.dp).shadow(4.dp, R8).clip(R8).background(c).then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(4.dp).border(1.5.dp, on.copy(alpha = 0.6f), RoundedCornerShape(5.dp)).heightIn(min = 56.dp).padding(12.dp, 6.dp).semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
            Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Ic(status.icon(), on, 32.dp)
            Column(Modifier.weight(1f)) {
                Text(title, color = on, style = MaterialTheme.typography.headlineMedium, maxLines = if (LocalConfiguration.current.screenHeightDp < 480) 2 else 3, // on its side, a phone has no room above the vehicle
                     overflow = TextOverflow.Ellipsis)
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
    val country = vm.app.countries[vehicle?.country]; val marks = remember(data, today) { data.attention(today) }
    val papers = vehicle?.let { data.papersOf(it.id) }.orEmpty()
    val undated = papers.filter { !it.finished && it.expiry == null }.let { all -> all.filter { !it.optional }.ifEmpty { if (papers.all { it.finished || it.expiry == null }) all else emptyList() } }
    val status = if (papers.isNotEmpty() && papers.all { it.finished }) PaperStatus.VALID else papers.status(today)
    val next = papers.mostUrgent(today)
    val moving = rememberMoving(prefs.simpleScene)
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val list by rememberUpdatedState(data.vehicles); val current by rememberUpdatedState(vehicle)
    val scroll = rememberScrollState(); val skyEnd = with(LocalDensity.current) { 210.dp.toPx() }
    val low = onItsSide() // two panes
    val wide = LocalConfiguration.current.screenWidthDp >= 600
    val past by remember { derivedStateOf { scroll.value > skyEnd } } // the sky has moved away behind the clock
    DarkBars(if (!past || low) sky(status).dark else Ink.dark)
    val worldLabel = stringResource(R.string.swipe_vehicle)

    val context = LocalContext.current; val canNotify = resumed(true) { Reminders.canNotify(context) }
    val heldBack = resumed(false) { Reminders.isHeldBack(context) }
    var mayPause by remember { mutableStateOf(false) }; resumed(0) { unusedOff(context) { mayPause = it == false }; 0 }
    val world: @Composable (Modifier, Dp) -> Unit = { m, room ->
        Box(m.fillMaxWidth().pointerInput(rtl) {
            var sum = 0f
            detectHorizontalDragGestures({ sum = 0f }, onDragEnd = {
                val i = list.indexOfFirst { it.id == current?.id }
                val step = if (sum < -80.dp.toPx()) 1 else if (sum > 80.dp.toPx()) -1 else 0
                list.getOrNull(i + if (rtl) -step else step)?.let { if (step != 0) vm.selectVehicle(it.id) }
            }) { _, x -> sum += x }
        }) {
            LittleWorld(status, VehicleType.of(vehicle?.type ?: "motorcycle").art, BodyColours[(vehicle?.colour ?: 0).mod(BodyColours.size)], moving, Modifier.matchParentSize(), room)
            Column(Modifier.statusBarsPadding().padding(top = 4.dp)) {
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
                Spacer(Modifier.height(room))
            }
        }
    }
    val side = Modifier.padding(horizontal = 16.dp)
    val sheet: @Composable () -> Unit = {
        Column(Modifier.widthIn(max = 640.dp).fillMaxWidth().padding(top = 12.dp, bottom = 24.dp), Arrangement.spacedBy(12.dp)) {
            val warnings = buildList<@Composable () -> Unit> {
                if (!canNotify && data.papers.any { it.expiry != null }) add { NoteRow(PaperStatus.EXPIRED, R.drawable.ic_bell, stringResource(R.string.notify_off), stringResource(R.string.notify_off_detail)) { vm.open(Go.CHECK) } }
                else if (heldBack && data.papers.any { it.expiry != null }) add { NoteRow(PaperStatus.EXPIRED, R.drawable.ic_bell, stringResource(R.string.notify_off), stringResource(R.string.check_battery_stop)) { vm.open(Go.CHECK) } }
                if (prefs.cameLate) add { NoteRow(PaperStatus.SOON, R.drawable.ic_bell, stringResource(R.string.came_late), stringResource(R.string.came_late_detail)) { vm.open(Go.CHECK) } }
                // People who trust the automatic backup may never open the Backup page.
                if (prefs.autoError) add { NoteRow(PaperStatus.EXPIRED, R.drawable.ic_cloud, stringResource(R.string.auto_failed), stringResource(R.string.auto_failed_detail)) { vm.open(Go.BACKUP) } }
                // The sign speaks of one vehicle. "All papers valid" must not hide that another one is late.
                val others = data.vehicles.filter { it.id != vehicle?.id && marks.getValue(it.id) >= PaperStatus.SOON }.sortedByDescending { marks.getValue(it.id) }
                if (others.isNotEmpty()) add { val s = marks.getValue(others[0].id)
                    NoteRow(s, s.icon(), pluralStringResource(R.plurals.others_need, others.size, others.size), others.take(3).joinToString(", ") { it.nickname } + if (others.size > 3) "…" else "") { vm.allPapers() } }
                // The road sign is about the vehicle. A driver's own papers must not wait at the bottom of the page.
                data.drivers.map { it to data.status(it.id, today) }.filter { it.second == PaperStatus.EXPIRED || it.second == PaperStatus.SOON }.sortedByDescending { it.second == PaperStatus.EXPIRED }.forEach { (d, s) ->
                    val worst = data.papersOf(d.id).mostUrgent(today)
                    add { NoteRow(s, s.icon(), d.name, worst?.expiry?.let { worst.title(vm.app.countries[d.country], say.lang) + " · " + daysText(daysLeft(it, today)) }) { vm.open(Go.driver(d.id)) } }
                }
                // Android pauses apps nobody opens for months: that is how most people use this one. So this stays until it is fixed.
                if ((mayPause || (makerTip() != null && !prefs.seenCheck)) && data.papers.any { it.expiry != null }) add { NoteRow(PaperStatus.SOON, R.drawable.ic_bell, stringResource(R.string.tip_title), stringResource(R.string.tip_detail)) { vm.open(Go.CHECK) } }
            }
            if (prefs.dataDamaged || warnings.isNotEmpty()) Column(side, Arrangement.spacedBy(8.dp)) {
                if (prefs.dataDamaged) Panel(colour = Ink.redSoft) {
                    Text(stringResource(R.string.data_damaged), style = MaterialTheme.typography.titleMedium); Text(stringResource(R.string.data_damaged_detail), style = MaterialTheme.typography.bodyMedium)
                    MainButton(stringResource(R.string.restore), Modifier.padding(top = 12.dp)) { vm.restore = RestoreState.Idle; vm.open(Go.RESTORE) }
                    WordButton(stringResource(R.string.start_again), colour = Ink.text) { vm.settings { it.copy(dataDamaged = false) } }
                }
                warnings.take(3).forEach { it() }
            }
            if (vehicle == null) Box(side) { EmptyState(R.drawable.ic_car, stringResource(R.string.add_vehicle), stringResource(R.string.need_vehicle)) { MainButton(stringResource(R.string.add_vehicle), icon = R.drawable.ic_plus) { vm.open(Go.vehicle(null)) } } }
            else {
                Box(Modifier.semantics { contentDescription = worldLabel }) { VehicleChips(data.vehicles, vehicle.id, { marks.getValue(it.id) }, { vm.open(Go.vehicle(null)) }) { vm.selectVehicle(it) } }
                Row(side.fillMaxWidth().heightIn(min = 48.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                    Box(Modifier.weight(1f, false)) { if (vehicle.plate.isNotBlank()) Plate(vehicle.plate) else Quiet(stringResource(typeNames.getValue(VehicleType.of(vehicle.type)))) }
                    WordButton(stringResource(R.string.edit), icon = R.drawable.ic_edit) { vm.open(Go.vehicle(vehicle.id)) }
                }
                Column(side, Arrangement.spacedBy(8.dp)) {
                    if (papers.isEmpty()) MainButton(stringResource(R.string.add_paper), icon = R.drawable.ic_plus) { vm.open(Go.newPaper(vehicle.id)) }
                    else Group(*papers.map<Paper, @Composable () -> Unit> { p -> { PaperRow(p, p.title(country, say.lang), say, today) { vm.open(Go.paper(p.id)) } } }.toTypedArray(), { AddRow(stringResource(R.string.add_paper)) { vm.open(Go.newPaper(vehicle.id)) } }, inset = 68.dp)
                    val missing = country?.let { CountryRules.suggestions(it, vehicle.facts()) }.orEmpty().filter { s -> papers.none { it.templateId == s.template.id } }
                    var all by androidx.compose.runtime.saveable.rememberSaveable(vehicle.id) { mutableStateOf(false) }
                    if (missing.isNotEmpty()) {
                        Head(stringResource(R.string.suggested_for, countryName(country!!, say)))
                        Group(*(if (all) missing else missing.take(3)).map<SuggestedPaper, @Composable () -> Unit> { s -> {
                            GroupRow(s.template.names.inLanguage(say.lang), if (s.rule.status == "suspended") stringResource(R.string.suspended) else if (s.rule.optional) stringResource(R.string.optional) else null, minHeight = 56.dp,
                                onClick = { vm.open(Go.newPaper(vehicle.id, s.template.id)) }) { Ic(R.drawable.ic_plus, Ink.orange, 20.dp) } } }.toTypedArray())
                        if (missing.size > 3 && !all) WordButton(stringResource(R.string.show_more)) { all = true }
                    }
                    val jobs = data.services.filter { it.vehicleId == vehicle.id }
                    HeadAdd(stringResource(R.string.servicing), stringResource(R.string.add), stringResource(R.string.add_service)) { vm.open(Go.service(vehicle.id, null)) }
                    if (jobs.isEmpty()) Quiet(stringResource(R.string.service_hint))
                    else Group(*jobs.map<ServiceJob, @Composable () -> Unit> { j -> { ServiceRow(j, vehicle, prefs, say, today) { vm.open(Go.service(vehicle.id, j.id)) } } }.toTypedArray(), inset = 68.dp)
                }
            }
            Column(side, Arrangement.spacedBy(8.dp)) {
                HeadAdd(stringResource(R.string.drivers), stringResource(R.string.add), stringResource(R.string.add_driver)) { vm.open(Go.driver(null)) }
                if (data.drivers.isEmpty()) Quiet(stringResource(R.string.drivers_empty))
                else Group(*data.drivers.map<Driver, @Composable () -> Unit> { d -> {
                    val s = data.status(d.id, today)
                    GroupRow(d.name, null, { Tile(R.drawable.ic_person) }, { vm.open(Go.driver(d.id)) }, minHeight = 64.dp) { StatusPill(s, statusWord(s)) }
                } }.toTypedArray(), inset = 68.dp)
                // Photos and dates live only on this phone until they are backed up.
                if (data.papers.isNotEmpty() && prefs.changedSinceBackup && prefs.autoFolder == null && System.currentTimeMillis() - prefs.lastBackup !in 0L..30L * 86_400_000)
                    Box(Modifier.padding(top = 12.dp)) { NoteRow(PaperStatus.SOON, R.drawable.ic_cloud, stringResource(R.string.backup_hint), stringResource(R.string.last_backup, ago(prefs.lastBackup, say))) { vm.open(Go.BACKUP) } }
            }
        }
    }
    if (low) Box(Modifier.fillMaxSize().background(sky(status).top)) { Row(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.systemBars.only(WindowInsetsSides.Horizontal))) {
        BoxWithConstraints(Modifier.weight(0.44f).fillMaxHeight()) { world(Modifier.fillMaxHeight(), (maxHeight - 110.dp).coerceIn(90.dp, 220.dp)) }
        // The sky goes on behind the clock, so its icons can be read over both halves.
        Column(Modifier.weight(0.56f).fillMaxHeight().statusBarsPadding().background(Ink.paper).verticalScroll(rememberScrollState())) { sheet() }
    } } else Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().verticalScroll(scroll), horizontalAlignment = Alignment.CenterHorizontally) {
            world(Modifier, if (LocalConfiguration.current.screenHeightDp < 480) 120.dp else if (wide) 220.dp else 164.dp)
            Column(Modifier.offset(y = (-20).dp).clip(RoundedCornerShape(24.dp, 24.dp)).background(Ink.paper).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) { sheet() }
        }
        if (past) Box(Modifier.fillMaxWidth().windowInsetsTopHeight(WindowInsets.statusBars).background(Ink.paper))
    }
}

@Composable
fun AddRow(text: String, onClick: () -> Unit) = Row(Modifier.fillMaxWidth().clickable(onClick = onClick).heightIn(min = 56.dp).padding(16.dp, 8.dp), verticalAlignment = Alignment.CenterVertically) {
    Box(Modifier.width(40.dp), Alignment.Center) { Ic(R.drawable.ic_plus, Ink.orange) }; Spacer(Modifier.width(12.dp)); Text(text, color = Ink.orange, style = MaterialTheme.typography.titleMedium)
}

/** A coloured note that opens something. */
@Composable
fun NoteRow(s: PaperStatus, icon: Int, title: String, detail: String?, onClick: () -> Unit) = Panel(colour = s.soft(), onClick = onClick) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Ic(icon, s.softText()); Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) { Text(title, color = s.softText(), style = MaterialTheme.typography.titleMedium); if (detail != null) Text(detail, style = MaterialTheme.typography.bodyMedium) }
        Ic(R.drawable.ic_next, s.softText(), 20.dp)
    }
}

@Composable
fun statusWord(s: PaperStatus) = stringResource(when (s) { PaperStatus.VALID -> R.string.status_valid; PaperStatus.SOON -> R.string.status_soon; PaperStatus.EXPIRED -> R.string.status_expired; PaperStatus.NONE -> R.string.status_none })

@Composable
fun PaperRow(p: Paper, title: String, say: Say, today: java.time.LocalDate, onClick: () -> Unit) {
    val s = if (p.finished) PaperStatus.VALID else statusOf(p.expiry, today)
    val undated = p.expiry == null && !p.finished
    val words = p.expiry?.takeIf { !p.finished }?.let { daysText(daysLeft(it, today)) }.orEmpty()
    // Neither a long word such as "certificate" nor the date may be broken to make room for the days.
    val under = words.length + maxOf(title.split(" ").maxOf { it.length } + 2, p.expiry?.let { say.date(it).length } ?: 0) > (26 + (LocalConfiguration.current.screenWidthDp.coerceAtMost(640) - 360) / 8) / LocalDensity.current.fontScale
    GroupRow(title, if (p.finished) stringResource(R.string.finished) else p.expiry?.let(say::date) ?: stringResource(R.string.add_date),
        { Tile(if (undated) R.drawable.ic_calendar else s.icon(), s.soft(), s.softText()) }, onClick, if (undated) Ink.orange else Ink.quiet, titleLines = 4,
        endUnder = under, end = if (words.isEmpty()) null else { { StatusPill(s, words, icon = undated) } }) // the tile at the start already shows the icon
}

@Composable
fun ServiceRow(s: ServiceJob, v: Vehicle, prefs: Prefs, say: Say, today: java.time.LocalDate, whose: String? = null, onClick: (() -> Unit)?) {
    val due = s.dueState(v, today)
    val st = if (due.overdue) PaperStatus.EXPIRED else if (due.soon || due.ask) PaperStatus.SOON else PaperStatus.VALID
    val far = due.metresLeft?.let { m -> stringResource(if (m > 0) R.string.distance_left else R.string.distance_over, say.number(Units.fromMetres(kotlin.math.abs(m), prefs.distance), 0) + " " + distanceUnit(prefs.distance)) }
    GroupRow(s.name, due.date?.let(say::date), { Tile(R.drawable.ic_wrench, st.soft(), st.softText()) }, onClick, titleLines = 4, more = { if (whose != null) Quiet(whose); if (due.ask) Text(stringResource(R.string.service_ask), style = MaterialTheme.typography.bodyMedium) else if (far != null) Quiet(far) }) {
        StatusPill(st, stringResource(if (due.overdue) R.string.service_overdue else if (due.soon) R.string.status_soon else if (due.ask) R.string.service_check else R.string.service_ok))
    }
}
