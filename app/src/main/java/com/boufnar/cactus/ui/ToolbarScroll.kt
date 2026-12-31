package com.boufnar.cactus.ui

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource

/** Hides the toolbar while the page scrolls down and shows it again on the way up. */
@Stable
class ToolbarScroll(private val threshold: Float) {
    var hidden by mutableStateOf(false)
        private set
    private var travelled = 0f

    /** For the lists of the app's own screens. Web pages report to [onScroll]. */
    val lists = object : NestedScrollConnection {
        override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
            // Pulling down at the top always brings the toolbar back, also when the list became too short to scroll
            if (available.y > 0) show() else move(-consumed.y)
            return Offset.Zero
        }
    }

    fun onScroll(y: Int, oldY: Int) {
        move((y - oldY).toFloat())
        if (y <= 0) hidden = false
    }

    private fun move(delta: Float) {
        // Sideways scrolling
        if (delta == 0f) return
        // A change of direction starts counting again
        travelled = if (delta > 0 == travelled > 0) travelled + delta else delta
        when {
            travelled < -threshold -> hidden = false
            travelled > threshold -> hidden = true
        }
    }

    fun show() {
        hidden = false
        travelled = 0f
    }
}
