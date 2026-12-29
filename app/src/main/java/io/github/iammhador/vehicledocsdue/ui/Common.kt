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
    Button(onClick, modifier.fillMaxWidth().heightIn(min = 56.dp), enabled, shape = RoundedCornerShape(20.dp)) {
        if (icon != null) { Ic(icon); Spacer(Modifier.width(10.dp)) }
        Text(text, style = MaterialTheme.typography.titleMedium)
    }

@Composable
fun SoftButton(text: String, modifier: Modifier = Modifier, icon: Int? = null, colour: Color = Ink.text, onClick: () -> Unit) =
    Surface(onClick, modifier.heightIn(min = 52.dp), shape = RoundedCornerShape(18.dp), color = Ink.soft, contentColor = colour) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), Arrangement.Center, Alignment.CenterVertically) {
            if (icon != null) { Ic(icon, size = 22.dp); Spacer(Modifier.width(8.dp)) }
            Text(text, style = MaterialTheme.typography.labelLarge)
        }
    }

@Composable
fun Panel(modifier: Modifier = Modifier, colour: Color = Ink.card, onClick: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(24.dp)
    val m = modifier.fillMaxWidth().shadow(3.dp, shape, ambientColor = Color(0x22503010), spotColor = Color(0x33503010)).clip(shape).background(colour)
        .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).padding(18.dp)
    Column(m, content = content)
}

/** A screen with a title and a back button. */
@Composable
fun Page(title: String, onBack: () -> Unit, bottom: (@Composable ColumnScope.() -> Unit)? = null, form: Any? = null, content: @Composable ColumnScope.() -> Unit) {
    // [form] is what the person has filled in. If it differs from the start, going back asks first.
    val first = androidx.compose.runtime.saveable.rememberSaveable { form.toString() }
    var leaving by remember { mutableStateOf(false) }
    val goBack = { if (form.toString() != first) leaving = true else onBack() }
    androidx.activity.compose.BackHandler(form.toString() != first) { leaving = true }
    if (leaving) Confirm(stringResource(R.string.leave_title), stringResource(R.string.leave_detail), stringResource(R.string.leave_yes), { leaving = false }, onBack)
    // On a low screen (a phone on its side) the buttons scroll with the page, so the keyboard leaves room to type.
    val low = androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp < 480
    Column(Modifier.fillMaxSize().background(Ink.paper).windowInsetsPadding(WindowInsets.safeDrawing)) {
        Row(Modifier.fillMaxWidth().padding(8.dp, 6.dp, 20.dp, 6.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(goBack, Modifier.size(52.dp)) { Ic(R.drawable.ic_back, label = stringResource(R.string.back)) }
            Spacer(Modifier.width(4.dp))
            Text(title, Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.headlineMedium)
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(20.dp, 6.dp, 20.dp, 28.dp), Arrangement.spacedBy(14.dp)) { content(); if (low && bottom != null) bottom() }
        if (bottom != null && !low) Column(Modifier.fillMaxWidth().padding(20.dp, 8.dp, 20.dp, 14.dp), Arrangement.spacedBy(8.dp), content = bottom)
    }
}

@Composable fun Head(text: String, modifier: Modifier = Modifier) =
    Text(text, modifier.padding(top = 8.dp).semantics { heading() }, style = MaterialTheme.typography.titleLarge)
@Composable fun Quiet(text: String, modifier: Modifier = Modifier) = Text(text, modifier, Ink.quiet, style = MaterialTheme.typography.bodyMedium)

@Composable
fun Choice(text: String, chosen: Boolean, modifier: Modifier = Modifier, icon: (@Composable () -> Unit)? = null, onClick: () -> Unit) =
    Surface(onClick, modifier.heightIn(min = 48.dp).semantics { selected = chosen; role = Role.RadioButton }, shape = RoundedCornerShape(16.dp),
        color = if (chosen) Ink.text else Ink.soft, contentColor = if (chosen) Color.White else Ink.text) {
        Row(Modifier.padding(16.dp, 12.dp), Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) { icon?.invoke(); Text(text, style = MaterialTheme.typography.labelLarge) }
    }

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun <T> Choices(items: List<T>, chosen: T?, label: @Composable (T) -> String, onPick: (T) -> Unit) =
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items.forEach { Choice(label(it), it == chosen) { onPick(it) } }
    }

