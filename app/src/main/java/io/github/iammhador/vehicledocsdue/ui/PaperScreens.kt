package io.github.iammhador.vehicledocsdue.ui

import androidx.compose.ui.text.style.TextOverflow
import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.CalendarContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.*
import androidx.compose.ui.res.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.iammhador.vehicledocsdue.R
import io.github.iammhador.vehicledocsdue.data.*
import io.github.iammhador.vehicledocsdue.reminders.Reminders
import io.github.iammhador.vehicledocsdue.domain.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate

/** Re-reads something about the phone every time the person comes back to the app. */
@Composable
fun <T> resumed(first: T, read: () -> T): T {
    var v by remember { mutableStateOf(first) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { v = read() }
    return v
}

/** Asks for the notification permission once, then carries on either way. */
@Composable
fun rememberNotifyAsk(): (() -> Unit) -> Unit {
    val c = LocalContext.current
    var next by remember { mutableStateOf<(() -> Unit)?>(null) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { next?.invoke(); next = null }
    return { then ->
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(c, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            next = then; ask.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else then()
    }
}

fun Context.tryStart(i: Intent): Boolean = try { startActivity(i); true } catch (e: ActivityNotFoundException) { false } catch (e: SecurityException) { false }

@Composable
fun WalletScreen(vm: AppViewModel) {
    val data by vm.data.collectAsStateWithLifecycle()
    val prefs by vm.prefs.collectAsStateWithLifecycle()
    val say = rememberSay(); val moving = rememberMoving(prefs.simpleScene)
    var owner by rememberSaveable { mutableStateOf<String?>(null) }
    val owners = data.vehicles.map { it.id to it.nickname } + data.drivers.map { it.id to it.name }
    if (owner != null && owners.none { it.first == owner }) owner = null
    var find by rememberSaveable { mutableStateOf("") }; val q = if (owners.size > 10) find.trim() else ""; var asking by rememberSaveable { mutableStateOf(false) }
    val vehicles = remember(data) { data.vehicles.associateBy { it.id } }; val drivers = remember(data) { data.drivers.associateBy { it.id } }
    fun fits(text: String) = q.isEmpty() || text.contains(q, true)
    val papers = data.papers.filter { p -> (owner == null || p.ownerId == owner) && (q.isEmpty() || vehicles[p.ownerId].let { v -> val d = drivers[p.ownerId]; fits(p.title(vm.app.countries[v?.country ?: d?.country], say.lang)) || fits(v?.label ?: d?.name.orEmpty()) || fits(v?.plate.orEmpty()) }) }

    val today = vm.today
    val target = owner ?: vm.vehicleId?.takeIf { x -> owners.any { it.first == x } } ?: owners.firstOrNull()?.first
    val add = { if (target == null) vm.open(Go.vehicle(null)) else if (owner == null && owners.size > 1) asking = true else vm.open(Go.newPaper(target)) }
    if (asking) PickDialog(stringResource(R.string.whose_paper), data.vehicles.map { it.id to it.label } + data.drivers.map { it.id to it.name }, owners.size > 10, { asking = false }) { vm.open(Go.newPaper(it)) }
    val list = rememberLazyListState()
    LaunchedEffect(vm.showAll) { if (vm.showAll) { owner = null; find = ""; list.scrollToItem(0); vm.showAll = false } }
    val states = papers.map { if (it.finished) PaperStatus.VALID else statusOf(it.expiry, today) }
    // A reminder about services opens this page too, so they must be on it.
    val jobs = remember(data, today, prefs.offsets) { data.dueServices(today, prefs.offsets.maxOrNull() ?: 0) }.filter { (s, v) -> (owner == null || v.id == owner) && (fits(s.name) || fits(v.label)) }
    var allJobs by rememberSaveable { mutableStateOf(false) }
    // The first cards come out of the wallet, once per visit to this page.
    var out by remember { mutableStateOf(!moving) }
    LaunchedEffect(Unit) { delay(500); out = true }
    val width = Modifier.widthIn(max = 640.dp).fillMaxWidth()
    // Only the cards on the screen are built, so a fleet with a hundred papers opens quickly too.
    LazyColumn(Modifier.fillMaxSize().imePadding().windowInsetsPadding(WindowInsets.systemBars.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top)), list, contentPadding = PaddingValues(bottom = 36.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        item("top") {
            Column(width.zIndex(1f)) {
                TabTitle(stringResource(R.string.tab_papers), if (papers.isEmpty()) null else stringResource(R.string.add), Modifier.padding(start = 16.dp, end = 8.dp), add)
                if (owners.size > 1) Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), Arrangement.spacedBy(8.dp)) {
                    Choice(stringResource(R.string.all), owner == null) { owner = null }
                    owners.forEach { (id, n) -> Choice(n, owner == id) { owner = id } }
                }
                if (owners.size > 10) Field(find, { find = it }, stringResource(R.string.search), Modifier.padding(16.dp, 8.dp, 16.dp, 0.dp))
                Column(Modifier.padding(16.dp, 12.dp, 16.dp, 0.dp)) {
                    WalletBand(papers.size, states.count { it == PaperStatus.EXPIRED }, states.count { it == PaperStatus.SOON })
                    if (papers.isEmpty() && q.isNotEmpty()) { if (jobs.isEmpty()) Quiet(stringResource(R.string.nothing_found), Modifier.padding(top = 16.dp)) }
                    else if (papers.isEmpty()) EmptyState(R.drawable.ic_file, stringResource(R.string.wallet_empty), null) { MainButton(stringResource(if (target == null) R.string.add_vehicle else R.string.add_paper), icon = R.drawable.ic_plus, onClick = add) }
                }
            }
        }
        // The most urgent things first: late servicing, then papers that need attention, then other servicing, then the rest.
        val urgent = papers.indices.filter { states[it] == PaperStatus.EXPIRED || states[it] == PaperStatus.SOON }; val rest = papers.indices - urgent.toSet()
        val late = jobs.any { (s, v) -> s.dueState(v, today).overdue }
        fun cards(which: List<Int>, from: Int = 0) = itemsIndexed(which, { _, k -> papers[k].id }) { n, k ->
            val i = from + n; val p = papers[k]; val v = vehicles[p.ownerId]; val d = drivers[p.ownerId]
            val slide = remember { Animatable(if (!out && i < 5) 1f else 0f) }
            LaunchedEffect(Unit) { if (slide.value > 0f) { delay(30L * i); slide.animateTo(0f, tween(240, easing = FastOutSlowInEasing)) } }
            PaperCard(p, p.title(vm.app.countries[v?.country ?: d?.country], say.lang), v?.nickname ?: d?.name.orEmpty(), v?.plate.orEmpty(), say, states[k], today, CardColours[(p.templateId ?: p.name).hashCode().mod(CardColours.size)],
                width.padding(24.dp, if (n == 0) 12.dp else 8.dp, 24.dp, 0.dp).graphicsLayer { translationY = -40.dp.toPx() * slide.value; alpha = 1f - slide.value }) { vm.open(Go.paper(p.id)) }
        }
        if (jobs.isNotEmpty() && !late) cards(urgent)
        if (jobs.isNotEmpty()) item("services") {
            Column(width.padding(16.dp, 12.dp, 16.dp, 0.dp), Arrangement.spacedBy(8.dp)) {
                Head(stringResource(R.string.servicing))
                Group(*(if (allJobs) jobs else jobs.take(3)).map<Pair<ServiceJob, Vehicle>, @Composable () -> Unit> { (s, v) -> { ServiceRow(s, v, prefs, say, today, v.label) { vm.open(Go.service(v.id, s.id)) } } }.toTypedArray(), inset = 68.dp)
                if (jobs.size > 3 && !allJobs) WordButton(stringResource(R.string.show_more)) { allJobs = true }
                if (if (late) papers.isNotEmpty() else rest.isNotEmpty()) Head(stringResource(R.string.tab_papers))
            }
        }
        if (jobs.isNotEmpty() && !late) cards(rest, urgent.size) else cards(papers.indices.toList())
    }
}

@Composable
private fun PaperCard(p: Paper, title: String, owner: String, plate: String, say: Say, s: PaperStatus, today: LocalDate, edge: Color, modifier: Modifier, onClick: () -> Unit) {
    val side = roomy(); val left = p.expiry?.takeIf { !p.finished }?.let { daysLeft(it, today) }
    Row(modifier.fillMaxWidth().clip(R12).background(Ink.card).border(1.dp, Ink.line, R12).drawBehind {
        val w = 6.dp.toPx(); drawRect(if (Ink.dark) lerp(edge, Color.White, 0.35f) else edge, androidx.compose.ui.geometry.Offset(if (layoutDirection == LayoutDirection.Rtl) size.width - w else 0f, 0f), androidx.compose.ui.geometry.Size(w, size.height))
    }.clickable(onClick = onClick).heightIn(min = 84.dp).padding(18.dp, 12.dp, 16.dp, 12.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 4, overflow = TextOverflow.Ellipsis); Quiet(owner)
            if (plate.isNotBlank()) Text(plate, color = Ink.quiet, style = MaterialTheme.typography.bodySmall)
            if (!side || left == null || left < 0) StatusPill(s, if (p.finished) stringResource(R.string.finished) else left?.let { daysText(it) } ?: stringResource(R.string.no_date), Modifier.padding(top = 6.dp))
        }
        if (side && left != null && left >= 0) { // a big "3" on an expired paper reads like 3 days left
            val c = if (s == PaperStatus.VALID) Ink.text else s.softText(); val words = daysText(left)
            Column(Modifier.widthIn(max = 124.dp).clearAndSetSemantics { contentDescription = words }, horizontalAlignment = Alignment.End) {
                if (left == 0) Text(words, color = c, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.End)
                else {
                    Text(say.number(left), color = c, style = MaterialTheme.typography.displaySmall.tabular(), maxLines = 1)
                    Text(pluralStringResource(R.plurals.days_left_word, left), color = if (s == PaperStatus.VALID) Ink.quiet else c, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.End)
                }
            }
        }
    }
}

