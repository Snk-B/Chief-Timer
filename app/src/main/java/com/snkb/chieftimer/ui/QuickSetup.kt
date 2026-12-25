package com.snkb.chieftimer.ui

import android.Manifest
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.snkb.chieftimer.R
import com.snkb.chieftimer.sync.ClipboardAutoSync
import com.snkb.chieftimer.sync.IdleAlert
import com.snkb.chieftimer.sync.LiveUpdateAlert
import com.snkb.chieftimer.ui.theme.LocalChiefPalette
import com.snkb.chieftimer.ui.theme.TavernGreenLight

internal object QuickSetupPrefs {
    private const val PREFS = "quick_setup"
    private const val KEY_DONE = "done"

    fun isDone(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_DONE, false)

    /** True right after an install or reinstall (not after an update): Android may restore village data, while permissions start off. */
    fun freshInstall(context: Context): Boolean = runCatching {
        val info = context.packageManager.getPackageInfo(context.packageName, 0)
        info.firstInstallTime == info.lastUpdateTime
    }.getOrDefault(false)

    fun setDone(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_DONE, true).apply()
    }
}

/**
 * First-launch 3D Tavern onboarding sheet configuring notifications, reliable alarms/battery,
 * live status bar countdown, idle reminder, and clipboard auto-import.
 */
@Composable
internal fun QuickSetupDialog(onDone: () -> Unit) {
    val context = LocalContext.current
    val pal = LocalChiefPalette.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var tick by remember { mutableIntStateOf(0) }
    var asked by remember { mutableStateOf(false) }

    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) { tick++ }
    }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { tick++ }
    val needs = remember(tick) { missing(context) }
    val canInstall = remember(tick) {
        runCatching { context.packageManager.canRequestPackageInstalls() }.getOrDefault(true)
    }
    val wallpaperOn = remember(tick) {
        com.snkb.chieftimer.widget.WidgetGlass.hasAccess(context)
    }
    val grantWallpaper = com.snkb.chieftimer.widget.rememberWallpaperGrant { tick++ }

    var liveOn by remember { mutableStateOf(LiveUpdateAlert.enabled(context)) }
    var idleOn by remember { mutableStateOf(IdleAlert.enabled(context)) }
    var idleHours by remember { mutableIntStateOf(IdleAlert.hours(context)) }
    var autoClipOn by remember { mutableStateOf(ClipboardAutoSync.enabled(context)) }

    fun fix(need: Need) = fixNeed(context, need, asked) {
        asked = true
        ask.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    val bgBrush = remember(pal) {
        Brush.verticalGradient(listOf(pal.screenBgTop, pal.screenBgMid, pal.screenBgBot))
    }

    Dialog(
        onDismissRequest = {},
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = false,
            dismissOnClickOutside = false,
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(bgBrush)
                .systemBarsPadding()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                TavernWoodBanner {
                    ClashOutlinedText(
                        text = stringResource(R.string.quick_setup_title),
                        fontSize = 22.sp,
                        color = Color.White,
                        strokeWidth = 5.5f,
                        maxLines = 1,
                    )
                    Text(
                        text = stringResource(R.string.quick_setup_subtitle),
                        style = MaterialTheme.typography.bodyMedium,
                        color = pal.bannerSubText,
                    )
                }

                QuickSetupCard(
                    title = stringResource(R.string.quick_setup_notif_title),
                    desc = stringResource(R.string.quick_setup_notif_desc),
                ) {
                    QuickSetupStatusButton(
                        active = Need.NOTIFICATIONS !in needs,
                        onAllow = { fix(Need.NOTIFICATIONS) },
                    )
                }

                val reliable = needs.firstOrNull { it == Need.BATTERY } ?: needs.firstOrNull { it == Need.ALARMS }
                QuickSetupCard(
                    title = stringResource(R.string.quick_setup_battery_title),
                    desc = stringResource(R.string.quick_setup_battery_desc),
                ) {
                    QuickSetupStatusButton(
                        active = reliable == null,
                        onAllow = { reliable?.let(::fix) },
                    )
                }

                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
                    QuickSetupCard(
                        title = stringResource(R.string.perm_unused),
                        desc = stringResource(R.string.perm_unused_why),
                    ) {
                        QuickSetupStatusButton(
                            active = Need.UNUSED !in needs,
                            onAllow = { fix(Need.UNUSED) },
                        )
                    }
                }

                QuickSetupCard(
                    title = stringResource(R.string.perm_install_apps),
                    desc = stringResource(R.string.perm_install_apps_why),
                ) {
                    QuickSetupStatusButton(
                        active = canInstall,
                        onAllow = { fix(Need.INSTALL_APPS) },
                    )
                }

                if (android.os.Build.VERSION.SDK_INT >= 29) {
                    QuickSetupCard(
                        title = stringResource(R.string.perm_wallpaper),
                        desc = stringResource(R.string.perm_wallpaper_why),
                    ) {
                        QuickSetupStatusButton(
                            active = wallpaperOn,
                            onAllow = grantWallpaper,
                        )
                    }
                }

                QuickSetupCard(
                    title = stringResource(R.string.quick_setup_live_title),
                    desc = stringResource(R.string.quick_setup_live_desc),
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TavernFilterPill(
                            label = stringResource(R.string.quick_setup_off),
                            selected = !liveOn,
                            onClick = {
                                liveOn = false
                                LiveUpdateAlert.setEnabled(context, false)
                            },
                        )
                        TavernFilterPill(
                            label = stringResource(R.string.quick_setup_on),
                            selected = liveOn,
                            onClick = {
                                liveOn = true
                                LiveUpdateAlert.setEnabled(context, true)
                            },
                        )
                    }
                }

                QuickSetupCard(
                    title = stringResource(R.string.quick_setup_idle_title),
                    desc = stringResource(R.string.quick_setup_idle_desc),
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        TavernFilterPill(
                            label = stringResource(R.string.quick_setup_off),
                            selected = !idleOn,
                            onClick = {
                                idleOn = false
                                IdleAlert.setEnabled(context, false)
                            },
                        )
                        listOf(1, 2, 3).forEach { h ->
                            TavernFilterPill(
                                label = "$h h",
                                selected = idleOn && idleHours == h,
                                onClick = {
                                    idleOn = true
                                    idleHours = h
                                    IdleAlert.setEnabled(context, true)
                                    IdleAlert.setHours(context, h)
                                },
                            )
                        }
                    }
                }

                QuickSetupCard(
                    title = stringResource(R.string.quick_setup_clip_title),
                    desc = stringResource(R.string.quick_setup_clip_desc),
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TavernFilterPill(
                            label = stringResource(R.string.quick_setup_off),
                            selected = !autoClipOn,
                            onClick = {
                                autoClipOn = false
                                ClipboardAutoSync.setEnabled(context, false)
                            },
                        )
                        TavernFilterPill(
                            label = stringResource(R.string.quick_setup_on),
                            selected = autoClipOn,
                            onClick = {
                                autoClipOn = true
                                ClipboardAutoSync.setEnabled(context, true)
                            },
                        )
                    }
                }
            }

            Clash3DButton(
                onClick = {
                    QuickSetupPrefs.setDone(context)
                    onDone()
                },
                style = ClashButtonStyle.GREEN,
                modifier = Modifier.fillMaxWidth(),
            ) {
                ClashOutlinedText(
                    text = stringResource(R.string.quick_setup_continue),
                    fontSize = 15.sp,
                    color = Color.White,
                    strokeWidth = 4.5f,
                )
            }
        }
    }
}