@Composable
fun Toggle(text: String, on: Boolean, detail: String? = null, onChange: (Boolean) -> Unit) =
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).selectableToggle(on, onChange).heightIn(min = 56.dp).padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) { Text(text, style = MaterialTheme.typography.bodyLarge); if (detail != null) Quiet(detail) }
        Spacer(Modifier.width(12.dp)); Switch(on, null)
    }
private fun Modifier.selectableToggle(on: Boolean, change: (Boolean) -> Unit) =
    this.then(Modifier.clickable(role = Role.Switch) { change(!on) }.semantics { toggleableState = androidx.compose.ui.state.ToggleableState(on) })

@Composable
fun Field(value: String, onChange: (String) -> Unit, label: String, modifier: Modifier = Modifier, number: Boolean = false, suffix: String? = null,
          error: Boolean = false, lines: Int = 1, password: Boolean = false, errorText: String? = null) =
    OutlinedTextField(value, onChange, modifier.fillMaxWidth(), label = { Text(label) }, isError = error || errorText != null, supportingText = errorText?.let { { Text(it) } }, singleLine = lines == 1, minLines = lines,
        suffix = suffix?.let { { Text(it) } }, shape = RoundedCornerShape(16.dp), textStyle = MaterialTheme.typography.bodyLarge,
        visualTransformation = if (password) PasswordVisualTransformation() else VisualTransformation.None,
        keyboardOptions = KeyboardOptions(capitalization = if (password) KeyboardCapitalization.None else KeyboardCapitalization.Sentences,
            keyboardType = if (password) KeyboardType.Password else if (number) KeyboardType.Decimal else KeyboardType.Text),
        colors = OutlinedTextFieldDefaults.colors(focusedContainerColor = Ink.card, unfocusedContainerColor = Ink.card))