/** The wallet: how many papers, and how many need attention. */
@Composable
private fun WalletBand(count: Int, expired: Int, soon: Int, modifier: Modifier = Modifier) =
    Row(modifier.fillMaxWidth().shadow(4.dp, R16).clip(R16).background(Ink.leather).drawBehind {
        val pad = 6.dp.toPx()
        drawRoundRect(Ink.stitch, androidx.compose.ui.geometry.Offset(pad, pad), androidx.compose.ui.geometry.Size(size.width - 2 * pad, size.height - 2 * pad), androidx.compose.ui.geometry.CornerRadius(11.dp.toPx()),
            style = androidx.compose.ui.graphics.drawscope.Stroke(1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx()))))
    }.heightIn(min = 80.dp).padding(20.dp, 14.dp).semantics(mergeDescendants = true) { }, Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.app_name_short), color = Ink.onLeather, style = MaterialTheme.typography.titleLarge)
            Text(pluralStringResource(R.plurals.papers_count, count, count), color = Ink.onLeatherQuiet, style = MaterialTheme.typography.bodyMedium)
        }
        for ((n, s) in listOf(expired to PaperStatus.EXPIRED, soon to PaperStatus.SOON)) if (n > 0) Row(verticalAlignment = Alignment.CenterVertically) {
            StatusMark(s); Spacer(Modifier.width(6.dp)); Text(rememberSay().number(n), color = Ink.onLeather, style = MaterialTheme.typography.titleLarge.tabular())
        }
    }

