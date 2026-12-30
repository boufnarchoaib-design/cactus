package com.boufnar.cactus.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.boufnar.cactus.R

/** The green of Cactus, as the picker shows it. */
val DEFAULT_ACCENT = Color(0xFF2EAD5B)

private val presets = listOf(
    R.string.color_green to DEFAULT_ACCENT,
    R.string.color_teal to Color(0xFF0FA3A3),
    R.string.color_blue to Color(0xFF3B82F6),
    R.string.color_violet to Color(0xFF9B5DE5),
    R.string.color_pink to Color(0xFFEC4899),
    R.string.color_red to Color(0xFFE5484D),
    R.string.color_orange to Color(0xFFF08C00),
    R.string.color_gray to Color(0xFF7A7A7A)
)

/** Hue in degrees, and the others from 0 to 1. Kept apart, because black and white have no hue. */
private data class Hsv(val hue: Float, val saturation: Float, val value: Float) {
    val color: Color get() = Color.hsv(hue, saturation, value)

    companion object {
        fun of(color: Color): Hsv {
            val parts = FloatArray(3)
            android.graphics.Color.colorToHSV(color.toArgb(), parts)
            return Hsv(parts[0].coerceIn(0f, 360f), parts[1], parts[2])
        }
    }
}

private fun hexOf(color: Color) = "%06X".format(color.toArgb() and 0xFFFFFF)

/** Chooses the accent of the app. Answers null for the green of Cactus. */
@Composable
fun ColorPicker(accent: Int?, onSave: (Int?) -> Unit, onClose: () -> Unit) {
    var hsv by remember { mutableStateOf(Hsv.of(accent?.let(::Color) ?: DEFAULT_ACCENT)) }
    var hex by remember { mutableStateOf(hexOf(hsv.color)) }
    fun choose(new: Hsv) {
        hsv = new
        hex = hexOf(new.color)
    }
    val chosen = hsv.color
    val result = chosen.toArgb().takeIf { it != DEFAULT_ACCENT.toArgb() }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(R.string.accent)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                FlowRow(
                    Modifier.fillMaxWidth().selectableGroup(), maxItemsInEachRow = 4,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    presets.forEach { (name, color) ->
                        val text = stringResource(name)
                        val selected = chosen.toArgb() == color.toArgb()
                        Box(
                            Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .selectable(selected, role = Role.RadioButton) { choose(Hsv.of(color)) }
                                .semantics { contentDescription = text }
                                .then(if (selected) Modifier.border(2.dp, MaterialTheme.colorScheme.onSurface, CircleShape) else Modifier)
                                .padding(6.dp)
                                .background(color, CircleShape)
                        )
                    }
                }
                ShadeArea(hsv, ::choose)
                HueBar(hsv, ::choose)
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = hex,
                        onValueChange = { typed ->
                            hex = typed.removePrefix("#").filter { it.isDigit() || it.uppercaseChar() in 'A'..'F' }.take(6).uppercase()
                            if (hex.length == 6) hsv = Hsv.of(Color(hex.toInt(16) or (0xFF shl 24)))
                        },
                        modifier = Modifier.weight(1f),
                        label = { Text(stringResource(R.string.color_code)) },
                        prefix = { Text("#") },
                        isError = hex.length != 6,
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(KeyboardCapitalization.Characters, false, KeyboardType.Ascii)
                    )
                    // Cactus makes some colors lighter or darker, so this shows what it will really look like
                    CactusTheme(result) { Switch(true, onCheckedChange = null) }
                }
            }
        },
        confirmButton = {
            TextButton({ onSave(result) }, enabled = hex.length == 6) { Text(stringResource(R.string.save)) }
        },
        dismissButton = { TextButton(onClose) { Text(stringResource(R.string.cancel)) } }
    )
}

/** Stronger colors to the right, darker ones at the bottom. */
@Composable
private fun ShadeArea(hsv: Hsv, onChange: (Hsv) -> Unit) {
    val name = stringResource(R.string.color_shade)
    val current by rememberUpdatedState(hsv)
    Box(
        Modifier
            .fillMaxWidth()
            .height(150.dp)
            .semantics { contentDescription = name }
            .touchPosition { x, y -> onChange(current.copy(saturation = x, value = 1f - y)) }
            .clip(RoundedCornerShape(18.dp))
            .drawBehind {
                drawRect(Brush.horizontalGradient(listOf(Color.White, Color.hsv(hsv.hue, 1f, 1f))))
                drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black)))
                val edge = 13.dp.toPx()
                knob(
                    hsv.color,
                    Offset(
                        (hsv.saturation * size.width).coerceIn(edge, size.width - edge),
                        ((1f - hsv.value) * size.height).coerceIn(edge, size.height - edge)
                    )
                )
            }
    )
}

private val rainbow = List(7) { Color.hsv(it * 60f, 1f, 1f) }

@Composable
private fun HueBar(hsv: Hsv, onChange: (Hsv) -> Unit) {
    val name = stringResource(R.string.color_hue)
    val current by rememberUpdatedState(hsv)
    Box(
        Modifier
            .fillMaxWidth()
            .height(40.dp)
            .semantics {
                contentDescription = name
                progressBarRangeInfo = ProgressBarRangeInfo(hsv.hue, 0f..360f)
                setProgress {
                    onChange(current.copy(hue = it.coerceIn(0f, 360f)))
                    true
                }
            }
            .touchPosition { x, _ -> onChange(current.copy(hue = x * 360f)) }
            .padding(vertical = 6.dp)
            .clip(CircleShape)
            .drawBehind {
                drawRect(Brush.horizontalGradient(rainbow))
                val edge = 13.dp.toPx()
                knob(Color.hsv(hsv.hue, 1f, 1f), Offset((hsv.hue / 360f * size.width).coerceIn(edge, size.width - edge), size.height / 2))
            }
    )
}

private fun DrawScope.knob(color: Color, at: Offset) {
    drawCircle(Color.Black.copy(alpha = 0.3f), 12.5.dp.toPx(), at)
    drawCircle(color, 11.dp.toPx(), at)
    drawCircle(Color.White, 10.dp.toPx(), at, style = Stroke(3.dp.toPx()))
}

/** Follows the finger from the first touch, and gives its place from 0 to 1. The dialog doesn't scroll meanwhile. */
private fun Modifier.touchPosition(onMove: (Float, Float) -> Unit): Modifier = pointerInput(Unit) {
    fun tell(at: Offset) = onMove((at.x / size.width).coerceIn(0f, 1f), (at.y / size.height).coerceIn(0f, 1f))
    awaitEachGesture {
        val down = awaitFirstDown()
        down.consume()
        tell(down.position)
        drag(down.id) {
            it.consume()
            tell(it.position)
        }
    }
}
