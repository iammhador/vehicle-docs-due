package io.github.iammhador.vehicledocsdue

import android.app.KeyguardManager
import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.iammhador.vehicledocsdue.reminders.Reminders
import io.github.iammhador.vehicledocsdue.ui.*

class MainActivity : AppCompatActivity() {
    private val vm: AppViewModel by viewModels()
    private val unlock = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        vm.asking = false
        if (it.resultCode == RESULT_OK) vm.locked = false
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Android 7 can only draw white buttons, so they get a dark strip behind them.
        enableEdgeToEdge(SystemBarStyle.auto(0, 0), SystemBarStyle.auto(0, 0x9917211D.toInt()))
        if (savedInstanceState == null) follow(intent)
        setContent {
            val prefs by vm.prefs.collectAsStateWithLifecycle()
            LaunchedEffect(prefs.appLock) { hideFromRecents(prefs.appLock) }
            AppTheme { AppRoot(vm, ::askUnlock) }
        }
    }

    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); follow(intent) }
    private fun follow(i: Intent) { if (i.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY == 0) { if (i.hasExtra(Reminders.TAPPED)) vm.app.reminders.tapped(); vm.openFrom(i.getStringExtra(Reminders.PLACE)) } }

    private fun hideFromRecents(on: Boolean) = if (on) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE) else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)

    private val clock = object : android.content.BroadcastReceiver() { override fun onReceive(c: android.content.Context, i: Intent) = vm.newDay() }

    override fun onStart() {
        super.onStart()
        androidx.core.content.ContextCompat.registerReceiver(this, clock, android.content.IntentFilter(Intent.ACTION_DATE_CHANGED).apply { addAction(Intent.ACTION_TIMEZONE_CHANGED); addAction(Intent.ACTION_TIME_CHANGED) },
            androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED)
        vm.opened()
        hideFromRecents(vm.prefs.value.appLock)
        if (vm.locked) askUnlock()
    }

    override fun onStop() {
        super.onStop()
        unregisterReceiver(clock)
        if (!isChangingConfigurations && !vm.asking) vm.wentAway()
    }

    /** Uses the phone's own PIN, pattern or fingerprint. */
    @Suppress("DEPRECATION")
    private fun askUnlock() {
        if (vm.asking) return
        val i = getSystemService(KeyguardManager::class.java)
            .createConfirmDeviceCredentialIntent(getString(R.string.app_name), getString(R.string.lock_reason))
        // The phone's screen lock was removed: there is nothing left to ask for.
        if (i == null) { vm.locked = false; return }
        vm.asking = true
        unlock.launch(i)
    }
}