@Composable
fun PaperScreen(vm: AppViewModel, id: String) {
    val data by vm.data.collectAsStateWithLifecycle(); val prefs by vm.prefs.collectAsStateWithLifecycle()
    val p = data.papers.firstOrNull { it.id == id } ?: return Gone(vm)
    val v = data.vehicles.firstOrNull { it.id == p.ownerId }; val d = data.drivers.firstOrNull { it.id == p.ownerId }
    val country = vm.app.countries[v?.country ?: d?.country]
    val say = rememberSay(); val c = LocalContext.current
    val title = p.title(country, say.lang)
    val s = if (p.finished) PaperStatus.VALID else statusOf(p.expiry, vm.today)
    val files = data.attachments.filter { it.paperId == id }
    val calendarTitle = stringResource(R.string.calendar_title, title)
    var remove by remember { mutableStateOf(false) }
    if (remove) Confirm(stringResource(R.string.delete_paper), stringResource(R.string.delete_paper_detail), stringResource(R.string.delete), { remove = false }, what = title + " · " + (v?.label ?: d?.name.orEmpty())) { vm.deletePaper(id) {} } // this screen closes itself once the paper is gone

    Page(title, vm::back, bottom = { if (!p.finished) MainButton(stringResource(if (p.expiry == null) R.string.add_date else R.string.renewed_it), icon = if (p.expiry == null) R.drawable.ic_calendar else R.drawable.ic_check) { vm.open(if (p.expiry == null) Go.editPaper(id) else Go.renew(id)) } }) {
        Column {
            if (title.length > 60) Text(title, Modifier.padding(bottom = 8.dp), style = MaterialTheme.typography.bodyLarge) // the heading above shows three lines at most
            Text(v?.nickname ?: d?.name.orEmpty(), style = MaterialTheme.typography.bodyLarge)
            if (!v?.plate.isNullOrBlank()) Quiet(v!!.plate)
        }
        val left = p.expiry?.let { daysLeft(it, vm.today) }; val big = !p.finished && left != null && left > 0
        val number: @Composable () -> Unit = { if (big) Rolling(say.number(left!!), MaterialTheme.typography.displayLarge, s.on()) else Ic(s.icon(), s.on(), 32.dp) }
        val words: @Composable () -> Unit = {
            if (big) Text(pluralStringResource(R.plurals.days_left_word, left!!), color = s.on(), style = MaterialTheme.typography.titleLarge)
            else Text(if (p.finished) stringResource(R.string.finished) else if (left == null) stringResource(R.string.no_date) else daysText(left), color = s.on(), style = MaterialTheme.typography.headlineLarge)
            if (p.expiry != null && !p.finished) Text(say.date(p.expiry), color = s.on(), style = MaterialTheme.typography.bodyLarge)
        }
        val panel = Modifier.fillMaxWidth().clip(R16).background(s.colour()).heightIn(min = 112.dp).padding(20.dp, 12.dp).semantics(mergeDescendants = true) { }
        if (roomy()) Row(panel, Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { number(); Column(Modifier.weight(1f)) { words() } } else Column(panel) { number(); words() }
        if (p.expiry != null && !p.finished) Row(verticalAlignment = Alignment.CenterVertically) {
            Ic(R.drawable.ic_bell, Ink.quiet, 20.dp); Spacer(Modifier.width(8.dp))
            val time = java.time.LocalTime.of(prefs.minuteOfDay / 60, prefs.minuteOfDay % 60)
            val item = Reminders.paperItem(p); val now = java.time.ZonedDateTime.now()
            val told by remember(item.key) { vm.app.db.dao().told(item.key) }.collectAsStateWithLifecycle(null)
            Quiet(if (!p.remind) stringResource(R.string.reminders_off_paper) else stringResource(R.string.next_reminder_at,
                say.date(ReminderPlanner.nextFire(listOf(item), prefs.offsets, now, time, told?.let { mapOf(item.key to it) }.orEmpty())!!.atZone(now.zone).toLocalDate()),
                android.text.format.DateFormat.getTimeFormat(c).format(java.util.GregorianCalendar(2026, 0, 1, time.hour, time.minute).time)))
        }
        Head(stringResource(R.string.photos))
        FilesRow(vm, id, files.sortedByDescending { it.updatedAt }, say)
        if (p.start != null || p.cost != null || p.notes.isNotBlank()) Group(
            p.start?.let { { ValueRow(stringResource(R.string.start_date), say.date(it)) } }, p.cost?.let { { ValueRow(stringResource(R.string.cost), say.money(it, prefs.currency)) } },
            if (p.notes.isNotBlank()) { { ValueRow(stringResource(R.string.notes), p.notes) } } else null)
        v?.let { car -> country?.let { k -> CountryRules.ruleFor(k, p.templateId.orEmpty(), car.facts())?.let { RuleNote(k, it, say) } } }
        val history = data.history.filter { it.paperId == id }
        if (history.isNotEmpty()) {
            Head(stringResource(R.string.history))
            Group(*history.map<PaperHistory, @Composable () -> Unit> { h -> { GroupRow(h.expiry?.let { stringResource(R.string.was_valid_until) + " " + say.date(it) } ?: stringResource(R.string.no_date), stringResource(R.string.renewed_on) + " " + say.date(h.renewedOn), minHeight = 60.dp,
                end = h.cost?.let { { Text(say.money(it, prefs.currency), style = MaterialTheme.typography.bodyLarge.tabular()) } }) } }.toTypedArray())
        }
        Flow2 {
            SoftButton(stringResource(R.string.edit), icon = R.drawable.ic_edit) { vm.open(Go.editPaper(id)) }
            if (p.expiry != null && !p.finished) SoftButton(stringResource(R.string.add_calendar), icon = R.drawable.ic_calendar) {
                // Neutral words, because calendars are often copied to a cloud account.
                val at = p.expiry.toEpochDay() * 86_400_000L
                if (!c.tryStart(Intent(Intent.ACTION_INSERT, CalendarContract.Events.CONTENT_URI).putExtra(CalendarContract.Events.TITLE, calendarTitle)
                        .putExtra(CalendarContract.EXTRA_EVENT_ALL_DAY, true).putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, at).putExtra(CalendarContract.EXTRA_EVENT_END_TIME, at + 86_400_000L))) vm.message = R.string.error_no_app
            }
        }
        DeleteButton(stringResource(R.string.delete_paper).trimEnd('?', '؟')) { remove = true }
    }
}

