package com.boufnar.cactus.glass

import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring

/** The movements of the app. All are springs, so they can turn around halfway without a jump. */
object Springs {
    /** For panels that appear, with a small bounce. */
    fun <T> lively(): FiniteAnimationSpec<T> = spring(dampingRatio = 0.72f, stiffness = 420f)

    /** For large areas, without a bounce. */
    fun <T> calm(): FiniteAnimationSpec<T> =
        spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow)
}
