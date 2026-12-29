package com.boufnar.cactus.ui

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Hides the toolbar while the page scrolls down and shows it again on the way up. */
@Stable
class ToolbarScroll(private val threshold: Float) {
    var hidden by mutableStateOf(false)
        private set
    private var travelled = 0f

    fun onScroll(y: Int, oldY: Int) {
        val delta = y - oldY
        // A change of direction starts counting again
        travelled = if (delta > 0 == travelled > 0) travelled + delta else delta.toFloat()
        when {
            y <= 0 || travelled < -threshold -> hidden = false
            travelled > threshold -> hidden = true
        }
    }

    fun show() {
        hidden = false
        travelled = 0f
    }
}
