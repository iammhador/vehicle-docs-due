package io.github.iammhador.vehicledocsdue.ui

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.res.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.*
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import io.github.iammhador.vehicledocsdue.R
import io.github.iammhador.vehicledocsdue.domain.*
import java.time.*

@Composable fun Ic(id: Int, tint: Color = LocalContentColor.current, size: Dp = 24.dp, label: String? = null) =
    Icon(painterResource(id), label, Modifier.size(size), tint)

@Composable
fun MainButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, icon: Int? = null, onClick: () -> Unit) =
    Button(onClick, modifier.fillMaxWidth().heightIn(min = 52.dp), enabled, shape = R12, contentPadding = PaddingValues(16.dp, 10.dp),
        elevation = null, colors = ButtonDefaults.buttonColors(disabledContainerColor = Ink.soft, disabledContentColor = Ink.quiet)) {
        if (icon != null) { Ic(icon, size = 20.dp); Spacer(Modifier.width(8.dp)) }
        Text(text, style = MaterialTheme.typography.titleMedium, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
    }

@Composable
fun SoftButton(text: String, modifier: Modifier = Modifier, icon: Int? = null, colour: Color = Ink.text, onClick: () -> Unit) =
    Surface(onClick, modifier.heightIn(min = 48.dp), shape = R12, color = Ink.soft, contentColor = colour) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 10.dp), Arrangement.Center, Alignment.CenterVertically) {
            if (icon != null) { Ic(icon, size = 20.dp); Spacer(Modifier.width(8.dp)) }
            Text(text, style = MaterialTheme.typography.titleSmall)
        }
    }

/** A word that can be pressed: links, "Add", "Edit". */
@Composable
fun WordButton(text: String, modifier: Modifier = Modifier, icon: Int? = null, colour: Color = Ink.orange, onClick: () -> Unit) =
    TextButton(onClick, modifier.heightIn(min = 48.dp), shape = R12, contentPadding = PaddingValues(horizontal = 8.dp), colors = ButtonDefaults.textButtonColors(contentColor = colour)) {
        if (icon != null) { Ic(icon, size = 20.dp); Spacer(Modifier.width(6.dp)) }
        Text(text, style = MaterialTheme.typography.labelLarge)
    }

/** Always the last thing on a page, and never a filled button. */
@Composable
fun DeleteButton(text: String, onClick: () -> Unit) = WordButton(text, Modifier.padding(top = 16.dp), R.drawable.ic_trash, Ink.alarm, onClick)

/** A coloured note. With the card colour it is a plain bordered box. */
@Composable
fun Panel(modifier: Modifier = Modifier, colour: Color = Ink.card, onClick: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    val m = modifier.fillMaxWidth().clip(R16).background(colour).then(if (colour == Ink.card) Modifier.border(1.dp, Ink.line, R16) else Modifier)
        .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).padding(16.dp)
    Column(m, content = content)
}

/** One white box with rows and thin lines between them. Rows that are null are left out. */
@Composable
fun Group(vararg rows: (@Composable () -> Unit)?, modifier: Modifier = Modifier, inset: Dp = 16.dp) =
    Column(modifier.fillMaxWidth().clip(R16).background(Ink.card).border(1.dp, Ink.line, R16)) {
        rows.filterNotNull().forEachIndexed { i, row -> if (i > 0) HorizontalDivider(Modifier.padding(start = inset), 1.dp, Ink.line); row() }
    }

@Composable
fun Tile(icon: Int, back: Color = Ink.soft, tint: Color = Ink.text) = Box(Modifier.size(40.dp).clip(R12).background(back), Alignment.Center) { Ic(icon, tint, 20.dp) }

/** A row inside a [Group]. With large text, [end] goes under the words. */
@Composable
fun GroupRow(title: String, detail: String? = null, icon: (@Composable () -> Unit)? = null, onClick: (() -> Unit)? = null, detailColour: Color = Ink.quiet, minHeight: Dp = 72.dp, endUnder: Boolean = false, small: Boolean = false, titleLines: Int = Int.MAX_VALUE,
             more: (@Composable ColumnScope.() -> Unit)? = null, end: (@Composable () -> Unit)? = null) {
    val side = (roomy() || small) && !endUnder // small: an arrow or a mark, there is always room for it
    Row(Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier.semantics(mergeDescendants = true) { }).heightIn(min = minHeight).padding(16.dp, 12.dp), verticalAlignment = Alignment.CenterVertically) {
        if (icon != null) { icon(); Spacer(Modifier.width(12.dp)) }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, maxLines = titleLines, overflow = TextOverflow.Ellipsis)
            if (detail != null) Text(detail, color = detailColour, style = MaterialTheme.typography.bodyMedium)
            more?.invoke(this)
            if (!side && end != null) Box(Modifier.padding(top = 6.dp)) { end() }
        }
        if (side && end != null) { Spacer(Modifier.width(12.dp)); end() }
    }
}