@Composable
private fun QuickSetupCard(
    title: String,
    desc: String,
    action: @Composable () -> Unit,
) {
    val pal = LocalChiefPalette.current
    TavernStoneCard(contentPadding = PaddingValues(14.dp)) {
        ClashOutlinedText(
            text = title,
            fontSize = 15.5.sp,
            color = pal.accentLight,
            strokeWidth = 4.2f,
            maxLines = 2,
        )
        Text(
            text = desc,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
            action()
        }
    }
}

@Composable
private fun QuickSetupStatusButton(active: Boolean, onAllow: () -> Unit) {
    val pal = LocalChiefPalette.current
    if (active) {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(10.dp))
                .background(pal.barTrackBg)
                .border(1.dp, TavernGreenLight.copy(alpha = 0.7f), RoundedCornerShape(10.dp))
                .padding(horizontal = 12.dp, vertical = 6.dp),
        ) {
            Text(
                text = stringResource(R.string.quick_setup_ready),
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = TavernGreenLight,
            )
        }
    } else {
        Clash3DButton(
            onClick = onAllow,
            style = ClashButtonStyle.GOLD,
            minHeight = 38.dp,
        ) {
            ClashOutlinedText(
                text = stringResource(R.string.quick_setup_allow),
                fontSize = 13.5.sp,
                color = Color.White,
                strokeWidth = 4f,
            )
        }
    }
}
