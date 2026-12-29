package io.github.iammhador.vehicledocsdue.ui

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
    val papers = data.papers.filter { owner == null || it.ownerId == owner }

    // One colour per kind of paper, moved on by one when the card above already has it.
    val colours = papers.fold(emptyList<Color>()) { a, p ->
        var n = (p.templateId ?: p.name).hashCode().mod(CardColours.size)
        if (a.lastOrNull() == CardColours[n]) n = (n + 1) % CardColours.size
        a + CardColours[n]
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).systemBarsPadding().padding(top = 18.dp, bottom = 110.dp)) {
        Text(stringResource(R.string.tab_papers), Modifier.padding(horizontal = 20.dp).semantics { heading() }, style = MaterialTheme.typography.headlineLarge)
        Spacer(Modifier.height(10.dp))
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 20.dp), Arrangement.spacedBy(8.dp)) {
            Choice(stringResource(R.string.all), owner == null) { owner = null }
            owners.forEach { (id, n) -> Choice(n, owner == id) { owner = id } }
        }
        Spacer(Modifier.height(22.dp))
        Column(Modifier.padding(horizontal = 20.dp)) {
            papers.forEachIndexed { i, p ->
                val v = data.vehicles.firstOrNull { it.id == p.ownerId }; val d = data.drivers.firstOrNull { it.id == p.ownerId }
                val slide = remember(p.id) { Animatable(if (moving) 1f else 0f) }
                LaunchedEffect(p.id) { delay(40L * (papers.size - i).coerceAtMost(8)); slide.animateTo(0f, spring(0.78f, 240f)) }
                PaperCard(p, p.title(vm.app.countries[v?.country ?: d?.country], say.lang), v?.nickname ?: d?.name.orEmpty(), v?.plate.orEmpty(), say, vm.today, i, colours[i],
                    Modifier.graphicsLayer { translationY = slide.value * 420f; alpha = 1f - slide.value * 0.6f }) { vm.open(Go.paper(p.id)) }
            }
            WalletFront(papers.size, Modifier.offset(y = if (papers.isEmpty()) 0.dp else (-22).dp))
            if (papers.isEmpty()) { Spacer(Modifier.height(14.dp)); Quiet(stringResource(R.string.wallet_empty)) }
            val target = owner ?: vm.vehicleId ?: owners.firstOrNull()?.first
            if (target != null) MainButton(stringResource(R.string.add_paper), Modifier.padding(top = 10.dp), icon = R.drawable.ic_plus) { vm.open(Go.newPaper(target)) }
        }
    }
}

@Composable
private fun PaperCard(p: Paper, title: String, owner: String, plate: String, say: Say, today: LocalDate, i: Int, c: Color, modifier: Modifier, onClick: () -> Unit) {
    val s = if (p.finished) PaperStatus.VALID else statusOf(p.expiry, today)
    val shape = RoundedCornerShape(22.dp)
    // Each card is taller than it needs to be and slips under the next one.
    Box(modifier.fillMaxWidth().layoutOverlap(if (i == 0) 0.dp else 26.dp).shadow(6.dp, shape).clip(shape).background(c).drawBehind {
        for (k in 0..4) drawCircle(Color.White.copy(alpha = 0.07f), 40.dp.toPx() + k * 26.dp.toPx(), androidx.compose.ui.geometry.Offset(size.width * 0.95f, 0f), style = androidx.compose.ui.graphics.drawscope.Stroke(1.5.dp.toPx()))
    }.clickable(onClick = onClick).padding(18.dp, 16.dp, 18.dp, 40.dp)) {
        CompositionLocalProvider(LocalContentColor provides Color.White) {
            Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(4.dp)) {
                Text(title, style = MaterialTheme.typography.titleLarge)
                Text(listOf(owner, plate).filter { it.isNotBlank() }.joinToString(" · "), style = MaterialTheme.typography.bodyMedium)
                StatusPill(s, if (p.finished) stringResource(R.string.finished) else p.expiry?.let { daysText(daysLeft(it, today)) } ?: stringResource(R.string.no_date), Modifier.padding(top = 4.dp))
            }
        }
    }
}