/** A setting: name, present value, and an arrow. */
@Composable
fun SettingRow(title: String, value: String?, icon: Int? = null, onClick: () -> Unit) =
    GroupRow(title, value, icon?.let { { Ic(it, Ink.quiet) } }, onClick, minHeight = 60.dp, small = true) { Ic(R.drawable.ic_next, Ink.quiet, 20.dp) }

/** Name at the start, value at the end; under each other when there is little room. */
@Composable
fun ValueRow(k: String, v: String) {
    val side = roomy() && v.length < 24
    if (side) Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(16.dp, 10.dp).semantics(mergeDescendants = true) { }, Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
        Text(k, Modifier.weight(1f), Ink.quiet, style = MaterialTheme.typography.bodyMedium); Text(v, style = MaterialTheme.typography.bodyLarge.tabular())
    } else Column(Modifier.fillMaxWidth().padding(16.dp, 10.dp).semantics(mergeDescendants = true) { }) { Quiet(k); Text(v, style = MaterialTheme.typography.bodyLarge) }
}

/** Switches a view or a unit. Chips choose a thing. */
@Composable
fun <T> Segments(items: List<T>, chosen: T, label: @Composable (T) -> String, modifier: Modifier = Modifier, onPick: (T) -> Unit) =
    Row(modifier.fillMaxWidth().clip(R12).background(Ink.soft).padding(4.dp)) {
        items.forEach { x -> val on = x == chosen
            Box(Modifier.weight(1f).clip(R8).background(if (on) Ink.card else Color.Transparent).clickable(role = Role.Tab) { onPick(x) }.semantics { selected = on }.heightIn(min = 44.dp).padding(8.dp, 6.dp), Alignment.Center) {
                Text(label(x), color = if (on) Ink.text else Ink.quiet, style = MaterialTheme.typography.titleSmall, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            } }
    }

/** The title of a tab, with one optional action. */
@Composable
fun TabTitle(text: String, action: String? = null, modifier: Modifier = Modifier, onAction: () -> Unit = {}) =
    Row(modifier.fillMaxWidth().heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.headlineLarge)
        if (action != null) WordButton(action, icon = R.drawable.ic_plus, onClick = onAction)
    }

/** A section title with one optional action. */
@Composable
fun HeadAdd(text: String, action: String, spoken: String = action, onAction: () -> Unit) = Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
    Text(text, Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.titleLarge); WordButton(action, Modifier.semantics { contentDescription = spoken }, R.drawable.ic_plus, onClick = onAction)
}

/** Closed until asked for. */
@Composable
fun MoreDetails(startOpen: Boolean, mistake: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    var wanted by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(startOpen) }
    val open = wanted || mistake // a mistake inside must not be hidden, because it blocks the Save button
    LaunchedEffect(mistake) { if (mistake) wanted = true } // and it stays open once it is corrected
    Column {
        Row(Modifier.fillMaxWidth().clip(R12).clickable { wanted = !open }.then(if (open) Modifier.semantics { collapse { wanted = false; true } } else Modifier.semantics { expand { wanted = true; true } }).heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.more_details), Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.titleLarge)
            val rtl = androidx.compose.ui.platform.LocalLayoutDirection.current == LayoutDirection.Rtl // the arrow itself is mirrored there
            Box(Modifier.graphicsLayer { rotationZ = if (open != rtl) -90f else 90f }) { Ic(R.drawable.ic_next, Ink.quiet, 20.dp) }
        }
        AnimatedVisibility(open, enter = expandVertically(tween(200)) + fadeIn(tween(200)), exit = shrinkVertically(tween(200)) + fadeOut(tween(120))) { Column(Modifier.padding(top = 8.dp), Arrangement.spacedBy(12.dp), content = content) }
    }
}

