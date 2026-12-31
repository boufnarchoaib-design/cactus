package com.boufnar.cactus.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.dp
import com.boufnar.cactus.engine.TabGroup
import com.boufnar.cactus.engine.TabInfo
import com.boufnar.cactus.glass.Springs
import kotlin.math.abs
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** All tabs as the Tabs screen shows them, where groups keep their tabs together. */
internal fun tabOrder(tabs: List<TabInfo>, groups: List<TabGroup>): List<TabInfo> =
    tabItems(tabs, groups, groups.map { it.id }.toSet()).mapNotNull { it.tab }

/** The tab [step] places after [current], among those that are private too, or not. Null at the end of the row. */
internal fun tabBeside(tabs: List<TabInfo>, groups: List<TabGroup>, current: TabInfo, step: Int): TabInfo? {
    val row = tabOrder(tabs, groups).filter { it.isPrivate == current.isPrivate }
    val index = row.indexOfFirst { it.id == current.id }
    return if (index < 0) null else row.getOrNull(index + step)
}

/** 1 for the next tab, -1 for the one before and 0 to stay. [part] is how much of the width the finger moved. */
internal fun swipeStep(part: Float, fast: Boolean, velocity: Float): Int = when {
    // A quick swipe counts, unless the finger went back at the end
    fast -> if (part < 0 && velocity < 0) 1 else if (part > 0 && velocity > 0) -1 else 0
    part < -0.2f -> 1
    part > 0.2f -> -1
    else -> 0
}

/** Moves the page along with a finger that swipes over the bars. */
@Stable
class TabSwipe {
    /** How far the page is to the side, from -1 to 1. */
    var shift by mutableFloatStateOf(0f)
        private set
    private var part = 0f
    private var job: Job? = null

    internal fun move(delta: Float, hasTab: (Int) -> Boolean) {
        // Catches a page that is still on its way back
        job?.let {
            it.cancel()
            job = null
            part = shift
        }
        part = (part + delta).coerceIn(-1f, 1f)
        // Moves only a little when there is no tab on that side
        shift = if (hasTab(if (part < 0) 1 else -1)) part else part * 0.15f
    }

    internal suspend fun end(fast: Boolean, velocity: Float, hasTab: (Int) -> Boolean, onSwitch: (Int) -> Unit) {
        val step = swipeStep(part, fast, velocity).takeIf { it != 0 && hasTab(it) }
        val moving = Animatable(shift)
        if (step == null) {
            moving.animateTo(0f, Springs.calm()) { shift = value }
        } else {
            moving.animateTo(-step.toFloat(), tween(110)) { shift = value }
            onSwitch(step)
        }
    }

    internal fun run(block: Job) {
        job = block
    }

    /** The new tab has its own way in. */
    fun reset() {
        job?.cancel()
        shift = 0f
        part = 0f
    }
}

/** Swiping sideways goes to the tab beside this one. */
@Composable
fun Modifier.tabSwipe(
    swipe: TabSwipe, enabled: Boolean, onStart: () -> Unit, hasTab: (Int) -> Boolean, onSwitch: (Int) -> Unit
): Modifier {
    val scope = rememberCoroutineScope()
    val width = LocalWindowInfo.current.containerSize.width.coerceAtLeast(1)
    val fast = with(LocalDensity.current) { 500.dp.toPx() }
    return draggable(
        state = rememberDraggableState { swipe.move(it / width, hasTab) },
        orientation = Orientation.Horizontal,
        enabled = enabled,
        onDragStarted = { onStart() },
        onDragStopped = { velocity ->
            swipe.run(scope.launch { swipe.end(abs(velocity) > fast, velocity, hasTab, onSwitch) })
        }
    )
}
