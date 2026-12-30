package io.github.iammhador.vehicledocsdue.ui

import android.annotation.SuppressLint
import android.app.KeyguardManager
import android.content.*
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings as Phone
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.core.content.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.iammhador.vehicledocsdue.BuildConfig
import io.github.iammhador.vehicledocsdue.R
import io.github.iammhador.vehicledocsdue.domain.PaperStatus
import io.github.iammhador.vehicledocsdue.domain.inLanguage
import io.github.iammhador.vehicledocsdue.reminders.Reminders
import java.time.*
import java.util.Currency

@Composable
fun ago(at: Long, say: Say): String {
    if (at == 0L) return stringResource(R.string.never)
    val day = Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault()).toLocalDate(); val d = LocalDate.now().toEpochDay() - day.toEpochDay()
    // In the future: it was noted while the phone's clock was wrong.
    return if (d < 0) say.date(day) else if (d == 0L) stringResource(R.string.today) else pluralStringResource(R.plurals.days_ago, d.toInt(), d.toInt())
}
private fun whenText(at: Long, c: Context) = android.text.format.DateUtils.formatDateTime(c, at, android.text.format.DateUtils.FORMAT_SHOW_DATE or android.text.format.DateUtils.FORMAT_SHOW_TIME or android.text.format.DateUtils.FORMAT_ABBREV_MONTH)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MoreScreen(vm: AppViewModel) {
    val p by vm.prefs.collectAsStateWithLifecycle(); val say = rememberSay(); val c = LocalContext.current
    var pick by remember { mutableStateOf("") }
    val heldBack = resumed(false) { Reminders.isHeldBack(c) }; val notify = resumed(true) { Reminders.canNotify(c) }
    when (pick) {
        "language" -> PickDialog(stringResource(R.string.language), languages, false, { pick = "" }, say.lang) { setLanguage(it, p.country) }
        "volume" -> PickDialog(stringResource(R.string.fuel_unit), listOf("l", "gal_us", "gal_uk").map { it to stringResource(volumeName(it)) }, false, { pick = "" }, p.volume) { x -> vm.settings { it.copy(volume = x) } }
        "days" -> OffsetsDialog(vm, p, say) { pick = "" }
        "currency" -> PickDialog(stringResource(R.string.currency), remember(say.lang) { Currency.getAvailableCurrencies().map { it.currencyCode to it.currencyCode + " · " + it.getDisplayName(say.locale) }.sortedBy { it.first } }, true, { pick = "" }, p.currency) { x -> vm.settings { it.copy(currency = x) } }
        "time" -> { val t = rememberTimePickerState(p.minuteOfDay / 60, p.minuteOfDay % 60, android.text.format.DateFormat.is24HourFormat(c))
            AlertDialog({ pick = "" }, confirmButton = { TextButton({ vm.settings { it.copy(minuteOfDay = t.hour * 60 + t.minute) }; pick = "" }) { Text(stringResource(R.string.ok)) } }, dismissButton = { TextButton({ pick = "" }) { Text(stringResource(R.string.cancel)) } }, text = { Column(Modifier.verticalScroll(rememberScrollState())) { TimeInput(t) } }) }
    }
    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.systemBars.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top)).verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
      Column(Modifier.widthIn(max = 640.dp).fillMaxWidth().padding(16.dp, 0.dp, 16.dp, 24.dp), Arrangement.spacedBy(8.dp)) {
        TabTitle(stringResource(R.string.tab_more))
        Group({ StateRow(R.drawable.ic_bell, stringResource(R.string.check_reminders), stringResource(if (!notify) R.string.check_notify_bad else if (heldBack) R.string.notify_off else R.string.check_reminders_detail), if (notify && !heldBack) null else PaperStatus.EXPIRED) { vm.open(Go.CHECK) } },
            { StateRow(R.drawable.ic_cloud, stringResource(R.string.backup), if (p.autoError) stringResource(R.string.auto_failed) else stringResource(R.string.last_backup, ago(p.lastBackup, say)), if (p.autoError) PaperStatus.EXPIRED else null) { vm.open(Go.BACKUP) } }, inset = 56.dp)
        Head(stringResource(R.string.reminders))
        Group({ SettingRow(stringResource(R.string.reminder_days), (p.offsets.filter { it > 0 }.map { say.number(it) } + if (0 in p.offsets) listOf(stringResource(R.string.same_day)) else emptyList()).joinToString(if (say.lang == "ar") "، " else ", ")) { pick = "days" } },
            { SettingRow(stringResource(R.string.reminder_time), android.text.format.DateFormat.getTimeFormat(c).format(java.util.GregorianCalendar(2026, 0, 1, p.minuteOfDay / 60, p.minuteOfDay % 60).time)) { pick = "time" } })
        Spacer(Modifier.height(8.dp))
        Group({ SettingRow(stringResource(R.string.language), languages.firstOrNull { it.first == say.lang }?.second ?: "English", R.drawable.ic_globe) { pick = "language" } })
        if (say.lang != "en") Quiet(stringResource(R.string.translation_note))
        Head(stringResource(R.string.units))
        Group({ SettingRow(stringResource(R.string.currency), p.currency) { pick = "currency" } },
            { Column(Modifier.padding(16.dp, 10.dp), Arrangement.spacedBy(8.dp)) { Text(stringResource(R.string.distance), style = MaterialTheme.typography.titleMedium); Segments(listOf("km", "mi"), p.distance, { distanceUnit(it) }) { x -> vm.settings { it.copy(distance = x) } } } },
            { SettingRow(stringResource(R.string.fuel_unit), stringResource(volumeName(p.volume))) { pick = "volume" } })
        Quiet(stringResource(R.string.currency_note))
        Head(stringResource(R.string.privacy_look))
        Group({ Box(Modifier.padding(horizontal = 16.dp)) { Toggle(stringResource(R.string.app_lock), p.appLock, stringResource(R.string.app_lock_detail)) { on -> if (on && !c.getSystemService(KeyguardManager::class.java).isDeviceSecure) vm.message = R.string.error_no_lock else vm.settings { it.copy(appLock = on) } } } },
            { Box(Modifier.padding(horizontal = 16.dp)) { Toggle(stringResource(R.string.simple_scene), p.simpleScene, stringResource(R.string.simple_scene_detail)) { on -> vm.settings { it.copy(simpleScene = on) } } } })
        Spacer(Modifier.height(8.dp))
        Group({ SettingRow(stringResource(R.string.country_rules), stringResource(R.string.country_rules_detail), R.drawable.ic_file) { vm.open(Go.RULES) } },
            { SettingRow(stringResource(R.string.about), stringResource(R.string.about_detail), R.drawable.ic_car) { vm.open(Go.ABOUT) } }, inset = 56.dp)
      }
    }
}