@Composable
fun EmptyState(icon: Int, title: String, text: String?, button: (@Composable () -> Unit)? = null) = Column(Modifier.fillMaxWidth().padding(vertical = 16.dp)) {
    Ic(icon, Ink.quiet, 32.dp); Spacer(Modifier.height(12.dp)); Text(title, style = MaterialTheme.typography.titleLarge)
    if (text != null) { Spacer(Modifier.height(4.dp)); Text(text, color = Ink.quiet, style = MaterialTheme.typography.bodyLarge) }
    if (button != null) { Spacer(Modifier.height(16.dp)); button() }
}

/** A screen with a title and a back button. */
@Composable
fun Page(title: String, onBack: () -> Unit, bottom: (@Composable ColumnScope.() -> Unit)? = null, form: Any? = null, step: Int = 0, about: String? = null, content: @Composable ColumnScope.() -> Unit) {
    // [form] is what the person has filled in. If it differs from the start, going back asks first.
    val first = androidx.compose.runtime.saveable.rememberSaveable { form.toString() }
    var leaving by remember { mutableStateOf(false) }
    val goBack = { if (form.toString() != first) leaving = true else onBack() }
    androidx.activity.compose.BackHandler(form.toString() != first) { leaving = true }
    if (leaving) Confirm(stringResource(R.string.leave_title), stringResource(R.string.leave_detail), stringResource(R.string.leave_yes), { leaving = false }, onYes = onBack)
    // On a low screen (a phone on its side) the buttons scroll with the page, so the keyboard leaves room to type.
    val low = androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp < 480
    val scroll = rememberScrollState()
    Column(Modifier.fillMaxSize().background(Ink.paper).windowInsetsPadding(WindowInsets.safeDrawing), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.widthIn(max = 640.dp).fillMaxWidth().heightIn(min = 56.dp).padding(4.dp, 4.dp, 16.dp, 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(goBack, Modifier.size(48.dp)) { Ic(R.drawable.ic_back, label = stringResource(R.string.back)) }
            Spacer(Modifier.width(4.dp))
            Column(Modifier.weight(1f)) {
                Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineMedium, maxLines = 3, overflow = TextOverflow.Ellipsis)
                // Which vehicle or driver a form is for. It stays in view while the page scrolls.
                if (!about.isNullOrBlank()) Text(about, color = Ink.quiet, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
        if (step > 0) Row(Modifier.widthIn(max = 640.dp).fillMaxWidth().padding(16.dp, 0.dp, 16.dp, 8.dp), Arrangement.spacedBy(4.dp)) { for (i in 1..3) Box(Modifier.weight(1f).height(4.dp).clip(CircleShape).background(if (i <= step) Ink.orange else Ink.line)) }
        HorizontalDivider(Modifier.graphicsLayer { alpha = if (scroll.value > 0) 1f else 0f }, 1.dp, Ink.line)
        Column(Modifier.weight(1f).verticalScroll(scroll).widthIn(max = 640.dp).fillMaxWidth().padding(16.dp, 8.dp, 16.dp, 24.dp), Arrangement.spacedBy(12.dp)) { content(); if (low && bottom != null) bottom() }
        if (bottom != null && !low) { HorizontalDivider(thickness = 1.dp, color = Ink.line); Column(Modifier.widthIn(max = 640.dp).fillMaxWidth().padding(16.dp, 12.dp), Arrangement.spacedBy(8.dp), content = bottom) }
    }
}

/** A phone on its side: low, but wide enough for two halves. A very small phone, or half a split screen, is only low. */
@Composable fun onItsSide() = androidx.compose.ui.platform.LocalConfiguration.current.let { it.screenHeightDp < 480 && it.screenWidthDp >= 520 }

/** A warning about what was just filled in. A screen reader says it when it appears. */
@Composable fun Warn(text: String) = Text(text, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, Ink.alarm)
@Composable fun Head(text: String, modifier: Modifier = Modifier) =
    Text(text, modifier.padding(top = 12.dp).semantics { heading() }, style = MaterialTheme.typography.titleLarge)
@Composable fun Quiet(text: String, modifier: Modifier = Modifier) = Text(text, modifier, Ink.quiet, style = MaterialTheme.typography.bodyMedium)

@Composable
fun Choice(text: String, chosen: Boolean, modifier: Modifier = Modifier, icon: (@Composable () -> Unit)? = null, many: Boolean = false, onClick: () -> Unit) =
    Surface(onClick, modifier.semantics { if (many) { role = Role.Checkbox; toggleableState = androidx.compose.ui.state.ToggleableState(chosen) } else { selected = chosen; role = Role.RadioButton } }, shape = R12, border = if (chosen) null else BorderStroke(1.dp, Ink.line),
        color = if (chosen) Ink.text else Ink.card, contentColor = if (chosen) Ink.onText else Ink.text) {
        Row(Modifier.heightIn(min = 40.dp).padding(12.dp, 6.dp), Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) { icon?.invoke(); Text(text, style = MaterialTheme.typography.titleSmall) }
    }

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun <T> Choices(items: List<T>, chosen: T?, label: @Composable (T) -> String, onPick: (T) -> Unit) =
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items.forEach { Choice(label(it), it == chosen) { onPick(it) } }
    }

@Composable
fun Toggle(text: String, on: Boolean, detail: String? = null, onChange: (Boolean) -> Unit) =
    Row(Modifier.fillMaxWidth().clip(R12).selectableToggle(on, onChange).heightIn(min = 56.dp).padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) { Text(text, style = MaterialTheme.typography.bodyLarge); if (detail != null) Quiet(detail) }
        Spacer(Modifier.width(12.dp)); Switch(on, null)
    }
