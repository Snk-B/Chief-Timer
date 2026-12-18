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
    private val appScope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        val isCrash = CrashReporter.isCrashProcess(this)
        if (!isCrash) {
            com.snkb.chieftimer.ui.GlassSetting.init(this)
            com.snkb.chieftimer.ui.ScrollBlurSetting.init(this)
            com.snkb.chieftimer.ui.theme.AppFontStore.init(this)
            appScope.launch {
                runCatching { com.snkb.chieftimer.data.UpdateHistoryStore.record(this@ChiefApp) }
                runCatching { com.snkb.chieftimer.notify.EventAlerts.schedule(this@ChiefApp) }
                runCatching { com.snkb.chieftimer.widget.WinterVillageWorker.schedule(this@ChiefApp) }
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
            com.snkb.chieftimer.ui.RemoteImage.trim()
            com.snkb.chieftimer.online.TierIcons.trim()
            com.snkb.chieftimer.ui.AccountAvatarStore.trim()
        }
    }

    @Suppress("DEPRECATION")
    override fun onLowMemory() {
        super.onLowMemory()
        if (CrashReporter.isCrashProcess(this)) return
        com.snkb.chieftimer.widget.WidgetIcons.trimIfInitialized(TRIM_MEMORY_COMPLETE)
        com.snkb.chieftimer.ui.TavernTextureCache.trim()
        com.snkb.chieftimer.ui.RemoteImage.trim()
        com.snkb.chieftimer.online.TierIcons.trim()
        com.snkb.chieftimer.ui.AccountAvatarStore.trim()
    }
}
