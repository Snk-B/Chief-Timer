package com.snkb.chieftimer.widget

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.snkb.chieftimer.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

@Composable
fun rememberWallpaperGrant(onChanged: () -> Unit): () -> Unit {
    val context = LocalContext.current
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { onChanged() }
    return {
        if (Build.VERSION.SDK_INT >= 33) {
            val pkg = Uri.parse("package:${context.packageName}")
            val first = Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, pkg).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (runCatching { context.startActivity(first) }.isFailure) {
                runCatching {
                    context.startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }
            }
        } else if (Build.VERSION.SDK_INT >= 29) {
            ask.launch(Manifest.permission.READ_EXTERNAL_STORAGE)
        }
    }
}

@Composable
fun WallpaperAccessButtons(onChanged: () -> Unit) {
    val context = LocalContext.current
    val grant = rememberWallpaperGrant(onChanged)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = grant) { Text(stringResource(R.string.perm_grant)) }
        TextButton(onClick = { WidgetGlass.setSkipped(context, true); onChanged() }) {
            Text(stringResource(R.string.perm_skip))
        }
    }
}

@Composable
fun WallpaperAccessBlock(onChanged: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.perm_wallpaper), style = MaterialTheme.typography.titleSmall)
        Text(stringResource(R.string.perm_wallpaper_why), style = MaterialTheme.typography.bodySmall)
        WallpaperAccessButtons(onChanged)
    }
}

@Composable
fun GlassSetup(appWidgetId: Int, theme: String?) {
    if (!WidgetGlass.isGlass(theme)) return
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(lifecycle) { lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) { tick++ } }
    var placing by remember { mutableStateOf(false) }
    var busyPicking by remember { mutableStateOf(false) }
    val pickImage = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            busyPicking = true
            scope.launch {
                withContext(Dispatchers.IO) { WidgetGlass.saveCustomWallpaper(context, uri) }
                busyPicking = false
                tick++
            }
        }
    }
    val blurEnabled = remember(tick) { WidgetGlass.useWallpaperBlur(context) }
    val granted = remember(tick) { WidgetGlass.hasAccess(context) }
    val skipped = remember(tick) { WidgetGlass.skipped(context) }
    val hasCustom = remember(tick) { WidgetGlass.hasCustomWallpaper(context) }
    val live by produceState(initialValue = false, tick, blurEnabled, granted, hasCustom) {
        value = withContext(Dispatchers.IO) {
            if (!blurEnabled || hasCustom) false else WidgetGlass.isLive(context)
        }
    }
    val grant = rememberWallpaperGrant { tick++ }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(stringResource(R.string.glass_blur_crop_title), style = MaterialTheme.typography.titleSmall)
                Text(stringResource(R.string.glass_blur_crop_desc), style = MaterialTheme.typography.bodySmall)
            }
            Switch(
                checked = blurEnabled,
                onCheckedChange = {
                    WidgetGlass.setUseWallpaperBlur(context, it)
                    tick++
                },
            )
        }
        if (blurEnabled) when {
            hasCustom -> {
                if (appWidgetId > 0) {
                    OutlinedButton(onClick = { placing = true }, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.glass_place_button))
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = { pickImage.launch("image/*") },
                        enabled = !busyPicking,
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(stringResource(R.string.glass_pick_change))
                    }
                    TextButton(
                        onClick = { WidgetGlass.clearCustomWallpaper(context); tick++ },
                        enabled = !busyPicking,
                    ) {
                        Text(stringResource(R.string.glass_pick_clear))
                    }
                }
            }
            !granted && !skipped -> {
                WallpaperAccessBlock { tick++ }
                OutlinedButton(
                    onClick = { pickImage.launch("image/*") },
                    enabled = !busyPicking,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(stringResource(R.string.glass_pick_button))
                }
            }
            !granted -> {
                OutlinedButton(onClick = grant, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.perm_wallpaper))
                }
                OutlinedButton(
                    onClick = { pickImage.launch("image/*") },
                    enabled = !busyPicking,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(stringResource(R.string.glass_pick_button))
                }
            }
            live -> {
                Text(stringResource(R.string.glass_live_note), style = MaterialTheme.typography.bodySmall)
                OutlinedButton(
                    onClick = { pickImage.launch("image/*") },
                    enabled = !busyPicking,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(stringResource(R.string.glass_pick_button))
                }
            }
            else -> {
                if (appWidgetId > 0) {
                    OutlinedButton(onClick = { placing = true }, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.glass_place_button))
                    }
                }
                TextButton(
                    onClick = { pickImage.launch("image/*") },
                    enabled = !busyPicking,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(stringResource(R.string.glass_pick_button))
                }
            }
        }
    }
    if (placing) GlassPlaceDialog(appWidgetId) { placing = false }
}