private fun Modifier.layoutOverlap(by: Dp) = layout { m, c ->
    val p = m.measure(c); val o = by.roundToPx()
    layout(p.width, (p.height - o).coerceAtLeast(0)) { p.place(0, -o) }
}

@Composable
private fun WalletFront(count: Int, modifier: Modifier) {
    val shape = RoundedCornerShape(16.dp, 16.dp, 30.dp, 30.dp)
    Box(modifier.fillMaxWidth().heightIn(min = 118.dp).shadow(14.dp, shape).clip(shape).background(Brush.verticalGradient(listOf(Color(0xFF7B4426), Color(0xFF55290F)))).drawBehind {
        val pad = 8.dp.toPx()
        drawRoundRect(Color(0xFFE0A873), androidx.compose.ui.geometry.Offset(pad, pad), androidx.compose.ui.geometry.Size(size.width - 2 * pad, size.height - 2 * pad), androidx.compose.ui.geometry.CornerRadius(22.dp.toPx()),
            style = androidx.compose.ui.graphics.drawscope.Stroke(1.6.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f))))
    }.padding(24.dp, 22.dp), Alignment.CenterStart) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.app_name_short), color = Color(0xFFFFE9D2), style = MaterialTheme.typography.headlineMedium)
                Text(pluralStringResource(R.plurals.papers_count, count, count), color = Color(0xFFFFE9D2), style = MaterialTheme.typography.bodyMedium)
            }
            Box(Modifier.size(54.dp, 40.dp).clip(RoundedCornerShape(20.dp, 6.dp, 6.dp, 20.dp)).background(Ink.orange), Alignment.CenterStart) { Box(Modifier.padding(start = 12.dp).size(15.dp).clip(CircleShape).background(Color(0xFFFFD27A))) }
        }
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
    if (remove) Confirm(stringResource(R.string.delete_paper), stringResource(R.string.delete_paper_detail), stringResource(R.string.delete), { remove = false }) { vm.deletePaper(id) {} } // this screen closes itself once the paper is gone

    Page(title, vm::back, bottom = { if (!p.finished) MainButton(stringResource(if (p.expiry == null) R.string.add_date else R.string.renew), icon = if (p.expiry == null) R.drawable.ic_calendar else R.drawable.ic_check) { vm.open(if (p.expiry == null) Go.editPaper(id) else Go.renew(id)) } }) {
        Text(listOf(v?.nickname ?: d?.name.orEmpty(), v?.plate.orEmpty()).filter { it.isNotBlank() }.joinToString(" · "), style = MaterialTheme.typography.bodyLarge)
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(30.dp)).background(s.colour()).padding(24.dp).semantics(mergeDescendants = true) { }, horizontalAlignment = Alignment.CenterHorizontally) {
            Ic(s.icon(), s.on(), 30.dp)
            val left = p.expiry?.let { daysLeft(it, vm.today) }
            if (p.finished) Text(stringResource(R.string.finished), color = s.on(), style = MaterialTheme.typography.headlineLarge, textAlign = TextAlign.Center)
            else if (left == null) Text(stringResource(R.string.no_date), color = s.on(), style = MaterialTheme.typography.headlineLarge)
            else {
                if (left != 0) Rolling(say.number(kotlin.math.abs(left)), MaterialTheme.typography.displayLarge, s.on())
                Text(if (left == 0) stringResource(R.string.due_today) else pluralStringResource(if (left > 0) R.plurals.days_left_word else R.plurals.days_over_word, kotlin.math.abs(left)), color = s.on(), style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
                Text(say.date(p.expiry), color = s.on(), style = MaterialTheme.typography.bodyLarge)
            }
        }
        if (p.expiry != null && !p.finished) Row(verticalAlignment = Alignment.CenterVertically) {
            Ic(R.drawable.ic_bell, Ink.quiet, 20.dp); Spacer(Modifier.width(8.dp))
            val time = java.time.LocalTime.of(prefs.minuteOfDay / 60, prefs.minuteOfDay % 60)
            Quiet(if (!p.remind) stringResource(R.string.reminders_off_paper) else stringResource(R.string.next_reminder_at,
                say.date(ReminderPlanner.nextSlot(p.expiry, prefs.offsets, ReminderPlanner.countedDay(java.time.ZonedDateTime.now(), time))),
                android.text.format.DateFormat.getTimeFormat(c).format(java.util.GregorianCalendar(2026, 0, 1, time.hour, time.minute).time)))
        }
        FilesRow(vm, id, files.sortedByDescending { it.updatedAt }, say)
        if (p.start != null || p.cost != null || p.notes.isNotBlank()) Panel {
            p.start?.let { Info(stringResource(R.string.start_date), say.date(it)) }
            p.cost?.let { Info(stringResource(R.string.cost), say.money(it, prefs.currency)) }
            if (p.notes.isNotBlank()) Info(stringResource(R.string.notes), p.notes)
        }
        v?.let { car -> country?.let { k -> CountryRules.ruleFor(k, p.templateId.orEmpty(), car.facts())?.let { RuleNote(k, it, say) } } }
        Flow2 {
            if (p.expiry != null && !p.finished) SoftButton(stringResource(R.string.add_calendar), icon = R.drawable.ic_calendar) {
                // Neutral words, because calendars are often copied to a cloud account.
                val at = p.expiry.toEpochDay() * 86_400_000L
                if (!c.tryStart(Intent(Intent.ACTION_INSERT, CalendarContract.Events.CONTENT_URI).putExtra(CalendarContract.Events.TITLE, calendarTitle)
                        .putExtra(CalendarContract.EXTRA_EVENT_ALL_DAY, true).putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, at).putExtra(CalendarContract.EXTRA_EVENT_END_TIME, at + 86_400_000L))) vm.message = R.string.error_no_app
            }
            SoftButton(stringResource(R.string.edit), icon = R.drawable.ic_edit) { vm.open(Go.editPaper(id)) }
            SoftButton(stringResource(R.string.delete), icon = R.drawable.ic_trash, colour = Ink.red) { remove = true }
        }
        val history = data.history.filter { it.paperId == id }
        if (history.isNotEmpty()) {
            Head(stringResource(R.string.history))
            history.forEach { h -> Panel { h.expiry?.let { Info(stringResource(R.string.was_valid_until), say.date(it)) }; Info(stringResource(R.string.renewed_on), say.date(h.renewedOn)); h.cost?.let { Info(stringResource(R.string.cost), say.money(it, prefs.currency)) } } }
        }
    }
}