@Composable
fun StatusPill(s: PaperStatus, text: String, modifier: Modifier = Modifier) =
    Row(modifier.clip(CircleShape).background(s.colour()).padding(10.dp, 5.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
        Ic(s.icon(), s.on(), 16.dp); Text(text, color = s.on(), style = MaterialTheme.typography.labelMedium.copy(fontSize = 14.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold))
    }

@Composable
fun Plate(text: String, modifier: Modifier = Modifier) =
    Box(modifier.clip(RoundedCornerShape(8.dp)).background(Color.White).border(2.dp, Ink.text, RoundedCornerShape(8.dp)).padding(12.dp, 4.dp)) {
        Text(text, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }

@Composable
fun daysText(d: Int): String = when {
    d == 0 -> stringResource(R.string.due_today)
    d > 0 -> pluralStringResource(R.plurals.due_in_days, d, d)
    else -> pluralStringResource(R.plurals.expired_days_ago, -d, -d)
}

/** Digits roll to their new value. Screen readers get the plain text once. */
@Composable
fun Rolling(text: String, style: TextStyle, colour: Color = LocalContentColor.current, modifier: Modifier = Modifier) {
    // Joined scripts and currency words must not be cut into single letters.
    if (text.any { Character.UnicodeBlock.of(it) == Character.UnicodeBlock.ARABIC && !it.isDigit() || it in '\u0980'..'\u09E5' || it in '\u0900'..'\u0965' }) {
        Text(text, modifier, colour, style = style); return
    }
    val measure = androidx.compose.ui.text.rememberTextMeasurer()
    BoxWithConstraints(modifier.clearAndSetSemantics { contentDescription = text }) {
      // Large text settings: the whole number gets smaller, so no digit is ever cut off.
      val wide = text.sumOf { measure.measure(it.toString(), style).size.width }
      val fit = if (wide > constraints.maxWidth) style.copy(fontSize = style.fontSize * (constraints.maxWidth.toFloat() / wide * 0.98f)) else style
      Row {
        text.forEachIndexed { i, c ->
            key(text.length - i) {
                AnimatedContent(c, transitionSpec = {
                    (slideInVertically(spring(stiffness = 260f)) { it } + fadeIn()) togetherWith (slideOutVertically(spring(stiffness = 260f)) { -it } + fadeOut()) using SizeTransform(false)
                }, label = "digit") { Text(it.toString(), color = colour, style = fit, softWrap = false) }
            }
        }
      }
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
    Surface({ open = true }, Modifier.fillMaxWidth().heightIn(min = 60.dp), shape = RoundedCornerShape(16.dp), color = Ink.card, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)) {
        Row(Modifier.padding(16.dp, 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) { Quiet(label); Text(date?.let(say::date) ?: stringResource(R.string.choose_date), style = MaterialTheme.typography.bodyLarge) }
            if (date != null && onClear != null) IconButton(onClear) { Ic(R.drawable.ic_close, label = stringResource(R.string.clear)) } else Ic(R.drawable.ic_calendar, Ink.quiet)
        }
    }
}

@Composable
fun Confirm(title: String, text: String, yes: String, onClose: () -> Unit, onYes: () -> Unit) = AlertDialog(onClose,
    confirmButton = { TextButton({ onClose(); onYes() }) { Text(yes, color = Ink.red) } }, dismissButton = { TextButton(onClose) { Text(stringResource(R.string.cancel)) } },
    title = { Text(title, style = MaterialTheme.typography.titleLarge) }, text = { Text(text) })

/** A long list to pick from, with a search box. */
@Composable
fun <T> PickDialog(title: String, items: List<Pair<T, String>>, search: Boolean, onClose: () -> Unit, onPick: (T) -> Unit) {
    var q by remember { mutableStateOf("") }
    AlertDialog(onClose, confirmButton = {}, dismissButton = { TextButton(onClose) { Text(stringResource(R.string.cancel)) } },
        title = { Text(title, style = MaterialTheme.typography.titleLarge) }, text = {
            Column {
                if (search) { Field(q, { q = it }, stringResource(R.string.search)); Spacer(Modifier.height(8.dp)) }
                Column(Modifier.weight(1f, false).verticalScroll(rememberScrollState())) {
                    items.filter { it.second.contains(q.trim(), true) }.forEach { (v, t) ->
                        Text(t, Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { onClose(); onPick(v) }.heightIn(min = 48.dp).padding(8.dp, 13.dp), style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        })
}

@Composable
fun PickRow(label: String, value: String, onClick: () -> Unit) =
    Surface(onClick, Modifier.fillMaxWidth().heightIn(min = 60.dp), shape = RoundedCornerShape(16.dp), color = Ink.card, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)) {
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
val fuelNames = mapOf(Fuel.PETROL to R.string.fuel_petrol, Fuel.DIESEL to R.string.fuel_diesel, Fuel.CNG to R.string.fuel_cng, Fuel.LPG to R.string.fuel_lpg, Fuel.ELECTRIC to R.string.fuel_electric, Fuel.HYBRID to R.string.fuel_hybrid)
val regionNames = mapOf("NSW" to "New South Wales", "GB" to "England, Scotland, Wales", "NI" to "Northern Ireland", "ON" to "Ontario", "AB" to "Alberta", "CDMX" to "Ciudad de México")
val unitNames = mapOf("l" to R.string.unit_l, "gal_us" to R.string.unit_gal, "gal_uk" to R.string.unit_gal, "kwh" to R.string.unit_kwh, "m3" to R.string.unit_m3, "kg" to R.string.unit_kg)

@Composable fun distanceUnit(u: String) = stringResource(if (u == "mi") R.string.unit_mi else R.string.unit_km)
