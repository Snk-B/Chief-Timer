package com.snkb.chieftimer.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.snkb.chieftimer.R
import com.snkb.chieftimer.core.Decor
import com.snkb.chieftimer.widget.WinterVillageGate
import kotlinx.coroutines.delay

@Composable
fun rememberHeaderDecor(): Decor? {
    val context = LocalContext.current
    val enabled = WinterVillageGate.seasonalEnabled(context)
    val forcedWinter = WinterVillageGate.forcedWinter(context)
    val forcedDecor = WinterVillageGate.forcedDecor(context)
    var decor by remember(enabled, forcedWinter, forcedDecor) {
        mutableStateOf(WinterVillageGate.activeDecor(context))
    }
    LaunchedEffect(enabled, forcedWinter, forcedDecor) {
        decor = WinterVillageGate.activeDecor(context)
        while (true) {
            delay(60_000L)
            decor = WinterVillageGate.activeDecor(context)
        }
    }
    return decor
}

/** Wraps the Home header title and places any active seasonal hat/decor cleanly over it. */
@Composable
fun HeaderWithSeasonDecor(
    showDecor: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val decor = if (showDecor) rememberHeaderDecor() else null
    val reduced = isMotionReduced(LocalContext.current)
    Box(modifier) {
        content()
        if (decor != null) {
            SeasonDecorMark(decor, reduced)
        }
    }
}

@Composable
private fun BoxScope.SeasonDecorMark(decor: Decor, reduced: Boolean) {
    when (decor) {
        Decor.SANTA_HAT -> Image(
            painter = painterResource(R.drawable.santa_hat),
            contentDescription = null,
            modifier = Modifier
                .align(Alignment.TopStart)
                .offset(x = (-10).dp, y = (-6).dp)
                .size(22.dp, 18.dp)
                .graphicsLayer { rotationZ = -6f },
        )
        Decor.WITCH_HAT -> Image(
            painter = painterResource(R.drawable.witch_hat),
            contentDescription = null,
            modifier = Modifier
                .align(Alignment.TopStart)
                .offset(x = (-7).dp, y = (-14).dp)
                .size(28.dp, 23.dp)
                .graphicsLayer { rotationZ = -10f },
        )
        Decor.PARTY_HAT -> Image(
            painter = painterResource(R.drawable.decor_party_hat),
            contentDescription = null,
            modifier = Modifier
                .align(Alignment.TopStart)
                .offset(x = (-4).dp, y = (-16).dp)
                .size(20.dp, 23.dp)
                .graphicsLayer { rotationZ = -12f },
        )
        Decor.DIYA -> Image(
            painter = painterResource(R.drawable.decor_diya),
            contentDescription = null,
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .offset(x = 26.dp, y = 1.dp)
                .size(24.dp, 22.dp),
        )
        Decor.LANTERN -> {
            val sway = if (reduced) 0f else {
                val t = rememberInfiniteTransition(label = "lantern")
                val v by t.animateFloat(
                    initialValue = -6f,
                    targetValue = 6f,
                    animationSpec = infiniteRepeatable(tween(1800, easing = LinearEasing), RepeatMode.Reverse),
                    label = "sway",
                )
                v
            }
            Image(
                painter = painterResource(R.drawable.decor_lantern),
                contentDescription = null,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = 18.dp, y = (-8).dp)
                    .size(16.dp, 28.dp)
                    .graphicsLayer {
                        rotationZ = sway
                        transformOrigin = TransformOrigin(0.5f, 0f)
                    },
            )
        }
    }
}