private fun Modifier.selectableToggle(on: Boolean, change: (Boolean) -> Unit) =
    this.then(Modifier.clickable(role = Role.Switch) { change(!on) }.semantics { toggleableState = androidx.compose.ui.state.ToggleableState(on) })

@Composable
fun Field(value: String, onChange: (String) -> Unit, label: String, modifier: Modifier = Modifier, number: Boolean = false, suffix: String? = null,
          error: Boolean = false, lines: Int = 1, password: Boolean = false, errorText: String? = null) =
    // With large text the label takes two lines and rises above the box.
    OutlinedTextField(value, onChange, modifier.fillMaxWidth().padding(top = if (roomy()) 0.dp else 12.dp), label = { Text(label) }, isError = error || errorText != null, supportingText = errorText?.let { { Row(verticalAlignment = Alignment.CenterVertically) { Ic(R.drawable.ic_warning, Ink.alarm, 16.dp); Spacer(Modifier.width(4.dp)); Text(it, style = MaterialTheme.typography.bodySmall) } } }, singleLine = lines == 1, minLines = lines,
        suffix = suffix?.let { { Text(it) } }, shape = R12, textStyle = MaterialTheme.typography.bodyLarge,
        visualTransformation = if (password) PasswordVisualTransformation() else VisualTransformation.None,
        keyboardOptions = KeyboardOptions(capitalization = if (password) KeyboardCapitalization.None else KeyboardCapitalization.Sentences,
            keyboardType = if (password) KeyboardType.Password else if (number) KeyboardType.Decimal else KeyboardType.Text),
        colors = OutlinedTextFieldDefaults.colors(focusedContainerColor = Ink.card, unfocusedContainerColor = Ink.card))

@Composable
fun StatusPill(s: PaperStatus, text: String, modifier: Modifier = Modifier, icon: Boolean = true) =
    Row(modifier.clip(R8).background(s.soft()).heightIn(min = 28.dp).padding(8.dp, 4.dp), Arrangement.spacedBy(4.dp), Alignment.CenterVertically) {
        if (icon) Ic(s.icon(), s.softText(), 16.dp); Text(text, color = s.softText(), style = MaterialTheme.typography.labelMedium.tabular())
    }

/** The small round mark on vehicle chips and the wallet. */
@Composable
fun StatusMark(s: PaperStatus) = Box(Modifier.size(20.dp).clip(CircleShape).background(s.colour()), Alignment.Center) { Ic(s.icon(), s.on(), 12.dp, statusWord(s)) }

