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
    private var asking = false
    private val unlock = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        asking = false
        if (it.resultCode == RESULT_OK) vm.locked = false
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // The app has one bright look, also when the phone is in dark mode.
        // Android 7 can only draw white buttons, so they get a dark strip behind them.
        enableEdgeToEdge(SystemBarStyle.light(0, 0), SystemBarStyle.light(0, 0x99231A05.toInt()))
        if (savedInstanceState == null) follow(intent)
        setContent {
            val prefs by vm.prefs.collectAsStateWithLifecycle()
            LaunchedEffect(prefs.appLock) { hideFromRecents(prefs.appLock) }
            AppTheme { AppRoot(vm, ::askUnlock) }
        }
    }

    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); follow(intent) }
    private fun follow(i: Intent) { if (i.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY == 0) vm.openFrom(i.getStringExtra(Reminders.PLACE)) }

    private fun hideFromRecents(on: Boolean) = if (on) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE) else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)

    override fun onStart() {
        super.onStart()
        vm.opened()
        hideFromRecents(vm.prefs.value.appLock)
        if (vm.locked) askUnlock()
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations && !asking) vm.wentAway()
    }

    /** Uses the phone's own PIN, pattern or fingerprint. */
    @Suppress("DEPRECATION")
    private fun askUnlock() {
        if (asking) return
        val i = getSystemService(KeyguardManager::class.java)
            .createConfirmDeviceCredentialIntent(getString(R.string.app_name), getString(R.string.lock_reason))
        // The phone's screen lock was removed: there is nothing left to ask for.
        if (i == null) { vm.locked = false; return }
        asking = true
        unlock.launch(i)
    }
}
