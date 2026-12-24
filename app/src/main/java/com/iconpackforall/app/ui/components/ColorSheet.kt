package com.iconpackforall.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.iconpackforall.app.engine.ColorHarmony
import com.iconpackforall.app.engine.CuratedPalettes
import com.iconpackforall.app.ui.theme.LocalPackShape

/** Bottom sheet frame used by every sheet in the app. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EnamelSheet(
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = state,
        modifier = modifier,
        shape = androidx.compose.foundation.shape.RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainer
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 20.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) { content() }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ColorSheet(title: String, initial: Int, onPick: (Int) -> Unit, onDismiss: () -> Unit) {
    val start = ColorHarmony.toHsl(initial)
    var hue by rememberSaveable { mutableFloatStateOf(start[0]) }
    var saturation by rememberSaveable { mutableFloatStateOf(start[1]) }
    var lightness by rememberSaveable { mutableFloatStateOf(start[2]) }
    var hex by rememberSaveable { mutableStateOf(ColorHarmony.toHex(initial).drop(1)) }
    val current = ColorHarmony.fromHsl(hue, saturation, lightness)

    fun set(h: Float = hue, s: Float = saturation, l: Float = lightness) {
        hue = h
        saturation = s
        lightness = l
        hex = ColorHarmony.toHex(ColorHarmony.fromHsl(h, s, l)).drop(1)
    }

    EnamelSheet(onDismiss) {
        Text(title, style = MaterialTheme.typography.titleLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(56.dp)
                    .clip(LocalPackShape.current)
                    .background(Color(current))
                    .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), LocalPackShape.current)
            )
            EnamelTextField(
                value = hex,
                onChange = { typed ->
                    hex = typed.removePrefix("#").filter { it.isLetterOrDigit() }.take(6).uppercase()
                    hex.takeIf { it.length == 6 }?.toIntOrNull(16)?.let { rgb ->
                        val hsl = ColorHarmony.toHsl(0xFF000000.toInt() or rgb)
                        hue = hsl[0]
                        saturation = hsl[1]
                        lightness = hsl[2]
                    }
                },
                label = "Hex code",
                leading = { Text("#", style = MaterialTheme.typography.titleMedium) },
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Characters,
                    autoCorrectEnabled = false,
                    imeAction = ImeAction.Done
                )
            )
        }

        GradientSlider(
            "Hue", hue, 0f..360f,
            List(7) { Color(ColorHarmony.fromHsl(it * 60f, 0.85f, 0.55f)) }
        ) { set(h = it) }
        GradientSlider(
            "Strength", saturation, 0f..1f,
            listOf(0f, 1f).map { Color(ColorHarmony.fromHsl(hue, it, lightness.coerceIn(0.25f, 0.75f))) }
        ) { set(s = it) }
        GradientSlider(
            "Brightness", lightness, 0f..1f,
            listOf(0f, 0.5f, 1f).map { Color(ColorHarmony.fromHsl(hue, saturation, it)) }
        ) { set(l = it) }

        FlowRow(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            CuratedPalettes.quickSwatches.forEach { swatch ->
                Box(
                    Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .clickable(role = Role.Button) {
                            val hsl = ColorHarmony.toHsl(swatch)
                            set(hsl[0], hsl[1], hsl[2])
                        }
                        .semantics { contentDescription = "Color ${ColorHarmony.toHex(swatch)}" },
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        Modifier
                            .size(36.dp)
                            .clip(LocalPackShape.current)
                            .background(Color(swatch))
                            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f), LocalPackShape.current)
                    )
                }
            }
        }
        SignalButton("Use this color", onClick = { onPick(current); onDismiss() }, modifier = Modifier.fillMaxWidth())
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun GradientSlider(
    title: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    colors: List<Color>,
    onChange: (Float) -> Unit
) {
    Column {
        Text(title, style = MaterialTheme.typography.labelMedium)
        Slider(
            value = value.coerceIn(range),
            onValueChange = onChange,
            valueRange = range,
            modifier = Modifier.semantics { contentDescription = title },
            track = {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(16.dp)
                        .clip(CircleShape)
                        .background(Brush.horizontalGradient(colors))
                        .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f), CircleShape)
                )
            }
        )
    }
}
