package com.snkb.chieftimer

import android.app.Application
import android.content.Context
import com.snkb.chieftimer.crash.CrashReporter
import kotlinx.coroutines.launch

/**
 * Installs the crash catcher as early as possible: `attachBaseContext` runs before any
 * ContentProvider (androidx.startup) and before `onCreate`, so even start-up crashes are caught.
 * The `:crash` process (the crash screen itself) keeps the system handler, so a broken crash
 * screen can never loop.
 */
class ChiefApp : Application() {
    override fun onCreate() {
        super.onCreate()
        if (!CrashReporter.isCrashProcess(this)) {
            com.snkb.chieftimer.ui.GlassSetting.init(this)
            com.snkb.chieftimer.ui.ScrollBlurSetting.init(this)
            com.snkb.chieftimer.ui.theme.AppFontStore.init(this)
            com.snkb.chieftimer.data.UpdateHistoryStore.record(this)
        }
        // Event alerts keep one alarm for the next alert; make sure it exists (it is cleared by force-stop, not by a reboot).
        runCatching { if (!CrashReporter.isCrashProcess(this)) com.snkb.chieftimer.notify.EventAlerts.schedule(this) }
        runCatching { if (!CrashReporter.isCrashProcess(this)) com.snkb.chieftimer.widget.WinterVillageWorker.schedule(this) }
        if (!CrashReporter.isCrashProcess(this)) {
            kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.Default).launch {
                runCatching { com.snkb.chieftimer.online.OnlineRefresher.applyKeyState(this@ChiefApp) }
            }
        }
    }

    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(base)
        // The crash catcher must never be the thing that stops the app from starting.
        try {
            if (!CrashReporter.isCrashProcess(this)) CrashReporter.install(this)
        } catch (_: Throwable) {
        }
    }

    @Suppress("DEPRECATION")
    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (CrashReporter.isCrashProcess(this)) return
        com.snkb.chieftimer.widget.WidgetIcons.trimIfInitialized(level)
        if (level >= TRIM_MEMORY_BACKGROUND) {
            com.snkb.chieftimer.ui.TavernTextureCache.trim()
        }
    }

    @Suppress("DEPRECATION")
    override fun onLowMemory() {
        super.onLowMemory()
        if (CrashReporter.isCrashProcess(this)) return
        com.snkb.chieftimer.widget.WidgetIcons.trimIfInitialized(TRIM_MEMORY_COMPLETE)
        com.snkb.chieftimer.ui.TavernTextureCache.trim()
    }
}