@Composable fun Gone(vm: AppViewModel) { LaunchedEffect(Unit) { vm.back() } }
@Composable fun Info(k: String, v: String) = Column(Modifier.fillMaxWidth().padding(vertical = 5.dp).semantics(mergeDescendants = true) { }) { Quiet(k); Text(v, style = MaterialTheme.typography.bodyLarge) }
@OptIn(ExperimentalLayoutApi::class)
@Composable fun Flow2(content: @Composable FlowRowScope.() -> Unit) = FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp), content = content)

/** Where a suggested date comes from, and how sure we are. */
@Composable
fun RuleNote(k: Country, r: Rule, say: Say) {
    val c = LocalContext.current
    val note = r.note[say.lang] ?: r.note["en"]
    if (note == null && r.source == null) return
    Panel(colour = Ink.blueSoft) {
        Text(stringResource(R.string.about_rule), style = MaterialTheme.typography.titleMedium)
        if (note != null) Text(note, style = MaterialTheme.typography.bodyMedium)
        Quiet(stringResource(if (r.firstMonths == null && r.later.isEmpty()) R.string.rule_no_date else if (k.status == "ready" && r.grade == "A" && (r.gradeLater ?: "A") == "A") R.string.rule_official else R.string.rule_secondary) + " " + stringResource(R.string.rule_checked, say.date(k.checked)))
        if (r.source != null) TextButton({ c.tryStart(Intent(Intent.ACTION_VIEW, Uri.parse(r.source))) }, contentPadding = PaddingValues(0.dp)) { Text(stringResource(R.string.see_source)) }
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
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), Arrangement.spacedBy(10.dp)) {
        files.forEachIndexed { i, f ->
            val label = stringResource(if (f.mime == "application/pdf") R.string.open_pdf else R.string.open_photo, i + 1)
            Column { Box(Modifier.size(112.dp).clip(RoundedCornerShape(20.dp)).background(Ink.soft).clickable(onClickLabel = label) { vm.open(Go.photo(f.id)) }.semantics { contentDescription = label }, Alignment.Center) {
                if (f.mime == "application/pdf") Text("PDF", style = MaterialTheme.typography.titleLarge) else Photo(vm, f.id, 400, Modifier.fillMaxSize(), ContentScale.Crop)
            }
            // After a renewal the old photo stays, so the date tells them apart.
            Quiet(stringResource(R.string.photo_added, say.date(java.time.Instant.ofEpochMilli(f.updatedAt).atZone(java.time.ZoneId.systemDefault()).toLocalDate())), Modifier.widthIn(max = 112.dp).padding(top = 4.dp)) }
        }
    }
    Flow2 {
        SoftButton(stringResource(R.string.take_photo), icon = R.drawable.ic_camera) {
            val f = File(File(c.cacheDir, "shared").apply { mkdirs() }, "photo-" + newId() + ".jpg")
            val u = FileProvider.getUriForFile(c, c.packageName + ".files", f); shot = f.path
            try { camera.launch(u) } catch (e: ActivityNotFoundException) { vm.message = R.string.error_no_app }
        }
        SoftButton(stringResource(R.string.choose_photo), icon = R.drawable.ic_photo) { try { photo.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) } catch (e: ActivityNotFoundException) { vm.message = R.string.error_no_app } }
        SoftButton(stringResource(R.string.choose_pdf), icon = R.drawable.ic_wallet) { try { pdf.launch(arrayOf("application/pdf", "image/*")) } catch (e: ActivityNotFoundException) { vm.message = R.string.error_no_app } }
    }
}