@Composable
private fun GlassPlaceDialog(appWidgetId: Int, onClose: () -> Unit) {
    val context = LocalContext.current
    val dm = context.resources.displayMetrics
    val sW = dm.widthPixels.toFloat()
    val sH = dm.heightPixels.toFloat()
    val (wDp, hDp) = remember { WidgetGlass.sizeDp(context, appWidgetId) }
    val fw = (wDp * dm.density / sW).coerceIn(0.05f, 1f)
    val fh = (hDp * dm.density / sH).coerceIn(0.03f, 1f)
    val start = remember { WidgetGlass.place(context, appWidgetId) ?: (((1f - fw) / 2f) to ((1f - fh) / 2f)) }
    var fx by remember { mutableFloatStateOf(start.first) }
    var fy by remember { mutableFloatStateOf(start.second) }
    val wallpaper by produceState<ImageBitmap?>(null) {
        value = withContext(Dispatchers.IO) { WidgetGlass.wallpaper(context)?.asImageBitmap() }
    }
    val wp = wallpaper
    val wide = wp != null && WidgetGlass.isWide(context, wp.width, wp.height)
    val cover = if (wp != null) maxOf(sW / wp.width, sH / wp.height) else 1f
    val bw = if (wp != null) (wDp * dm.density / (wp.width * cover)).coerceIn(0.03f, 1f) else 0.3f
    val bh = if (wp != null) (hDp * dm.density / (wp.height * cover)).coerceIn(0.03f, 1f) else 0.3f
    var wall by remember { mutableStateOf(WidgetGlass.placeWall(context, appWidgetId)) }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(R.string.glass_place_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.glass_place_hint), style = MaterialTheme.typography.bodySmall)
                val density = LocalDensity.current
                if (wide && wp != null) {
                    val ratio = wp.width.toFloat() / wp.height
                    BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        val boxH = 380.dp
                        val boxW = minOf(maxWidth, boxH * ratio)
                        val pxW = with(density) { boxW.toPx() }
                        val pxH = pxW / ratio
                        val pos = wall ?: (((1f - bw) / 2f) to ((1f - bh) / 2f))
                        Box(
                            Modifier
                                .size(boxW, boxW / ratio)
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color.DarkGray)
                                .pointerInput(Unit) {
                                    detectDragGestures { change, drag ->
                                        change.consume()
                                        val cur = wall ?: (((1f - bw) / 2f) to ((1f - bh) / 2f))
                                        wall = (cur.first + drag.x / pxW).coerceIn(0f, 1f - bw) to
                                            (cur.second + drag.y / pxH).coerceIn(0f, 1f - bh)
                                    }
                                },
                        ) {
                            Image(wp, contentDescription = null, contentScale = ContentScale.FillBounds, modifier = Modifier.fillMaxSize())
                            Box(
                                Modifier
                                    .offset { IntOffset((pos.first * pxW).roundToInt(), (pos.second * pxH).roundToInt()) }
                                    .size(with(density) { (bw * pxW).toDp() }, with(density) { (bh * pxH).toDp() })
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(Color.White.copy(alpha = 0.22f))
                                    .border(2.dp, Color.White, RoundedCornerShape(6.dp)),
                            )
                        }
                    }
                } else {
                    BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        val boxH = 380.dp
                        val boxW = minOf(maxWidth, boxH * (sW / sH))
                        val pxW = with(density) { boxW.toPx() }
                        val pxH = with(density) { (boxW * (sH / sW)).toPx() }
                        Box(
                            Modifier
                                .size(boxW, boxW * (sH / sW))
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color.DarkGray)
                                .pointerInput(Unit) {
                                    detectDragGestures { change, drag ->
                                        change.consume()
                                        fx = (fx + drag.x / pxW).coerceIn(0f, 1f - fw)
                                        fy = (fy + drag.y / pxH).coerceIn(0f, 1f - fh)
                                    }
                                },
                        ) {
                            wallpaper?.let {
                                Image(it, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                            }
                            Box(
                                Modifier
                                    .offset { IntOffset((fx * pxW).roundToInt(), (fy * pxH).roundToInt()) }
                                    .size(with(density) { (fw * pxW).toDp() }, with(density) { (fh * pxH).toDp() })
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(Color.White.copy(alpha = 0.22f))
                                    .border(2.dp, Color.White, RoundedCornerShape(6.dp)),
                            )
                        }
                    }
                }
                if (wallpaper == null) {
                    Text(stringResource(R.string.glass_no_wallpaper), style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    if (wide) {
                        val w = wall ?: (((1f - bw) / 2f) to ((1f - bh) / 2f))
                        WidgetGlass.setPlaceWall(context, appWidgetId, w.first, w.second)
                    } else {
                        WidgetGlass.setPlace(context, appWidgetId, fx, fy)
                    }
                    onClose()
                },
            ) {
                Text(stringResource(R.string.glass_place_done))
            }
        },
    )
}
