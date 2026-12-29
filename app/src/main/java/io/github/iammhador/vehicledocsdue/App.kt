package io.github.iammhador.vehicledocsdue

import android.app.Application
import io.github.iammhador.vehicledocsdue.backup.Backups
import io.github.iammhador.vehicledocsdue.data.*
import io.github.iammhador.vehicledocsdue.reminders.Reminders

class App : Application() {
    val db by lazy { AppDatabase.open(this) { settings.update { it.copy(dataDamaged = true) } } }
    val settings by lazy { Settings(this) }
    val vault by lazy { Vault(this) }
    val countries by lazy { Countries(this) }
    val reminders by lazy { Reminders(this) }
    val backups by lazy { Backups(this) }

    override fun onCreate() {
        super.onCreate()
        Reminders.channel(this)
        Reminders.startDailyCheck(this)
    }
}
