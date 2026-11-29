package com.snkb.chieftimer.ui

import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.foundation.Indication
import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DelegatingNode
import androidx.compose.ui.node.currentValueOf
import kotlinx.coroutines.launch

/**
 * Centralized haptic feedback for controls, following the device's own touch feedback setting.
 *  - finished tap on button, chip, or row: crisp clock tick
 *  - switch or checkbox: toggle-on / toggle-off on Android 14+, clock tick on older phones
 *  - slider stop: light segment tick
 */
internal object Haptics {
    private val modern get() = Build.VERSION.SDK_INT >= 34

    fun tap(view: View) {
        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
    }

    fun toggle(view: View, on: Boolean) {
        view.performHapticFeedback(
            when {
                !modern -> HapticFeedbackConstants.CLOCK_TICK
                on -> HapticFeedbackConstants.TOGGLE_ON
                else -> HapticFeedbackConstants.TOGGLE_OFF
            },
        )
    }

    fun step(view: View) {
        view.performHapticFeedback(
            if (modern) HapticFeedbackConstants.SEGMENT_FREQUENT_TICK else HapticFeedbackConstants.CLOCK_TICK,
        )
    }
}

/** Switches and checkboxes fire their own toggle haptics, so general tap haptics are suppressed inside them. */
internal val LocalTapHaptic = compositionLocalOf { true }

internal val LocalHapticView = compositionLocalOf<View?> { null }

private class HapticIndication(
    private val base: IndicationNodeFactory,
    private val view: View,
) : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode =
        HapticNode(interactionSource, view, base.create(interactionSource))

    override fun equals(other: Any?) = other is HapticIndication && other.base == base && other.view === view
    override fun hashCode() = 31 * base.hashCode() + view.hashCode()
}

private class HapticNode(
    private val source: InteractionSource,
    private val view: View,
    inner: DelegatableNode,
) : DelegatingNode(), CompositionLocalConsumerModifierNode {
    init {
        delegate(inner)
    }

    override fun onAttach() {
        coroutineScope.launch {
            source.interactions.collect { interaction ->
                if (interaction is PressInteraction.Release && currentValueOf(LocalTapHaptic)) {
                    Haptics.tap(view)
                }
            }
        }
    }
}

/** Provides tap haptics through [LocalIndication] for all standard clickable controls inside [content]. */
@Composable
internal fun ProvideAppHaptics(content: @Composable () -> Unit) {
    val view = androidx.compose.ui.platform.LocalView.current
    val base = LocalIndication.current
    val wrapped: Indication = remember(base, view) {
        if (base is IndicationNodeFactory) HapticIndication(base, view) else base
    }
    CompositionLocalProvider(
        LocalIndication provides wrapped,
        LocalHapticView provides view,
        content = content,
    )
}