val LocalPlace = compositionLocalOf<String?> { null }
@Composable fun Gone(vm: AppViewModel) { val place = LocalPlace.current; LaunchedEffect(Unit) { vm.close(place) } }
/** A form can wait below another page that changes the same thing, such as a renewal. A field nobody touched then takes the new value. */
@Composable fun <T> Follow(now: T, field: MutableState<T>) {
    var seen by rememberSaveable { mutableStateOf(now) }
    LaunchedEffect(now) { if (now != seen) { if (field.value == seen) field.value = now; seen = now } }
}
fun money(text: String, currency: String) = Units.parseMoney(text, try { java.util.Currency.getInstance(currency).defaultFractionDigits == 3 } catch (e: IllegalArgumentException) { false })
@Composable fun Info(k: String, v: String) = Column(Modifier.fillMaxWidth().padding(vertical = 5.dp).semantics(mergeDescendants = true) { }) { Quiet(k); Text(v, style = MaterialTheme.typography.bodyLarge) }
@OptIn(ExperimentalLayoutApi::class)
@Composable fun Flow2(content: @Composable FlowRowScope.() -> Unit) = FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp), content = content)

/** Where a suggested date comes from, and how sure we are. */
@Composable
fun RuleNote(k: Country, r: Rule, say: Say) {
    val c = LocalContext.current
    val note = r.note[say.lang] ?: r.note["en"]
    if (note == null && r.source == null) return
    Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(4.dp)) {
        Head(stringResource(R.string.about_rule))
        if (note != null) Text(note, style = MaterialTheme.typography.bodyLarge.copy(textDirection = androidx.compose.ui.text.style.TextDirection.Content))
        Quiet(stringResource(if (r.firstMonths == null && r.later.isEmpty()) R.string.rule_no_date else if (k.status == "ready" && r.grade == "A" && (r.gradeLater ?: "A") == "A") R.string.rule_official else R.string.rule_secondary) + " " + stringResource(R.string.rule_checked, say.date(k.checked)))
        if (r.source != null) WordButton(stringResource(R.string.see_source), Modifier.offset(x = (-8).dp)) { c.tryStart(Intent(Intent.ACTION_VIEW, Uri.parse(r.source))) }
    }
}

@Composable
private fun FilesRow(vm: AppViewModel, paperId: String, files: List<Attachment>, say: Say) {
    val c = LocalContext.current
    var shot by rememberSaveable { mutableStateOf<String?>(null) }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        // The camera's own copy is not encrypted, so it is removed at once.
        shot?.let { val f = File(it); if (ok) vm.addFile(paperId, FileProvider.getUriForFile(c, c.packageName + ".files", f), f) else f.delete() }; shot = null
    }
    val photo = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { it?.let { u -> vm.addFile(paperId, u) } }
    val pdf = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { it?.let { u -> vm.addFile(paperId, u) } }
    var asking by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(vm.askPhoto) { if (vm.askPhoto == paperId) { asking = true; vm.askPhoto = null } }
    if (asking) AlertDialog({ asking = false }, confirmButton = {}, dismissButton = { TextButton({ asking = false }) { Text(stringResource(R.string.cancel)) } },
        title = { Text(stringResource(R.string.add_photo), style = MaterialTheme.typography.headlineSmall) }, text = { Column(Modifier.verticalScroll(rememberScrollState())) {
            @Composable fun way(icon: Int, text: Int, go: () -> Unit) = Row(Modifier.fillMaxWidth().clip(R12).clickable { asking = false; try { go() } catch (e: ActivityNotFoundException) { vm.message = R.string.error_no_app } }.heightIn(min = 56.dp).padding(8.dp), verticalAlignment = Alignment.CenterVertically) { Ic(icon, Ink.quiet); Spacer(Modifier.width(16.dp)); Text(stringResource(text), style = MaterialTheme.typography.bodyLarge) }
            way(R.drawable.ic_camera, R.string.take_photo) {
                val f = File(File(c.cacheDir, "shared").apply { mkdirs() }, "photo-" + newId() + ".jpg")
                val u = FileProvider.getUriForFile(c, c.packageName + ".files", f); shot = f.path; camera.launch(u)
            }
            way(R.drawable.ic_photo, R.string.choose_photo) { photo.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
            way(R.drawable.ic_file, R.string.choose_pdf) { pdf.launch(arrayOf("application/pdf", "image/*")) }
        } })
    val dashed = Modifier.clip(R8).background(Ink.card).drawBehind { val w = 1.dp.toPx(); drawRoundRect(Ink.outline, androidx.compose.ui.geometry.Offset(w / 2, w / 2), androidx.compose.ui.geometry.Size(size.width - w, size.height - w), androidx.compose.ui.geometry.CornerRadius(8.dp.toPx()),
        style = androidx.compose.ui.graphics.drawscope.Stroke(w, pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx())))) }.clickable(role = androidx.compose.ui.semantics.Role.Button) { asking = true }
    if (files.isEmpty()) Row(Modifier.fillMaxWidth().then(dashed).heightIn(min = 72.dp).padding(16.dp), Arrangement.Center, Alignment.CenterVertically) { Ic(R.drawable.ic_camera, Ink.orange); Spacer(Modifier.width(8.dp)); Text(stringResource(R.string.add_photo), color = Ink.orange, style = MaterialTheme.typography.titleMedium) }
    else Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
        files.forEachIndexed { i, f ->
            val label = stringResource(if (f.mime == "application/pdf") R.string.open_pdf else R.string.open_photo, i + 1)
            Column(Modifier.width(96.dp)) {
                Box(Modifier.size(96.dp, 128.dp).clip(R8).background(Ink.soft).border(1.dp, Ink.line, R8).clickable(onClickLabel = label) { vm.open(Go.photo(f.id)) }.semantics { contentDescription = label }, Alignment.Center) {
                    if (f.mime == "application/pdf") Column(horizontalAlignment = Alignment.CenterHorizontally) { Ic(R.drawable.ic_file, Ink.quiet, 32.dp); Text("PDF", style = MaterialTheme.typography.titleSmall) } else Photo(vm, f.id, 400, Modifier.fillMaxSize(), ContentScale.Crop) { Ic(R.drawable.ic_file, Ink.quiet, 32.dp) }
                }
                // After a renewal the old photo stays, so the date tells them apart.
                Text(stringResource(R.string.photo_added, say.date(java.time.Instant.ofEpochMilli(f.updatedAt).atZone(java.time.ZoneId.systemDefault()).toLocalDate())), Modifier.padding(top = 4.dp), Ink.quiet, style = MaterialTheme.typography.bodySmall)
            }
        }
        Column(Modifier.size(96.dp, 128.dp).then(dashed).padding(8.dp), Arrangement.Center, Alignment.CenterHorizontally) { Ic(R.drawable.ic_plus, Ink.orange); Text(stringResource(R.string.add_photo), color = Ink.orange, style = MaterialTheme.typography.titleSmall, textAlign = TextAlign.Center) }
    }
}

