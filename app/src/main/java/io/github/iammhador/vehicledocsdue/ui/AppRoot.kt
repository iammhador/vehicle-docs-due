package io.github.iammhador.vehicledocsdue.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.tween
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
    vm.message?.let { m -> val t = stringResource(m); LaunchedEffect(m, t) { bars.showSnackbar(t); vm.message = null } }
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
                AnimatedContent(place, transitionSpec = {
                    if (targetState in Go.TABS) fadeIn(tween(160)) togetherWith fadeOut(tween(120))
                    else (slideInVertically(tween(260)) { it / 12 } + fadeIn(tween(200))) togetherWith fadeOut(tween(140))
                }, label = "place") { p -> keep.SaveableStateProvider(p) { Place(vm, p) } }
                if (place in Go.TABS) BottomBar(vm, place, Modifier.align(Alignment.BottomCenter))
            }
        }
        SnackbarHost(bars, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 88.dp))
        if (vm.busy) Box(Modifier.fillMaxSize().background(Color(0x55000000)).clickable(enabled = true, onClick = {}), Alignment.Center) {
            Panel(Modifier.padding(40.dp)) { Row(verticalAlignment = Alignment.CenterVertically) { CircularProgressIndicator(); Spacer(Modifier.width(18.dp)); Text(stringResource(R.string.please_wait)) } }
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
        "fill" -> FillScreen(vm, arg(1)!!)
        "service" -> ServiceScreen(vm, arg(1)!!, arg(2))
    }
}

@Composable
private fun BottomBar(vm: AppViewModel, place: String, modifier: Modifier) {
    val items = listOf(Triple(Go.HOME, R.drawable.ic_home, R.string.tab_home), Triple(Go.WALLET, R.drawable.ic_wallet, R.string.tab_papers),
        Triple(Go.FUEL, R.drawable.ic_fuel, R.string.tab_costs), Triple(Go.MORE, R.drawable.ic_gear, R.string.tab_more))
    Row(modifier.navigationBarsPadding().padding(16.dp, 10.dp).widthIn(max = 520.dp).fillMaxWidth().shadow(12.dp, RoundedCornerShape(30.dp), spotColor = Color(0x66503010))
        .clip(RoundedCornerShape(30.dp)).background(Ink.card).padding(6.dp).semantics { isTraversalGroup = true }, Arrangement.SpaceBetween) {
        items.forEach { (go, icon, name) ->
            val on = go == place
            Column(Modifier.weight(1f).clip(RoundedCornerShape(24.dp)).background(if (on) Ink.orange else Color.Transparent)
                .clickable(role = Role.Tab) { vm.tab(go) }.semantics(mergeDescendants = true) { selected = on }.heightIn(min = 54.dp).padding(2.dp, 7.dp),
                Arrangement.Center, Alignment.CenterHorizontally) {
                val c = if (on) Color.White else Ink.quiet
                Ic(icon, c)
                Text(stringResource(name), color = c, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
            }
        }
    }
}

@Composable
private fun LockScreen(unlock: () -> Unit) = Column(Modifier.fillMaxSize().padding(32.dp), Arrangement.Center, Alignment.CenterHorizontally) {
    Ic(R.drawable.ic_lock, size = 64.dp); Spacer(Modifier.height(16.dp))
    Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineLarge, textAlign = TextAlign.Center); Spacer(Modifier.height(24.dp))
    MainButton(stringResource(R.string.unlock), onClick = unlock)
}