@Composable
private fun Photo(vm: AppViewModel, id: String, side: Int, modifier: Modifier, scale: ContentScale) {
    val b by produceState<ImageBitmap?>(null, id) { value = withContext(Dispatchers.IO) { vm.app.vault.get(id)?.let { Vault.decode(it, side) }?.asImageBitmap() } }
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
        out.writeBytes(bytes); val u = FileProvider.getUriForFile(c, c.packageName + ".files", out)
        val i = if (f.mime == "application/pdf") Intent(Intent.ACTION_VIEW).setDataAndType(u, f.mime) else Intent(Intent.ACTION_SEND).setType(f.mime).putExtra(Intent.EXTRA_STREAM, u).apply { clipData = android.content.ClipData.newRawUri(null, u) }
        if (!c.tryStart(Intent.createChooser(i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), null))) vm.message = R.string.error_no_app
    }
    DarkBars(true)
    Column(Modifier.fillMaxSize().background(Color(0xFF15130F)).systemBarsPadding()) {
        Box(Modifier.weight(1f).fillMaxWidth().clipToBounds().transformable(state), Alignment.Center) {
            if (f.mime == "application/pdf") Text("PDF", color = Color.White, style = MaterialTheme.typography.displayLarge)
            else Photo(vm, id, 2200, Modifier.fillMaxSize().graphicsLayer { scaleX = zoom; scaleY = zoom; translationX = move.x; translationY = move.y }, ContentScale.Fit)
        }
        Row(Modifier.fillMaxWidth().padding(16.dp), Arrangement.spacedBy(8.dp)) {
            SoftButton(stringResource(R.string.back), icon = R.drawable.ic_back, onClick = vm::back)
            SoftButton(stringResource(if (f.mime == "application/pdf") R.string.open else R.string.share), icon = R.drawable.ic_share) { share() }
            SoftButton(stringResource(R.string.delete), icon = R.drawable.ic_trash, colour = Ink.red) { remove = true }
        }
    }
}