@Composable
fun Plate(text: String, modifier: Modifier = Modifier) =
    Box(modifier.clip(R8).background(Color.White).padding(2.dp).border(1.5.dp, Ink.plate, androidx.compose.foundation.shape.RoundedCornerShape(6.dp)).padding(9.dp, 2.5.dp)) {
        Text(text, color = Ink.plate, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }

@Composable
fun daysText(d: Int): String = when {
    d == 0 -> stringResource(R.string.due_today)
    d > 0 -> pluralStringResource(R.plurals.due_in_days, d, d)
    else -> pluralStringResource(R.plurals.expired_days_ago, -d, -d)
}

/** Digits roll to their new value. Screen readers get the plain text once. */
@Composable
fun Rolling(text: String, look: TextStyle, colour: Color = LocalContentColor.current, modifier: Modifier = Modifier) {
    val style = look.tabular()
    // Joined scripts and currency words must not be cut into single letters.
    if (text.any { Character.UnicodeBlock.of(it) == Character.UnicodeBlock.ARABIC && !it.isDigit() || it in '\u0980'..'\u09E5' || it in '\u0900'..'\u0965' }) {
        Text(text, modifier, colour, style = style); return
    }
    val measure = androidx.compose.ui.text.rememberTextMeasurer()
    BoxWithConstraints(modifier.clearAndSetSemantics { contentDescription = text }) {
      // Large text settings: the whole number gets smaller, so no digit is ever cut off.
      val wide = text.sumOf { measure.measure(it.toString(), style).size.width }
      val fit = if (wide > constraints.maxWidth) style.copy(fontSize = style.fontSize * (constraints.maxWidth.toFloat() / wide * 0.98f)) else style
      // One letter per box: in a right-to-left page the boxes would swap and 3,549 would read 945,3.
      androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalLayoutDirection provides LayoutDirection.Ltr) { Row {
        text.forEachIndexed { i, c ->
            key(text.length - i) {
                AnimatedContent(c, transitionSpec = {
                    (slideInVertically(tween(300)) { it } + fadeIn()) togetherWith (slideOutVertically(tween(300)) { -it } + fadeOut()) using SizeTransform(false)
                }, label = "digit") { Text(it.toString(), color = colour, style = fit, softWrap = false) }
            }
        }
      } }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DateDialog(start: LocalDate?, onClose: () -> Unit, onPick: (LocalDate) -> Unit) {
    // Nothing is chosen in advance, so today is never saved by accident.
    val s = rememberDatePickerState(initialSelectedDateMillis = start?.let { it.toEpochDay() * 86_400_000L }, initialDisplayedMonthMillis = (start ?: LocalDate.now()).toEpochDay() * 86_400_000L, yearRange = 1950..2100)
    DatePickerDialog(onClose, confirmButton = {
        TextButton({ s.selectedDateMillis?.let { onPick(LocalDate.ofEpochDay(Math.floorDiv(it, 86_400_000L))) }; onClose() }, enabled = s.selectedDateMillis != null) { Text(stringResource(R.string.ok)) }
    }, dismissButton = { TextButton(onClose) { Text(stringResource(R.string.cancel)) } }) {
        Column(Modifier.verticalScroll(rememberScrollState())) { DatePicker(s) }
    }
}

@Composable
fun DateRow(label: String, date: LocalDate?, say: Say, onClear: (() -> Unit)? = null, onPick: (LocalDate) -> Unit) {
    var open by remember { mutableStateOf(false) }
    if (open) DateDialog(date, { open = false }, onPick)
    Surface({ open = true }, Modifier.fillMaxWidth().heightIn(min = 60.dp), shape = R12, color = Ink.card, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)) {
        Row(Modifier.padding(16.dp, 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) { Quiet(label); Text(date?.let(say::date) ?: stringResource(R.string.choose_date), style = MaterialTheme.typography.bodyLarge) }
            if (date != null && onClear != null) IconButton(onClear) { Ic(R.drawable.ic_close, label = stringResource(R.string.clear)) } else Ic(R.drawable.ic_calendar, Ink.quiet)
        }
    }
}

@Composable
fun Confirm(title: String, text: String, yes: String, onClose: () -> Unit, danger: Boolean = true, what: String? = null, onYes: () -> Unit) = AlertDialog(onClose,
    confirmButton = { TextButton({ onClose(); onYes() }) { Text(yes, color = if (danger) Ink.alarm else Ink.orange) } }, dismissButton = { TextButton(onClose) { Text(stringResource(R.string.cancel)) } },
    title = { Text(title, style = MaterialTheme.typography.headlineSmall) }, text = { Column(Modifier.verticalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) { if (what != null) Text(what, color = Ink.text, style = MaterialTheme.typography.titleMedium); Text(text) } })

/** A long list to pick from, with a search box. [chosen] gets a tick. */
@Composable
fun <T> PickDialog(title: String, items: List<Pair<T, String>>, search: Boolean, onClose: () -> Unit, chosen: T? = null, onPick: (T) -> Unit) {
    var q by remember { mutableStateOf("") }
    AlertDialog(onClose, confirmButton = {}, dismissButton = { TextButton(onClose) { Text(stringResource(R.string.cancel)) } },
        title = { Text(title, style = MaterialTheme.typography.headlineSmall) }, text = {
            Column {
                if (search) { Field(q, { q = it }, stringResource(R.string.search)); Spacer(Modifier.height(8.dp)) }
                Column(Modifier.weight(1f, false).verticalScroll(rememberScrollState())) {
                    items.filter { it.second.contains(q.trim(), true) }.forEach { (v, t) ->
                        val on = chosen != null && v == chosen
                        Row(Modifier.fillMaxWidth().clip(R12).background(if (on) Ink.orangeSoft else Color.Transparent).clickable { onClose(); onPick(v) }.semantics { if (chosen != null) selected = on }.heightIn(min = 48.dp).padding(8.dp, 13.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(t, Modifier.weight(1f), if (on) Ink.orangeText else Ink.text, style = MaterialTheme.typography.bodyLarge); if (on) Ic(R.drawable.ic_check, Ink.orangeText, 20.dp)
                        }
                    }
                }
            }
        })
}

@Composable
fun PickRow(label: String, value: String, onClick: () -> Unit) =
    Surface(onClick, Modifier.fillMaxWidth().heightIn(min = 60.dp), shape = R12, color = Ink.card, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)) {
        Row(Modifier.padding(16.dp, 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) { Quiet(label); Text(value, style = MaterialTheme.typography.bodyLarge) }; Ic(R.drawable.ic_next, Ink.quiet)
        }
    }

val typeNames = mapOf(
    VehicleType.MOTORCYCLE to R.string.type_motorcycle, VehicleType.SCOOTER to R.string.type_scooter, VehicleType.MOPED to R.string.type_moped,
    VehicleType.EBIKE to R.string.type_ebike, VehicleType.CNG to R.string.type_cng, VehicleType.AUTORICKSHAW to R.string.type_autorickshaw,
    VehicleType.ERICKSHAW to R.string.type_erickshaw, VehicleType.CARGO3W to R.string.type_cargo3w, VehicleType.CAR to R.string.type_car,
    VehicleType.SUV to R.string.type_suv, VehicleType.TAXI to R.string.type_taxi, VehicleType.MICROBUS to R.string.type_microbus,
    VehicleType.VAN to R.string.type_van, VehicleType.PICKUP to R.string.type_pickup, VehicleType.AMBULANCE to R.string.type_ambulance,
    VehicleType.BUS to R.string.type_bus, VehicleType.SCHOOLBUS to R.string.type_schoolbus, VehicleType.TRUCK to R.string.type_truck,
    VehicleType.TANKER to R.string.type_tanker, VehicleType.TRAILER to R.string.type_trailer, VehicleType.MOTORHOME to R.string.type_motorhome,
    VehicleType.TRACTOR to R.string.type_tractor, VehicleType.CONSTRUCTION to R.string.type_construction, VehicleType.OTHER to R.string.type_other,
)
val useNames = mapOf(VehicleUse.PRIVATE to R.string.use_private, VehicleUse.COMMERCIAL to R.string.use_commercial, VehicleUse.RENTAL to R.string.use_rental, VehicleUse.PUBLIC to R.string.use_public)
val fuelNames = mapOf(Fuel.PETROL to R.string.fuel_petrol, Fuel.DIESEL to R.string.fuel_diesel, Fuel.CNG to R.string.fuel_cng_long, Fuel.LPG to R.string.fuel_lpg_long, Fuel.ELECTRIC to R.string.fuel_electric, Fuel.HYBRID to R.string.fuel_hybrid)
val regionNames = mapOf("NSW" to "New South Wales", "GB" to "England, Scotland, Wales", "NI" to "Northern Ireland", "ON" to "Ontario", "AB" to "Alberta", "CDMX" to "Ciudad de México")
/** "lpg" is a litre of gas. "l" is always petrol or diesel, also in a car that was changed to gas later. */
val unitNames = mapOf("l" to R.string.unit_l, "lpg" to R.string.unit_l, "gal_us" to R.string.unit_gal, "gal_uk" to R.string.unit_gal, "kwh" to R.string.unit_kwh, "m3" to R.string.unit_m3, "kg" to R.string.unit_kg)

@Composable fun distanceUnit(u: String) = stringResource(if (u == "mi") R.string.unit_mi else R.string.unit_km)