private fun volumeName(v: String) = when (v) { "gal_us" -> R.string.unit_gal_us; "gal_uk" -> R.string.unit_gal_uk; else -> R.string.unit_l_long }

/** A setting that can be in trouble. */
@Composable
private fun StateRow(icon: Int, title: String, detail: String, bad: PaperStatus?, onClick: () -> Unit) =
    GroupRow(title, detail, { Ic(icon, Ink.quiet) }, onClick, small = true) { if (bad != null) StatusMark(bad) else Ic(R.drawable.ic_next, Ink.quiet, 20.dp) }

/** Asks Android whether it may pause this app when it is not used. False: it may. Before Android 12 it only takes back permissions, which does not stop reminders. */
fun unusedOff(c: Context, got: (Boolean?) -> Unit) {
    val f = PackageManagerCompat.getUnusedAppRestrictionsStatus(c)
    f.addListener({ got(try { when (f.get()) { UnusedAppRestrictionsConstants.DISABLED -> true; UnusedAppRestrictionsConstants.API_31 -> false; else -> null } } catch (e: Exception) { null }) }, ContextCompat.getMainExecutor(c))
}

/** Phone makers that stop apps on their own need one more step. */
fun makerTip(): Int? { val maker = Build.MANUFACTURER.lowercase(java.util.Locale.ROOT); return when { maker in setOf("xiaomi", "redmi", "poco") -> R.string.tip_xiaomi; maker in setOf("oppo", "realme", "oneplus") -> R.string.tip_oppo; maker in setOf("vivo", "iqoo") -> R.string.tip_vivo; maker == "samsung" -> R.string.tip_samsung; maker in setOf("tecno", "infinix", "itel", "huawei", "honor") -> R.string.tip_other; else -> null } }