/** Splits a translated sentence at %1$s and so on, so each language can keep its own word order. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Sentence(text: String, slots: List<@Composable () -> Unit>) = FlowRow(horizontalArrangement = Arrangement.spacedBy(9.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
    val parts = Regex("%(\\d)\\\$s").findAll(text); var at = 0
    @Composable fun words(s: String) = s.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }.forEach { Text(it, Modifier.align(Alignment.CenterVertically).clearAndSetSemantics { }, Ink.quiet, style = MaterialTheme.typography.headlineLarge) }
    parts.forEach { m ->
        words(text.substring(at, m.range.first)); at = m.range.last + 1
        val mark = text.substring(at).takeWhile { it in ".,।؟?:" }; at += mark.length
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f, false)) { slots[m.groupValues[1].toInt() - 1]() }
            if (mark.isNotEmpty()) Text(mark, Modifier.padding(start = 3.dp).clearAndSetSemantics { }, Ink.quiet, style = MaterialTheme.typography.headlineLarge)
        }
    }
    words(text.substring(at))
}

@Composable
fun Slot(text: String, filled: Boolean, label: String, onClick: () -> Unit) =
    Surface(onClick, Modifier.heightIn(min = 48.dp).semantics { contentDescription = "$label: $text" }, shape = RoundedCornerShape(16.dp), color = if (filled) Ink.orangeSoft else Ink.card, border = BorderStroke(2.dp, Ink.orange)) {
        Text(text, Modifier.padding(12.dp, 5.dp), if (filled) Ink.text else Ink.orange, style = MaterialTheme.typography.headlineLarge)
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
    var expiry by rememberSaveable { mutableStateOf(old?.expiry?.toEpochDay()) }
    var start by rememberSaveable { mutableStateOf(old?.start?.toEpochDay()) }
    var cost by rememberSaveable { mutableStateOf(old?.cost?.let { say.plain(it / 100.0) }.orEmpty()) }
    var notes by rememberSaveable { mutableStateOf(old?.notes.orEmpty()) }
    val rule = if (v != null && country != null && tid != null) CountryRules.ruleFor(country, tid!!, v.facts()) else null
    var optional by rememberSaveable { mutableStateOf(old?.optional ?: (rule?.optional == true)) }
    var remind by rememberSaveable { mutableStateOf(old?.remind ?: true) }
    var pick by rememberSaveable { mutableStateOf(if (old == null && template == null) "paper" else "") }
    var custom by rememberSaveable { mutableStateOf(false) }
    var finished by rememberSaveable { mutableStateOf(old?.finished ?: false) }
    val ask = rememberNotifyAsk()
    val templates = if (v != null && country != null) CountryRules.suggestions(country, v.facts()).map { it.template } else country?.papers.orEmpty().filter { it.owner == kind }

    // Kept by drivers in many countries. We have no rules for these, so only the name is filled in.
    val extra = if (kind == "driver") listOf(R.string.driver_medical, R.string.driver_permit).map { stringResource(it) } else emptyList()
    when (pick) {
        "paper" -> PickDialog(stringResource(R.string.which_paper), templates.map { it.id to it.names.inLanguage(say.lang) } + extra.map { "=$it" to it } + ("" to stringResource(R.string.other_paper)), false, { pick = "" }) { t ->
            if (t.startsWith("=")) { custom = false; tid = null; name = t.drop(1) } else if (t.isEmpty()) { custom = true; tid = null; name = "" } else { custom = false; tid = t; name = nameOf(t).orEmpty(); if (v != null) optional = CountryRules.ruleFor(country!!, t, v.facts())?.optional == true }
        }
        "owner" -> PickDialog(stringResource(R.string.whose_paper), data.vehicles.map { it.id to it.nickname } + data.drivers.map { it.id to it.name }, false, { pick = "" }) { if (it != owner) { owner = it; val n = data.vehicles.any { x -> x.id == it }; if ((v != null) != n) { tid = null; custom = true } } }
        "date" -> DateDialog(expiry?.let(LocalDate::ofEpochDay), { pick = "" }) { expiry = it.toEpochDay() }
        "days" -> OffsetsDialog(vm, prefs, say) { pick = "" }
    }
    val money = if (cost.isBlank()) null else Units.parse(cost)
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
            { Slot(offsetsText(prefs.offsets, say), true, stringResource(R.string.reminder_days)) { pick = "days" } },
        ))
        if (custom || (tid == null && name.isNotBlank())) Field(name, { name = it; tid = null }, stringResource(R.string.paper_name))
        if (old == null && expiry == null && rule != null && v != null) CountryRules.firstDue(rule, v.facts(), vm.today)?.let { Suggest(it, say) { expiry = it.toEpochDay() } }
        if (rule != null && country != null) RuleNote(country, rule, say)
        if (expiry == null) Toggle(stringResource(R.string.no_more), finished, stringResource(R.string.no_more_detail)) { finished = it }
        Head(stringResource(R.string.more_details))
        DateRow(stringResource(R.string.start_date_optional), start?.let(LocalDate::ofEpochDay), say, { start = null }) { start = it.toEpochDay() }
        Field(cost, { cost = it }, stringResource(R.string.cost_optional), number = true, suffix = prefs.currency, errorText = if (costBad) stringResource(R.string.err_number) else null)
        Field(notes, { notes = it }, stringResource(R.string.notes_optional), lines = 2)
        Toggle(stringResource(R.string.remind_me), remind) { remind = it }
        Toggle(stringResource(R.string.is_optional), optional, stringResource(R.string.is_optional_detail)) { optional = it }
        if (old == null) Quiet(stringResource(R.string.photos_after_save))
    }
}

@Composable
fun Suggest(date: LocalDate, say: Say, onUse: () -> Unit) = Panel(colour = Ink.yellowSoft) {
    Text(stringResource(R.string.suggested_date, say.date(date)), style = MaterialTheme.typography.titleMedium)
    Text(stringResource(R.string.please_confirm), style = MaterialTheme.typography.bodyMedium)
    Spacer(Modifier.height(8.dp)); SoftButton(stringResource(R.string.use_date), onClick = onUse)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OffsetsDialog(vm: AppViewModel, prefs: Prefs, say: Say, onClose: () -> Unit) {
    var set by remember { mutableStateOf(prefs.offsets.toSet()) }
    AlertDialog(onClose, confirmButton = { TextButton({ vm.settings { it.copy(offsets = set.sortedDescending()) }; onClose() }) { Text(stringResource(R.string.save)) } }, dismissButton = { TextButton(onClose) { Text(stringResource(R.string.cancel)) } },
        title = { Text(stringResource(R.string.reminder_days), style = MaterialTheme.typography.titleLarge) }, text = {
            Column(Modifier.verticalScroll(rememberScrollState()), Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.reminder_days_detail))
                Flow2 { (listOf(90, 60, 30, 14, 7, 3, 1, 0) + prefs.offsets).distinct().sortedDescending().forEach { n -> Choice(if (n == 0) stringResource(R.string.same_day) else pluralStringResource(R.plurals.days, n, n), n in set) { set = if (n in set) set - n else set + n } } }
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
    if (done) return Renewed(title, p, v, prefs, say, p.finished || (p.expiry != null && p.expiry >= vm.today), data.papersOf(p.ownerId).size) { vm.back() }
    val from = remember { p.expiry ?: vm.today }; 
    val rule = if (v != null && country != null && p.templateId != null) CountryRules.ruleFor(country, p.templateId, v.facts()) else null
    val next = if (rule != null && v != null) CountryRules.nextDue(rule, v.facts(), from)?.takeIf { it >= vm.today } else null
    val last = rule != null && v != null && CountryRules.isLastPayment(rule, v.facts(), from)
    var expiry by rememberSaveable { mutableStateOf<Long?>(null) }
    var start by rememberSaveable { mutableStateOf<Long?>(null) }
    var cost by rememberSaveable { mutableStateOf("") }
    var finish by rememberSaveable { mutableStateOf(last) }
    val money = if (cost.isBlank()) null else Units.parse(cost); val bad = cost.isNotBlank() && money == null
    val date = expiry?.let(LocalDate::ofEpochDay)
    Page(stringResource(R.string.renew_title, title), vm::back, bottom = {
        MainButton(stringResource(R.string.mark_renewed), enabled = (finish || date != null) && !bad, icon = R.drawable.ic_check) {
            vm.renew(p, start?.let(LocalDate::ofEpochDay), if (finish) null else date, money?.let { Math.round(it * 100) }) { done = true }
        }
    }, form = listOf(expiry, start, cost, finish)) {
        if (last) Panel(colour = Ink.greenSoft) { Text(stringResource(R.string.last_payment), style = MaterialTheme.typography.titleMedium); Text(stringResource(R.string.please_confirm)) }
        if (!finish) {
            if (next != null && date == null) Suggest(next, say) { expiry = next.toEpochDay() }
            Head(stringResource(R.string.new_expiry))
            DateRow(stringResource(R.string.date_on_new_paper), date, say) { expiry = it.toEpochDay() }
            Quiet(stringResource(R.string.quick_from, say.date(from)))
            Flow2 { listOf(6 to R.string.plus_6m, 12 to R.string.plus_1y, 24 to R.string.plus_2y, 60 to R.string.plus_5y).forEach { (m, t) -> val x = from.plusMonths(m.toLong()); Choice(stringResource(t), date == x) { expiry = x.toEpochDay() } } }
            if (date != null && date < vm.today) Text(stringResource(R.string.date_past), color = Ink.red)
            else if (date != null && date <= from) Text(stringResource(R.string.date_not_later), color = Ink.red)
        }
        Toggle(stringResource(R.string.no_more), finish, stringResource(R.string.no_more_detail)) { finish = it }
        DateRow(stringResource(R.string.start_date_optional), start?.let(LocalDate::ofEpochDay), say, { start = null }) { start = it.toEpochDay() }
        Field(cost, { cost = it }, stringResource(R.string.cost_optional), number = true, suffix = prefs.currency, errorText = if (bad) stringResource(R.string.err_number) else null)
        if (rule != null && country != null) RuleNote(country, rule, say)
    }
}

/** The stamp lands, then the card slides into the wallet under a bright sky. */
@Composable
private fun Renewed(title: String, p: Paper, v: Vehicle?, prefs: Prefs, say: Say, good: Boolean, count: Int, onDone: () -> Unit) {
    val moving = rememberMoving(prefs.simpleScene); val touch = LocalHapticFeedback.current
    val stamp = remember { Animatable(if (moving) 0f else 1f) }; val away = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        if (moving) { delay(250); stamp.animateTo(1f, tween(260, easing = FastOutLinearInEasing)) }
        touch.performHapticFeedback(HapticFeedbackType.LongPress)
        if (moving) { delay(900); away.animateTo(1f, tween(650, easing = FastOutSlowInEasing)) }
    }
    Box(Modifier.fillMaxSize()) {
        LittleWorld(if (good) PaperStatus.VALID else PaperStatus.EXPIRED, VehicleType.of(v?.type ?: "car").art, BodyColours[(v?.colour ?: 0).mod(BodyColours.size)], moving, Modifier.fillMaxSize())
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).safeDrawingPadding().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.padding(top = 20.dp).graphicsLayer { translationY = away.value * 46.dp.toPx(); val k = 1f - away.value * 0.08f; scaleX = k; scaleY = k }) {
                Column(Modifier.fillMaxWidth().shadow(12.dp, RoundedCornerShape(24.dp)).clip(RoundedCornerShape(24.dp)).background(Color.White).padding(24.dp).heightIn(min = 150.dp)) {
                    Text(title, style = MaterialTheme.typography.headlineMedium); v?.let { Text(it.nickname, style = MaterialTheme.typography.bodyLarge) }
                    Text(p.expiry?.let { stringResource(R.string.valid_until, say.date(it)) } ?: stringResource(R.string.finished), style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(116.dp))
                }
                if (good) Box(Modifier.align(Alignment.BottomEnd).padding(end = 18.dp, bottom = 62.dp).graphicsLayer { val k = 2.4f - 1.4f * stamp.value; scaleX = k; scaleY = k; alpha = stamp.value; rotationZ = -11f }
                    .border(4.dp, Ink.green, RoundedCornerShape(12.dp)).padding(5.dp).border(1.5.dp, Ink.green, RoundedCornerShape(8.dp)).padding(14.dp, 3.dp)) {
                    Text(stringResource(R.string.stamp_valid), color = Ink.green, style = MaterialTheme.typography.headlineLarge)
                }
            }
            Box(Modifier.fillMaxWidth().graphicsLayer { alpha = away.value; translationY = (1f - away.value) * 160f - 26.dp.toPx() }) { WalletFront(count, Modifier) }
            Spacer(Modifier.height(18.dp)); MainButton(stringResource(R.string.done), onClick = onDone)
            // The paper page has the photo buttons.
            SoftButton(stringResource(R.string.add_new_photo), Modifier.fillMaxWidth().padding(top = 10.dp), R.drawable.ic_camera, onClick = onDone)
        }
    }
}
