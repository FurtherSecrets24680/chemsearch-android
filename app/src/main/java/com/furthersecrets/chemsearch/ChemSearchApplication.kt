package com.furthersecrets.chemsearch

import android.app.Application
import android.content.Context
import android.content.res.Configuration
import com.furthersecrets.chemsearch.data.ChemicalDatabase
import com.furthersecrets.chemsearch.data.CrashLogRepository
import com.furthersecrets.chemsearch.ui.DebugLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.util.Locale

class ChemSearchApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        CrashLogRepository(this).install { DebugLog.snapshot() }
        // Warm the bundled chemical database on a background thread. Screens
        // (home banner, database browser, library summary) read it through a
        // cached loader, so this keeps the first JSON parse off the main thread.
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            ChemicalDatabase.load(this@ChemSearchApplication)
        }
    }

    override fun attachBaseContext(base: Context) {
        val languageKey = base
            .getSharedPreferences("chemsearch_prefs", Context.MODE_PRIVATE)
            .getString("language", "system")
        super.attachBaseContext(base.withAppLanguage(languageKey))
    }
}

internal fun Context.withAppLanguage(languageKey: String?): Context {
    if (languageKey.isNullOrBlank() || languageKey == "system") return this
    val configuration = Configuration(resources.configuration)
    configuration.setLocale(Locale.forLanguageTag(languageKey))
    return createConfigurationContext(configuration)
}