@Composable
private fun Photo(vm: AppViewModel, id: String, side: Int, modifier: Modifier, scale: ContentScale, bad: @Composable () -> Unit) {
    var failed by remember(id) { mutableStateOf(false) }
    val b by produceState<ImageBitmap?>(null, id) { value = withContext(Dispatchers.IO) { vm.app.vault.get(id)?.let { Vault.decode(it, side) }?.asImageBitmap() }; failed = value == null }
    if (failed) bad()
    b?.let { Image(it, null, modifier, contentScale = scale) }
}

@Composable
fun PhotoScreen(vm: AppViewModel, id: String) {
    val data by vm.data.collectAsStateWithLifecycle()
    val f = data.attachments.firstOrNull { it.id == id } ?: return Gone(vm)
    val c = LocalContext.current
    var remove by remember { mutableStateOf(false) }
    if (remove) Confirm(stringResource(R.string.delete_file), stringResource(R.string.delete_file_detail), stringResource(R.string.delete), { remove = false }) { vm.deleteFile(id) }
    var zoom by remember { mutableFloatStateOf(1f) }; var move by remember { mutableStateOf(androidx.compose.ui.geometry.Offset.Zero) }
    val state = rememberTransformableState { z, o, _ -> zoom = (zoom * z).coerceIn(1f, 6f); move = if (zoom == 1f) androidx.compose.ui.geometry.Offset.Zero else move + o }
    fun share() {
        // Another app needs a readable copy. It is removed from the cache within a day.
        val out = File(File(c.cacheDir, "shared").apply { mkdirs() }, "paper-" + newId().take(8) + if (f.mime == "application/pdf") ".pdf" else ".jpg")
        val bytes = vm.app.vault.get(id) ?: run { vm.message = R.string.error_open; return }
        try { out.writeBytes(bytes) } catch (e: java.io.IOException) { out.delete(); vm.message = R.string.error_storage; return }
        val u = FileProvider.getUriForFile(c, c.packageName + ".files", out)
        val i = if (f.mime == "application/pdf") Intent(Intent.ACTION_VIEW).setDataAndType(u, f.mime) else Intent(Intent.ACTION_SEND).setType(f.mime).putExtra(Intent.EXTRA_STREAM, u).apply { clipData = android.content.ClipData.newRawUri(null, u) }
        if (!c.tryStart(Intent.createChooser(i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), null))) vm.message = R.string.error_no_app
    }
    DarkBars(true)
    Column(Modifier.fillMaxSize().background(Ink.photoGround).systemBarsPadding()) {
        Box(Modifier.weight(1f).fillMaxWidth().clipToBounds().transformable(state), Alignment.Center) {
            if (f.mime == "application/pdf") Text("PDF", color = Color.White, style = MaterialTheme.typography.displayLarge)
            else Photo(vm, id, 4096, Modifier.fillMaxSize().graphicsLayer { scaleX = zoom; scaleY = zoom; translationX = move.x; translationY = move.y }, ContentScale.Fit) { Text(stringResource(R.string.error_open), Modifier.padding(24.dp), Color.White, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center) }
        }
        Box(Modifier.padding(16.dp)) { Flow2 {
            SoftButton(stringResource(R.string.back), icon = R.drawable.ic_back, onClick = vm::back)
            SoftButton(stringResource(if (f.mime == "application/pdf") R.string.open else R.string.share), icon = R.drawable.ic_share) { share() }
            SoftButton(stringResource(R.string.delete), icon = R.drawable.ic_trash, colour = Ink.alarm) { remove = true }
        } }
    }
}

