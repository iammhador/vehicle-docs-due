package io.github.iammhador.vehicledocsdue.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.iammhador.vehicledocsdue.R

@Composable
fun AppRoot(vm: AppViewModel, unlock: () -> Unit) {
    val data by vm.data.collectAsStateWithLifecycle()
    val prefs by vm.prefs.collectAsStateWithLifecycle()
    val bars = remember { SnackbarHostState() }
    vm.note?.let { n ->
        val text = stringResource(n.text); val back = stringResource(R.string.undo)
        LaunchedEffect(n) {
            val did = if (n.undo == null) bars.showSnackbar(text) else bars.showSnackbar(text, back, duration = SnackbarDuration.Long)
            if (vm.note === n) vm.note = null
            if (did == SnackbarResult.ActionPerformed) n.undo?.invoke()
        }
    }
    // Above the lock screen, so a half-filled form survives locking.
    val keep = rememberSaveableStateHolder()
    val seen = remember { mutableSetOf<String>() }
    LaunchedEffect(vm.stack.toList()) {
        // A closed form is forgotten. Without this it would open again with its old contents.
        (seen - vm.stack.toSet() - Go.TABS.toSet()).forEach(keep::removeState)
        seen.clear(); seen.addAll(vm.stack)
    }

    Box(Modifier.fillMaxSize().background(Ink.paper)) {
        when {
            vm.locked -> LockScreen(unlock)
            !data.loaded -> Unit
            !prefs.onboarded -> if (vm.stack.last() == Go.RESTORE) { BackHandler { vm.back() }; RestoreScreen(vm) } else Onboarding(vm)
            else -> {
                val place = vm.stack.last()
                BackHandler(vm.stack.size > 1) { vm.back() }
                Column(Modifier.fillMaxSize()) {
                    AnimatedContent(place, Modifier.weight(1f), transitionSpec = {
                        if (targetState in Go.TABS) fadeIn(tween(120, easing = LinearOutSlowInEasing)) togetherWith fadeOut(tween(120))
                        else (slideInVertically(tween(220)) { it / 30 } + fadeIn(tween(220))) togetherWith fadeOut(tween(120))
                    }, label = "place") { p -> keep.SaveableStateProvider(p) { CompositionLocalProvider(LocalPlace provides p) { Place(vm, p) } } }
                    // Below the content, not over it, so nothing can hide under it.
                    // While someone types, the room belongs to the field and the keyboard.
                    val ime = WindowInsets.ime; val density = androidx.compose.ui.platform.LocalDensity.current
                    val typing by remember(ime, density) { derivedStateOf { ime.getBottom(density) > 0 } }
                    if (place in Go.TABS && !typing) BottomBar(vm, place)
                }
            }
        }
        SnackbarHost(bars, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(16.dp, 0.dp, 16.dp, 76.dp).widthIn(max = 640.dp)) { Snackbar(it, shape = R12, containerColor = Ink.text, contentColor = Ink.onText, actionColor = Ink.onText) }
        if (vm.busy) Box(Modifier.fillMaxSize().background(Ink.scrim).clickable(enabled = true, onClick = {}), Alignment.Center) {
            Panel(Modifier.padding(40.dp)) { Row(verticalAlignment = Alignment.CenterVertically) { CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 3.dp); Spacer(Modifier.width(16.dp)); Text(stringResource(R.string.please_wait)) } }
        }
    }
}

@Composable
private fun Place(vm: AppViewModel, p: String) {
    val part = p.split("/")
    fun arg(i: Int) = part.getOrNull(i)?.ifEmpty { null }
    when (part[0]) {
        Go.HOME -> HomeScreen(vm)
        Go.WALLET -> WalletScreen(vm)
        Go.FUEL -> UsageScreen(vm)
        Go.MORE -> MoreScreen(vm)
        Go.CHECK -> CheckScreen(vm)
        Go.BACKUP -> BackupScreen(vm)
        Go.RESTORE -> RestoreScreen(vm)
        Go.ABOUT -> AboutScreen(vm)
        Go.RULES -> RulesScreen(vm)
        "paper" -> PaperScreen(vm, arg(1)!!)
        "edit" -> EditPaperScreen(vm, arg(1), null, null)
        "new" -> EditPaperScreen(vm, null, arg(1), arg(2))
        "renew" -> RenewScreen(vm, arg(1)!!)
        "photo" -> PhotoScreen(vm, arg(1)!!)
        "vehicle" -> VehicleScreen(vm, arg(1))
        "driver" -> DriverScreen(vm, arg(1))
        "fill" -> FillScreen(vm, arg(1)!!, arg(2))
        "service" -> ServiceScreen(vm, arg(1)!!, arg(2))
    }
}

@Composable
private fun BottomBar(vm: AppViewModel, place: String) {
    val items = listOf(Triple(Go.HOME, R.drawable.ic_home, R.string.tab_home), Triple(Go.WALLET, R.drawable.ic_wallet, R.string.tab_papers),
        Triple(Go.FUEL, R.drawable.ic_fuel, R.string.tab_costs), Triple(Go.MORE, R.drawable.ic_gear, R.string.tab_more))
    Column(Modifier.fillMaxWidth().background(Ink.card)) {
        HorizontalDivider(thickness = 1.dp, color = Ink.line)
        Row(Modifier.windowInsetsPadding(WindowInsets.navigationBars).align(Alignment.CenterHorizontally).widthIn(max = 640.dp).fillMaxWidth().heightIn(min = 64.dp).height(IntrinsicSize.Min).semantics { isTraversalGroup = true }) {
            items.forEach { (go, icon, name) ->
                val on = go == place
                Column(Modifier.weight(1f).fillMaxHeight().clickable(role = Role.Tab) { vm.pick(go) }.semantics(mergeDescendants = true) { selected = on }.padding(2.dp, 6.dp), Arrangement.Center, Alignment.CenterHorizontally) {
                    Box(Modifier.size(56.dp, 32.dp).clip(CircleShape).background(if (on) Ink.orangeSoft else Color.Transparent), Alignment.Center) { Ic(icon, if (on) Ink.orangeText else Ink.quiet) }
                    Text(stringResource(name), Modifier.padding(top = 2.dp), if (on) Ink.text else Ink.quiet, style = MaterialTheme.typography.labelMedium, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
                }
            }
        }
    }
}

@Composable
private fun LockScreen(unlock: () -> Unit) = Column(Modifier.fillMaxSize().padding(32.dp), Arrangement.Center, Alignment.CenterHorizontally) {
    Ic(R.drawable.ic_lock, Ink.quiet, 32.dp); Spacer(Modifier.height(16.dp))
    Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineLarge, textAlign = TextAlign.Center); Spacer(Modifier.height(24.dp))
    MainButton(stringResource(R.string.unlock), onClick = unlock)
}