@SuppressLint("BatteryLife")
@Composable
fun CheckScreen(vm: AppViewModel) {
    val p by vm.prefs.collectAsStateWithLifecycle(); val c = LocalContext.current; val ask = rememberNotifyAsk()
    val notify = resumed(true) { Reminders.canNotify(c) }
    val silent = resumed(false) { Reminders.isSilent(c) }
    val battery = resumed(true) { c.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(c.packageName) }
    val heldBack = resumed(false) { Reminders.isHeldBack(c) }
    var unused by remember { mutableStateOf<Boolean?>(null) }
    resumed(0) { unusedOff(c) { unused = it }; 0 }
    val details = Intent(Phone.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + c.packageName))
    LaunchedEffect(Unit) { if (!p.seenCheck) vm.settings { it.copy(seenCheck = true) } }
    Page(stringResource(R.string.check_reminders), vm::back) {
        class Check(val ok: Boolean, val title: Int, val good: Int, val bad: Int, val s: PaperStatus, val fix: () -> Unit)
        val checks = listOfNotNull(
            Check(notify && !silent, R.string.check_notify, R.string.check_notify_ok, if (notify) R.string.check_notify_silent else R.string.check_notify_bad, if (notify) PaperStatus.SOON else PaperStatus.EXPIRED) { ask { if (!Reminders.canNotify(c) || Reminders.isSilent(c)) c.tryStart(if (Build.VERSION.SDK_INT >= 26) Intent(Phone.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Phone.EXTRA_APP_PACKAGE, c.packageName) else details) } },
            unused?.let { ok -> Check(ok, R.string.check_unused, R.string.check_unused_ok, R.string.check_unused_bad, PaperStatus.SOON) { c.tryStart(IntentCompat.createManageUnusedAppRestrictionsIntent(c, c.packageName)) } },
            if (heldBack) Check(false, R.string.check_battery, R.string.check_battery_ok, R.string.check_battery_stop, PaperStatus.EXPIRED) { c.tryStart(details) }
            else Check(battery, R.string.check_battery, R.string.check_battery_ok, R.string.check_battery_bad, PaperStatus.SOON) { if (!c.tryStart(Intent(Phone.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))) c.tryStart(details) },
        ).sortedBy { if (it.ok) 2 else if (it.s == PaperStatus.EXPIRED) 0 else 1 }
        if (p.cameLate) Panel(colour = Ink.yellowSoft) {
            Text(stringResource(R.string.came_late), style = MaterialTheme.typography.titleMedium); Text(stringResource(R.string.came_late_detail))
            WordButton(stringResource(R.string.ok), Modifier.offset(x = (-8).dp), colour = PaperStatus.SOON.softText()) { vm.settings { it.copy(cameLate = false) } }
        }
        Group(*checks.map<Check, @Composable () -> Unit> { k -> {
            Row(Modifier.fillMaxWidth().background(if (k.ok) Ink.card else k.s.soft()).heightIn(min = 56.dp).padding(16.dp, 12.dp)) {
                Box(Modifier.padding(top = 2.dp)) { StatusMark(if (k.ok) PaperStatus.VALID else k.s) }; Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(stringResource(k.title), style = MaterialTheme.typography.titleMedium); Text(stringResource(if (k.ok) k.good else k.bad), color = if (k.ok) Ink.quiet else Ink.text, style = MaterialTheme.typography.bodyMedium)
                    if (!k.ok) WordButton(stringResource(R.string.open_settings), Modifier.offset(x = (-8).dp), colour = k.s.softText(), onClick = k.fix)
                }
            }
        } }.toTypedArray(), inset = 0.dp)
        val tip = makerTip()
        if (tip != null) Panel(colour = Ink.yellowSoft) { Text(stringResource(R.string.tip_title), style = MaterialTheme.typography.titleMedium); Text(stringResource(tip)); WordButton(stringResource(R.string.open_settings), Modifier.offset(x = (-8).dp), colour = PaperStatus.SOON.softText()) { c.tryStart(details) } }
        Group({ ValueRow(stringResource(R.string.next_reminder), if (p.nextAlarm == 0L) stringResource(R.string.none_planned) else whenText(p.nextAlarm, c)) }, { ValueRow(stringResource(R.string.last_check), if (p.lastCheck == 0L) stringResource(R.string.never) else whenText(p.lastCheck, c)) })
        SoftButton(stringResource(R.string.send_test), Modifier.fillMaxWidth(), R.drawable.ic_bell) { vm.app.reminders.sendTest(); vm.message = R.string.test_sent }
        Head(stringResource(R.string.extra_safe)); Text(stringResource(R.string.extra_safe_detail), style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun PasswordDialog(vm: AppViewModel, close: () -> Unit, onOk: (String) -> Unit) {
    val a = vm.secrets["new"].orEmpty(); val b = vm.secrets["again"].orEmpty(); val onClose = { vm.secrets.remove("new"); vm.secrets.remove("again"); close() }
    var show by remember { mutableStateOf(false) }
    AlertDialog(onClose, confirmButton = { TextButton({ onClose(); onOk(a) }, enabled = a.length >= 8 && a == b) { Text(stringResource(R.string.next)) } }, dismissButton = { TextButton(onClose) { Text(stringResource(R.string.cancel)) } },
        title = { Text(stringResource(R.string.choose_password), style = MaterialTheme.typography.headlineSmall) }, text = { Column(Modifier.verticalScroll(rememberScrollState()), Arrangement.spacedBy(10.dp)) {
            Text(stringResource(R.string.password_warning)); Field(a, { vm.secrets["new"] = it }, stringResource(R.string.password_new), password = !show, errorText = if (a.isNotEmpty() && a.length < 8) stringResource(R.string.err_password_short) else null); Field(b, { vm.secrets["again"] = it }, stringResource(R.string.password_again), password = !show, errorText = if (b.isNotEmpty() && a != b) stringResource(R.string.err_password_differ) else null); Toggle(stringResource(R.string.show_password), show) { show = it }
        } })
}

@Composable
fun BackupScreen(vm: AppViewModel) {
    val p by vm.prefs.collectAsStateWithLifecycle(); val c = LocalContext.current; val say = rememberSay()
    var ask by rememberSaveable { mutableStateOf("") }
    // Kept in memory only. If Android closes the app meanwhile, the person is asked again.
    fun taken() = vm.secrets.remove("waiting")
    var plain by remember { mutableStateOf(false) }; var auto by rememberSaveable { mutableStateOf(false) }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { u -> val x = taken(); if (u != null) { if (x != null) vm.saveBackup(u, x) else vm.backupLost(u) } }
    val folder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { u -> val x = taken(); if (u != null) { if (x != null) vm.setAuto(u, x) else vm.message = R.string.error_backup } }
    val csv = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { it?.let(vm::export) }
    fun <T> androidx.activity.result.ActivityResultLauncher<T>.go(x: T) = try { launch(x) } catch (e: ActivityNotFoundException) { taken(); vm.message = R.string.error_no_app }
    if (ask.isNotEmpty()) { val what = ask; PasswordDialog(vm, { ask = "" }) { x -> when (what) { "save" -> { vm.secrets["waiting"] = x; save.go(vm.app.backups.fileName()) }; "auto" -> { vm.secrets["waiting"] = x; folder.go(null) }; else -> vm.shareBackup(x) { i -> c.tryStart(Intent.createChooser(i, null)) } } } }
    if (auto) Confirm(stringResource(R.string.auto_backup), stringResource(R.string.auto_detail), stringResource(if (p.autoFolder == null) R.string.choose_folder else R.string.turn_off), { auto = false }, danger = p.autoFolder != null) { if (p.autoFolder == null) ask = "auto" else vm.setAuto(null, null) }
    if (plain) Confirm(stringResource(R.string.export), stringResource(R.string.export_detail) + "\n\n" + stringResource(R.string.export_warning), stringResource(R.string.next), { plain = false }, danger = false) { csv.go("vehicle-docs-export.zip") }
    Page(stringResource(R.string.backup), vm::back) {
        Panel(colour = if (p.lastBackup == 0L || p.changedSinceBackup || p.photosMissing) Ink.yellowSoft else Ink.greenSoft) { Text(stringResource(R.string.last_backup, ago(p.lastBackup, say)), style = MaterialTheme.typography.titleLarge); if (p.changedSinceBackup && p.lastBackup > 0) Text(stringResource(R.string.changed_since)) }
        if (p.photosMissing) Text(stringResource(R.string.backup_missing), color = Ink.alarm)
        Text(stringResource(R.string.backup_detail), style = MaterialTheme.typography.bodyLarge)
        MainButton(stringResource(R.string.save_cloud), icon = R.drawable.ic_cloud) { ask = "save" }
        if (p.autoError) Text(stringResource(R.string.auto_failed_detail), color = Ink.alarm)
        Group({ SettingRow(stringResource(R.string.send_phone), null, R.drawable.ic_share) { ask = "share" } }, { SettingRow(stringResource(R.string.restore), null, R.drawable.ic_restore) { vm.restore = RestoreState.Idle; vm.open(Go.RESTORE) } },
            { SettingRow(stringResource(R.string.auto_backup), if (p.autoFolder == null) null else stringResource(R.string.auto_on), R.drawable.ic_folder) { auto = true } }, { SettingRow(stringResource(R.string.export), null, R.drawable.ic_file) { plain = true } }, inset = 56.dp)
    }
}

@Composable
fun RestoreScreen(vm: AppViewModel) {
    val say = rememberSay(); val data by vm.data.collectAsStateWithLifecycle(); val ask = rememberNotifyAsk()
    var uri by rememberSaveable { mutableStateOf<String?>(null) }; val pw = vm.secrets["open"].orEmpty(); var sure by remember { mutableStateOf(false) }; var show by remember { mutableStateOf(false) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { if (it != null) { uri = it.toString(); vm.restore = RestoreState.Idle } }
    if (sure) Confirm(stringResource(R.string.replace_title), stringResource(R.string.replace_detail), stringResource(R.string.replace), { sure = false }) { vm.applyBackup(true) }
    val s = vm.restore
    Page(stringResource(R.string.restore), vm::back) {
        when (s) {
            is RestoreState.Working -> Row(verticalAlignment = Alignment.CenterVertically) { CircularProgressIndicator(); Spacer(Modifier.width(16.dp)); Text(stringResource(R.string.please_wait)) }
            is RestoreState.Ready -> {
                val x = s.preview; val empty = data.vehicles.isEmpty() && data.drivers.isEmpty()
                Panel { Text(stringResource(R.string.inside_backup), style = MaterialTheme.typography.titleLarge)
                    if (x.made > 0) Info(stringResource(R.string.made_on), say.date(Instant.ofEpochMilli(x.made).atZone(ZoneId.systemDefault()).toLocalDate()))
                    Info(stringResource(R.string.vehicles), say.number(x.vehicles)); Info(stringResource(R.string.drivers), say.number(x.drivers)); Info(stringResource(R.string.tab_papers), say.number(x.papers)); Info(stringResource(R.string.photos), say.number(x.photos)); Info(stringResource(R.string.fuel_entries), say.number(x.fuel)) }
                if (x.missing > 0) Panel(colour = Ink.yellowSoft) { Text(pluralStringResource(R.plurals.photos_missing, x.missing, x.missing), style = MaterialTheme.typography.titleMedium) }
                if (empty) MainButton(stringResource(R.string.restore_now)) { vm.applyBackup(true) }
                else { MainButton(stringResource(R.string.merge)) { vm.applyBackup(false) }; Quiet(stringResource(R.string.merge_detail)); SoftButton(stringResource(R.string.replace), Modifier.fillMaxWidth(), colour = Ink.alarm) { sure = true } }
            }
            is RestoreState.Done -> { Panel(colour = Ink.greenSoft) { Text(stringResource(R.string.restored), style = MaterialTheme.typography.titleLarge); Text(stringResource(R.string.restored_detail)) }; MainButton(stringResource(R.string.done)) { ask { vm.restore = RestoreState.Idle; vm.opened(); vm.tab(Go.HOME) } } }
            else -> {
                Text(stringResource(R.string.restore_detail), style = MaterialTheme.typography.bodyLarge)
                SoftButton(stringResource(if (uri == null) R.string.choose_backup else R.string.choose_other), Modifier.fillMaxWidth(), R.drawable.ic_cloud) { try { pick.launch(arrayOf("*/*")) } catch (e: ActivityNotFoundException) { vm.message = R.string.error_no_app } }
                if (uri != null) { Text(stringResource(R.string.file_chosen)); Field(pw, { vm.secrets["open"] = it }, stringResource(R.string.password), password = !show); Toggle(stringResource(R.string.show_password), show) { show = it }; MainButton(stringResource(R.string.open_backup), enabled = pw.isNotEmpty()) { vm.openBackup(Uri.parse(uri), pw) } }
                if (s is RestoreState.Failed) Panel(Modifier.semantics { liveRegion = androidx.compose.ui.semantics.LiveRegionMode.Polite }, colour = Ink.redSoft) { Text(stringResource(s.message), style = MaterialTheme.typography.titleMedium); Text(stringResource(R.string.nothing_changed)) }
            }
        }
    }
}

@Composable
fun RulesScreen(vm: AppViewModel) {
    val p by vm.prefs.collectAsStateWithLifecycle(); val say = rememberSay(); var code by rememberSaveable { mutableStateOf(p.country) }
    Page(stringResource(R.string.country_rules), vm::back) {
        Text(stringResource(R.string.rules_intro), style = MaterialTheme.typography.bodyLarge); CountryPick(vm, code, null, say, false) { a, _ -> code = a }
        val k = vm.app.countries[code]
        k?.papers?.forEach { t ->
            Head(t.names.inLanguage(say.lang))
            t.rules.forEach { r -> Panel {
                Text((listOfNotNull(r.regions?.joinToString { regionNames[it] ?: it }, r.vehicles?.map { x -> typeNames.entries.first { it.key.key == x }.value }?.map { stringResource(it) }?.joinToString() ?: if (t.owner == "vehicle") stringResource(R.string.all_vehicles) else null, r.uses?.map { x -> useNames.entries.first { it.key.key == x }.value }?.map { stringResource(it) }?.joinToString(), r.registeredFrom?.let { "≥ " + say.date(it) }, r.registeredBefore?.let { "< " + say.date(it) })).joinToString(" · "), style = MaterialTheme.typography.bodyMedium)
                r.firstMonths?.let { Info(stringResource(R.string.first_period), pluralStringResource(R.plurals.months_n, it, it)) }
                r.later.forEach { l -> Info(l.untilAgeYears?.let { pluralStringResource(R.plurals.later_until, it, it) } ?: stringResource(R.string.later_period), pluralStringResource(R.plurals.months_n, l.months, l.months)) }
            }; RuleNote(k, r, say) }
        }
    }
}

@Composable
fun AboutScreen(vm: AppViewModel) = Page(stringResource(R.string.about), vm::back) {
    Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineLarge); Quiet(BuildConfig.VERSION_NAME)
    listOf(R.string.about_private, R.string.about_not_gov, R.string.about_photo, R.string.about_licence, R.string.about_fonts).forEach { Text(stringResource(it), style = MaterialTheme.typography.bodyLarge) }
}