/** Splits a translated sentence at %1$s and so on, so each language can keep its own word order. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Sentence(text: String, slots: List<@Composable () -> Unit>) = FlowRow(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
    val parts = Regex("%(\\d)\\\$s").findAll(text); var at = 0
    @Composable fun words(s: String) = s.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }.forEach { Text(it, Modifier.align(Alignment.CenterVertically).clearAndSetSemantics { }, Ink.quiet, style = MaterialTheme.typography.headlineMedium) }
    parts.forEach { m ->
        words(text.substring(at, m.range.first)); at = m.range.last + 1
        val mark = text.substring(at).takeWhile { it in ".,।؟?:" }; at += mark.length
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f, false)) { slots[m.groupValues[1].toInt() - 1]() }
            if (mark.isNotEmpty()) Text(mark, Modifier.padding(start = 3.dp).clearAndSetSemantics { }, Ink.quiet, style = MaterialTheme.typography.headlineMedium)
        }
    }
    words(text.substring(at))
}

@Composable
fun Slot(text: String, filled: Boolean, label: String, onClick: () -> Unit) =
    Box(Modifier.clip(R8).clickable(onClick = onClick).semantics(mergeDescendants = true) { role = androidx.compose.ui.semantics.Role.Button }.clearAndSetSemantics { contentDescription = "$label: $text"; role = androidx.compose.ui.semantics.Role.Button; onClick { onClick(); true } }.heightIn(min = 48.dp), Alignment.Center) {
        Box(Modifier.clip(R8).background(if (filled) Ink.orangeSoft else Ink.card).then(if (filled) Modifier else Modifier.drawBehind {
            val w = 1.5.dp.toPx(); drawRoundRect(Ink.orange, androidx.compose.ui.geometry.Offset(w / 2, w / 2), androidx.compose.ui.geometry.Size(size.width - w, size.height - w), androidx.compose.ui.geometry.CornerRadius(8.dp.toPx()),
                style = androidx.compose.ui.graphics.drawscope.Stroke(w, pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx()))))
        }).padding(8.dp, 4.dp)) { Text(text, color = if (filled) Ink.orangeText else Ink.orange, style = MaterialTheme.typography.headlineMedium) }
    }

@Composable
fun offsetsText(offsets: List<Int>, say: Say): String = offsets.maxOrNull()?.let { if (it == 0) stringResource(R.string.same_day) else pluralStringResource(R.plurals.days, it, it) } ?: stringResource(R.string.same_day)

@Composable
fun EditPaperScreen(vm: AppViewModel, id: String?, ownerId: String?, template: String?) {
    val data by vm.data.collectAsStateWithLifecycle(); val prefs by vm.prefs.collectAsStateWithLifecycle()
    val old = data.papers.firstOrNull { it.id == id }
    if (id != null && old == null) return Gone(vm)
    val say = rememberSay()
    var owner by rememberSaveable { mutableStateOf(old?.ownerId ?: ownerId!!) }
    val v = data.vehicles.firstOrNull { it.id == owner }; val d = data.drivers.firstOrNull { it.id == owner }
    if (v == null && d == null) return Gone(vm)
    val country = vm.app.countries[v?.country ?: d?.country]
    val kind = if (v != null) "vehicle" else "driver"
    fun nameOf(t: String?) = country?.papers?.firstOrNull { it.id == t }?.names?.inLanguage(say.lang)
    var tid by rememberSaveable { mutableStateOf(old?.templateId ?: template) }
    var name by rememberSaveable { mutableStateOf(old?.title(country, say.lang) ?: nameOf(template).orEmpty()) }
    val expiryField = rememberSaveable { mutableStateOf(old?.expiry?.toEpochDay()) }; var expiry by expiryField
    val startField = rememberSaveable { mutableStateOf(old?.start?.toEpochDay()) }; var start by startField
    val shownCost = old?.cost?.let { say.plain(it / 100.0) }.orEmpty()
    val costField = rememberSaveable { mutableStateOf(shownCost) }; var cost by costField
    var notes by rememberSaveable { mutableStateOf(old?.notes.orEmpty()) }
    val rule = if (v != null && country != null && tid != null) CountryRules.ruleFor(country, tid!!, v.facts()) else null
    var optional by rememberSaveable { mutableStateOf(old?.optional ?: (rule?.optional == true)) }
    var remind by rememberSaveable { mutableStateOf(old?.remind ?: true) }
    var pick by rememberSaveable { mutableStateOf(if (old == null && template == null) "paper" else "") }
    var custom by rememberSaveable { mutableStateOf(false) }
    val finishedField = rememberSaveable { mutableStateOf(old?.finished ?: false) }; var finished by finishedField
    if (old != null) { Follow(old.expiry?.toEpochDay(), expiryField); Follow(old.start?.toEpochDay(), startField); Follow(shownCost, costField); Follow(old.finished, finishedField) }
    val ask = rememberNotifyAsk()
    val templates = if (v != null && country != null) CountryRules.suggestions(country, v.facts()).map { it.template } else country?.papers.orEmpty().filter { it.owner == kind }

    // Kept by drivers in many countries. We have no rules for these, so only the name is filled in.
    val licence = stringResource(R.string.driver_licence)
    val extra = if (kind == "driver") listOfNotNull(licence.takeIf { templates.none { t -> t.id == "licence" } }, stringResource(R.string.driver_medical), stringResource(R.string.driver_permit)) else emptyList()
    // A licence belongs to a person, but people look for it here, next to the papers of the vehicle.
    val toDriver = if (kind == "vehicle" && old == null && expiry == null && start == null && cost.isBlank() && notes.isBlank()) listOf(">" to licence) else emptyList()
    when (pick) {
        "paper" -> PickDialog(stringResource(R.string.which_paper), templates.map { it.id to it.names.inLanguage(say.lang) } + extra.map { "=$it" to it } + toDriver + ("" to stringResource(R.string.other_paper)), false, { pick = "" }) { t ->
            if (t == ">") { if (data.drivers.isEmpty()) { vm.back(); vm.open(Go.driver(null)) } else pick = "licence" }
            else if (t.startsWith("=")) { custom = false; tid = null; name = t.drop(1) } else if (t.isEmpty()) { custom = true; tid = null; name = "" } else { custom = false; tid = t; name = nameOf(t).orEmpty(); if (v != null) optional = CountryRules.ruleFor(country!!, t, v.facts())?.optional == true }
        }
        // Never guess whose licence it is.
        "licence" -> PickDialog(stringResource(R.string.whose_paper), data.drivers.map { it.id to it.name } + ("" to stringResource(R.string.add_driver)), data.drivers.size > 10, { pick = "" }) { t ->
            val x = data.drivers.firstOrNull { it.id == t }; vm.back(); vm.open(if (x == null) Go.driver(null) else Go.newPaper(x.id, "licence".takeIf { vm.app.countries[x.country] != null }))
        }
        "owner" -> PickDialog(stringResource(R.string.whose_paper), data.vehicles.map { it.id to it.label } + data.drivers.map { it.id to it.name }, data.vehicles.size + data.drivers.size > 10, { pick = "" }, owner) { if (it != owner) { owner = it; val n = data.vehicles.any { x -> x.id == it }; if ((v != null) != n) { tid = null; custom = true } } }
        "date" -> DateDialog(expiry?.let(LocalDate::ofEpochDay), { pick = "" }) { expiry = it.toEpochDay() }
    }
    val money = if (cost.isBlank()) null else money(cost, prefs.currency)
    val costBad = cost.isNotBlank() && money == null
    Page(stringResource(if (old == null) R.string.add_paper else R.string.edit_paper), vm::back, bottom = {
        MainButton(stringResource(if (expiry == null) R.string.save_without_date else R.string.save), enabled = name.isNotBlank() && !costBad) {
            // Keep a paper's identity in step with its country file, unless it was renamed.
            val p = (old ?: Paper(ownerType = kind, ownerId = owner, name = name)).copy(ownerType = kind, ownerId = owner, templateId = tid, name = name.trim(), expiry = expiry?.let(LocalDate::ofEpochDay),
                start = start?.let(LocalDate::ofEpochDay), cost = money?.let { Math.round(it * 100) }, notes = notes.trim(), optional = optional, remind = remind, finished = finished && expiry == null)
            val go = { vm.savePaper(p) { vm.back(); if (old == null) vm.open(Go.paper(p.id)) }; Unit }
            if (expiry != null && remind) ask(go) else go()
        }
    }, form = listOf(owner, tid, name, expiry, start, cost, notes, optional, remind, finished)) {
        Sentence(stringResource(if ((prefs.offsets.maxOrNull() ?: 0) == 0) R.string.paper_sentence_same else R.string.paper_sentence), listOf(
            { Slot(name.ifBlank { stringResource(R.string.slot_paper) }, name.isNotBlank(), stringResource(R.string.which_paper)) { pick = "paper" } },
            { Slot(v?.nickname ?: d!!.name, true, stringResource(R.string.whose_paper)) { pick = "owner" } },
            { Slot(expiry?.let { say.date(LocalDate.ofEpochDay(it)) } ?: stringResource(R.string.slot_date), expiry != null, stringResource(R.string.expiry_date)) { pick = "date" } },
            // Only words: these days are the same for all papers, and are changed in More.
            { Text(offsetsText(prefs.offsets, say), Modifier.heightIn(min = 48.dp).wrapContentHeight(), Ink.text, style = MaterialTheme.typography.headlineMedium) },
        ))
        if (custom || (tid == null && name.isNotBlank())) Field(name, { name = it; tid = null }, stringResource(R.string.paper_name))
        if (expiry != null && expiry != old?.expiry?.toEpochDay() && expiry!! < vm.today.toEpochDay()) Warn(stringResource(R.string.date_past))
        if (old == null) Quiet(stringResource(R.string.photos_after_save))
        if (old == null && expiry == null && rule != null && v != null) CountryRules.firstDue(rule, v.facts(), vm.today)?.let { Suggest(it, say) { expiry = it.toEpochDay() } }
        MoreDetails(old != null, costBad) {
            if (old != null && expiry != null) DateRow(stringResource(R.string.expiry_date), expiry?.let(LocalDate::ofEpochDay), say, { expiry = null }) { expiry = it.toEpochDay() }
            DateRow(stringResource(R.string.start_date_optional), start?.let(LocalDate::ofEpochDay), say, { start = null }) { start = it.toEpochDay() }
            Field(cost, { cost = it }, stringResource(R.string.cost_optional), number = true, suffix = prefs.currency, errorText = if (costBad) stringResource(R.string.err_number) else null)
            Field(notes, { notes = it }, stringResource(R.string.notes_optional), lines = 2)
            Toggle(stringResource(R.string.remind_me), remind) { remind = it }
            Toggle(stringResource(R.string.is_optional), optional, stringResource(R.string.is_optional_detail)) { optional = it }
            if (expiry == null) Toggle(stringResource(R.string.no_more), finished, stringResource(R.string.no_more_detail)) { finished = it }
        }
        if (rule != null && country != null) RuleNote(country, rule, say)
    }
}

@Composable
fun Suggest(date: LocalDate, say: Say, onUse: () -> Unit) = Panel(colour = Ink.yellowSoft) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) { Text(stringResource(R.string.suggested_date, say.date(date)), style = MaterialTheme.typography.titleMedium); Text(stringResource(R.string.please_confirm), style = MaterialTheme.typography.bodyMedium) }
        Spacer(Modifier.width(8.dp)); WordButton(stringResource(R.string.use_date), colour = Ink.orangeText, onClick = onUse)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OffsetsDialog(vm: AppViewModel, prefs: Prefs, say: Say, onClose: () -> Unit) {
    var set by remember { mutableStateOf(prefs.offsets.toSet()) }
    AlertDialog(onClose, confirmButton = { TextButton({ vm.settings { it.copy(offsets = set.sortedDescending()) }; onClose() }, enabled = set.isNotEmpty()) { Text(stringResource(R.string.save)) } }, dismissButton = { TextButton(onClose) { Text(stringResource(R.string.cancel)) } },
        title = { Text(stringResource(R.string.reminder_days), style = MaterialTheme.typography.titleLarge) }, text = {
            Column(Modifier.verticalScroll(rememberScrollState()), Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.reminder_days_detail))
                Flow2 { (listOf(90, 60, 30, 14, 7, 3, 1, 0) + prefs.offsets).distinct().sortedDescending().forEach { n -> Choice(if (n == 0) stringResource(R.string.same_day) else pluralStringResource(R.plurals.days, n, n), n in set, many = true) { set = if (n in set) set - n else set + n } } }
            }
        })
}

@Composable
fun RenewScreen(vm: AppViewModel, id: String) {
    val data by vm.data.collectAsStateWithLifecycle(); val prefs by vm.prefs.collectAsStateWithLifecycle()
    val p = data.papers.firstOrNull { it.id == id } ?: return Gone(vm)
    val v = data.vehicles.firstOrNull { it.id == p.ownerId }; val d = data.drivers.firstOrNull { it.id == p.ownerId }
    val country = vm.app.countries[v?.country ?: d?.country]; val say = rememberSay()
    val title = p.title(country, say.lang)
    var done by rememberSaveable { mutableStateOf(false) }
    if (done) return Renewed(title, p, v, v?.label ?: d?.name.orEmpty(), prefs, say, p.finished || (p.expiry != null && p.expiry >= vm.today), data.papersOf(p.ownerId).size, if (vm.beforeRenewal?.first?.id == p.id) ({ vm.undoRenewal { vm.back() } }) else null, { vm.askPhoto = p.id; vm.back(); vm.open(Go.paper(p.id)) }) { vm.renewed(p.id) }
    val from = remember { p.expiry ?: vm.today }; 
    val rule = if (v != null && country != null && p.templateId != null) CountryRules.ruleFor(country, p.templateId, v.facts()) else null
    val next = if (rule != null && v != null) CountryRules.nextDue(rule, v.facts(), from)?.takeIf { it >= vm.today } else null
    val last = rule != null && v != null && CountryRules.isLastPayment(rule, v.facts(), from)
    var expiry by rememberSaveable { mutableStateOf<Long?>(null) }
    var start by rememberSaveable { mutableStateOf<Long?>(null) }
    var cost by rememberSaveable { mutableStateOf("") }
    var finish by rememberSaveable { mutableStateOf(last) }
    val money = if (cost.isBlank()) null else money(cost, prefs.currency); val bad = cost.isNotBlank() && money == null
    val date = expiry?.let(LocalDate::ofEpochDay)
    Page(stringResource(R.string.renew_title, title), vm::back, about = v?.label ?: d?.name, bottom = {
        if (!finish && date == null) Quiet(stringResource(R.string.choose_date))
        MainButton(stringResource(R.string.mark_renewed), enabled = (finish || date != null) && !bad, icon = R.drawable.ic_check) {
            vm.renew(p, start?.let(LocalDate::ofEpochDay), if (finish) null else date, money?.let { Math.round(it * 100) }) { done = true }
        }
    }, form = listOf(expiry, start, cost, finish)) {
        if (last) Panel(colour = Ink.greenSoft) { Text(stringResource(R.string.last_payment), style = MaterialTheme.typography.titleMedium); Text(stringResource(R.string.please_confirm)) }
        if (!finish) {
            if (next != null && date == null) Suggest(next, say) { expiry = next.toEpochDay() }
            if (p.expiry != null) Quiet(stringResource(R.string.valid_until, say.date(p.expiry)))
            Head(stringResource(R.string.new_expiry))
            DateRow(stringResource(R.string.date_on_new_paper), date, say) { expiry = it.toEpochDay() }
            Quiet(stringResource(R.string.quick_from, say.date(from)))
            Flow2 { listOf(6 to R.string.plus_6m, 12 to R.string.plus_1y, 24 to R.string.plus_2y, 60 to R.string.plus_5y).forEach { (m, t) -> val x = from.plusMonths(m.toLong()); Choice(stringResource(t), date == x) { expiry = x.toEpochDay() } } }
            if (date != null && date < vm.today) Warn(stringResource(R.string.date_past))
            else if (date != null && date <= from) Warn(stringResource(R.string.date_not_later))
        }
        MoreDetails(last, bad) {
        Toggle(stringResource(R.string.no_more), finish, stringResource(R.string.no_more_detail)) { finish = it }
        DateRow(stringResource(R.string.start_date_optional), start?.let(LocalDate::ofEpochDay), say, { start = null }) { start = it.toEpochDay() }
        Field(cost, { cost = it }, stringResource(R.string.cost_optional), number = true, suffix = prefs.currency, errorText = if (bad) stringResource(R.string.err_number) else null)
        }
        if (rule != null && country != null) RuleNote(country, rule, say)
    }
}

/** The stamp lands, then the card moves to the wallet, over a road under a clear sky. */
@Composable
private fun Renewed(title: String, p: Paper, v: Vehicle?, whose: String, prefs: Prefs, say: Say, good: Boolean, count: Int, onUndo: (() -> Unit)?, onPhoto: () -> Unit, onDone: () -> Unit) {
    DarkBars(!good)
    val moving = rememberMoving(prefs.simpleScene); val touch = LocalHapticFeedback.current
    val stamp = remember { Animatable(if (moving) 0f else 1f) }; val away = remember { Animatable(if (moving) 0f else 1f) }
    LaunchedEffect(Unit) {
        if (moving) { delay(250); stamp.animateTo(1f, tween(180, easing = FastOutLinearInEasing)) }
        touch.performHapticFeedback(HapticFeedbackType.LongPress)
        if (moving) { delay(400); away.animateTo(1f, tween(300, easing = FastOutSlowInEasing)) }
    }
    Box(Modifier.fillMaxSize()) {
        LittleWorld(if (good) PaperStatus.VALID else PaperStatus.EXPIRED, VehicleType.of(v?.type ?: "car").art, BodyColours[(v?.colour ?: 0).mod(BodyColours.size)], moving, Modifier.fillMaxSize().padding(bottom = if (onUndo != null) 186.dp else 130.dp))
        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
            Column(Modifier.weight(1f).statusBarsPadding().verticalScroll(rememberScrollState()).widthIn(max = 480.dp).padding(24.dp, 40.dp, 24.dp, 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Column(Modifier.graphicsLayer { translationY = away.value * 24.dp.toPx() }.fillMaxWidth().shadow(4.dp, R12).clip(R12).background(Ink.card).border(1.dp, Ink.line, R12).padding(24.dp)) {
                    Text(title, style = MaterialTheme.typography.headlineMedium); Text(whose, style = MaterialTheme.typography.bodyLarge)
                    Text(p.expiry?.let { stringResource(R.string.valid_until, say.date(it)) } ?: stringResource(R.string.finished), Modifier.padding(top = 4.dp), style = MaterialTheme.typography.titleLarge)
                    if (good) Box(Modifier.align(Alignment.End).padding(top = 20.dp, bottom = 12.dp, end = 4.dp).graphicsLayer { val k = 1.6f - 0.6f * stamp.value; scaleX = k; scaleY = k; alpha = 0.85f * stamp.value; rotationZ = -8f }
                        .border(3.dp, Ink.greenText, R8).padding(16.dp, 4.dp)) { Text(stringResource(R.string.stamp_valid), color = Ink.greenText, style = MaterialTheme.typography.headlineLarge) }
                }
                WalletBand(count, 0, 0, Modifier.graphicsLayer { alpha = away.value }.padding(top = 16.dp))
            }
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp, 24.dp)).background(Ink.paper).navigationBarsPadding().padding(16.dp), Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally) {
                SoftButton(stringResource(R.string.add_new_photo), Modifier.widthIn(max = 640.dp).fillMaxWidth(), R.drawable.ic_camera, onClick = onPhoto)
                MainButton(stringResource(R.string.done), Modifier.widthIn(max = 640.dp), onClick = onDone)
                if (onUndo != null) WordButton(stringResource(R.string.undo), onClick = onUndo)
            }
        }
    }
}
