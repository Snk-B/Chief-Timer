package com.snkb.chieftimer.ui

import android.content.Context
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.snkb.chieftimer.R
import com.snkb.chieftimer.ui.theme.TavernGold

/** Stores each account's chosen profile avatar (asset filename in `assets/avatars/`) and optional background color. */
object AccountAvatarStore {
    private const val PREFS = "account_avatars"
    private val cache = LruCache<String, ImageBitmap>(24)

    var version by mutableIntStateOf(0)
        private set

    val AVATARS: List<String> = listOf(
        "barb.webp", "archer.webp", "bk.webp", "aq.webp",
        "drag.webp", "edrag.webp", "superdrag.webp", "pekka.webp",
        "wizard.webp", "witch.webp", "valkyrie.webp", "golem.webp",
        "titan.webp", "duke.webp", "skeleton.webp",
        "barb_set1.webp", "barb_set2.webp", "barb_set3.webp", "barb_set4.webp", "barb_set5.webp",
    )

    val COLORS: List<Int> = listOf(
        0x00000000, // default/auto
        0xFF2B4C7E.toInt(),
        0xFF7B2D26.toInt(),
        0xFF2E6F40.toInt(),
        0xFF6B3FA0.toInt(),
        0xFFB87314.toInt(),
        0xFF1F6E78.toInt(),
        0xFF3E3A36.toInt(),
    )

    private fun prefs(c: Context) = c.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun getFile(c: Context, tag: String): String? = prefs(c).getString("file_$tag", null)?.takeIf { it in AVATARS }

    fun getColor(c: Context, tag: String): Int = prefs(c).getInt("color_$tag", 0)

    fun set(c: Context, tag: String, file: String?, color: Int) {
        val e = prefs(c).edit()
        if (file == null) e.remove("file_$tag") else e.putString("file_$tag", file)
        if (color == 0) e.remove("color_$tag") else e.putInt("color_$tag", color)
        e.apply()
        version++
    }

    fun cached(file: String): ImageBitmap? = cache.get(file)

    fun trim() {
        cache.evictAll()
    }

    fun loadBitmap(c: Context, file: String, targetPx: Int = 192): ImageBitmap? {
        cache.get(file)?.let { return it }
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            c.assets.open("avatars/$file").use { BitmapFactory.decodeStream(it, null, bounds) }
            var sample = 1
            if (bounds.outWidth > 0 && bounds.outHeight > 0 && targetPx > 0) {
                val maxDim = maxOf(bounds.outWidth, bounds.outHeight)
                while (maxDim / (sample * 2) >= targetPx) sample *= 2
            }
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            c.assets.open("avatars/$file").use { BitmapFactory.decodeStream(it, null, opts) }?.asImageBitmap()
        }.getOrNull()?.also { cache.put(file, it) }
    }
}

@Composable
internal fun AccountAvatarBadge(
    tag: String?,
    size: Dp,
    fallback: ImageBitmap? = null,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val v = AccountAvatarStore.version
    val file = remember(tag, v) { tag?.let { AccountAvatarStore.getFile(context, it) } }
    val bgInt = remember(tag, v) { tag?.let { AccountAvatarStore.getColor(context, it) } ?: 0 }
    val bmpState = androidx.compose.runtime.produceState<ImageBitmap?>(
        initialValue = file?.let { AccountAvatarStore.cached(it) },
        file,
    ) {
        if (file != null && value == null) {
            value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                AccountAvatarStore.loadBitmap(context, file)
            }
        }
    }
    val bmp = bmpState.value
    val bgColor = if (bgInt != 0) Color(bgInt) else MaterialTheme.colorScheme.surfaceContainerHighest

    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(bgColor),
        contentAlignment = Alignment.Center,
    ) {
        when {
            bmp != null -> Image(
                bitmap = bmp,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                filterQuality = FilterQuality.High,
                modifier = Modifier.size(size),
            )
            fallback != null -> Image(
                bitmap = fallback,
                contentDescription = null,
                filterQuality = FilterQuality.High,
                modifier = Modifier.size(size * 0.84f),
            )
        }
    }
}

@Composable
internal fun AccountAvatarPickerDialog(
    tag: String,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    var selectedFile by remember(tag) { mutableStateOf(AccountAvatarStore.getFile(context, tag)) }
    var selectedColor by remember(tag) { mutableIntStateOf(AccountAvatarStore.getColor(context, tag)) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.account_avatar_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AccountAvatarStore.COLORS.forEach { argb ->
                        val isSel = selectedColor == argb
                        val fill = if (argb == 0) MaterialTheme.colorScheme.surfaceContainerHighest else Color(argb)
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(fill)
                                .border(
                                    width = if (isSel) 2.5.dp else 1.dp,
                                    color = if (isSel) TavernGold else MaterialTheme.colorScheme.outlineVariant,
                                    shape = CircleShape,
                                )
                                .clickable { selectedColor = argb },
                        )
                    }
                }
                LazyVerticalGrid(
                    columns = GridCells.Fixed(4),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth().heightIn(max = 280.dp),
                ) {
                    items(AccountAvatarStore.AVATARS) { file ->
                        val bmp by androidx.compose.runtime.produceState<ImageBitmap?>(
                            initialValue = AccountAvatarStore.cached(file),
                            file,
                        ) {
                            if (value == null) {
                                value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                    AccountAvatarStore.loadBitmap(context, file)
                                }
                            }
                        }
                        val isSel = selectedFile == file
                        val bg = if (selectedColor != 0) Color(selectedColor) else MaterialTheme.colorScheme.surfaceContainerHighest
                        Box(
                            modifier = Modifier
                                .size(56.dp)
                                .clip(CircleShape)
                                .background(bg)
                                .border(
                                    width = if (isSel) 2.5.dp else 1.dp,
                                    color = if (isSel) TavernGold else Color.Transparent,
                                    shape = CircleShape,
                                )
                                .clickable { selectedFile = file },
                            contentAlignment = Alignment.Center,
                        ) {
                            bmp?.let { img ->
                                Image(
                                    bitmap = img,
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    filterQuality = FilterQuality.High,
                                    modifier = Modifier.size(56.dp),
                                )
                            }
                        }
                    }
                }
            }
        },
        dismissButton = {
            TextButton(onClick = {
                AccountAvatarStore.set(context, tag, null, 0)
                onDismiss()
            }) {
                Text(stringResource(R.string.account_avatar_default))
            }
        },
        confirmButton = {
            TextButton(onClick = {
                AccountAvatarStore.set(context, tag, selectedFile, selectedColor)
                onDismiss()
            }) {
                Text(stringResource(R.string.action_save))
            }
        },
    )
}
