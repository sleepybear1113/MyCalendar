package cn.sleepystar.mycalendar.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
internal fun HexColorField(label: String, value: String, onChanged: (String) -> Unit) {
    var draft by remember(value) { mutableStateOf(value) }
    val isValid = draft.toColorIntOrNull() != null
    LaunchedEffect(value) {
        draft = value
    }
    OutlinedTextField(
        value = draft,
        onValueChange = { input ->
            draft = input
            if (input.toColorIntOrNull() != null) onChanged(input)
        },
        modifier = Modifier.fillMaxWidth(),
        label = { Text(label) },
        isError = !isValid,
        supportingText = {
            if (!isValid) Text("请输入 #AARRGGBB 格式，例如 #FF6750A4")
        },
        singleLine = true,
    )
}

@Composable
internal fun ColorPalettePicker(
    label: String,
    selectedColor: Int,
    onSelected: (Int) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    var red by remember(selectedColor) { mutableStateOf(android.graphics.Color.red(selectedColor).toFloat()) }
    var green by remember(selectedColor) { mutableStateOf(android.graphics.Color.green(selectedColor).toFloat()) }
    var blue by remember(selectedColor) { mutableStateOf(android.graphics.Color.blue(selectedColor).toFloat()) }
    var opacity by remember(selectedColor) { mutableStateOf(android.graphics.Color.alpha(selectedColor) / 255f) }
    fun publish() = onSelected(android.graphics.Color.argb((opacity * 255).toInt(), red.toInt(), green.toInt(), blue.toInt()))
    val palette = listOf(
        0xFF6750A4.toInt(), 0xFF1D4ED8.toInt(), 0xFF0F766E.toInt(), 0xFFB45309.toInt(),
        0xFFBE123C.toInt(), 0xFF7C3AED.toInt(), 0xFFF2ECFB.toInt(), 0xFFE6F4EA.toInt(),
        0xFFE6DFFF.toInt(), 0xFFD7E3FF.toInt(),
    )
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .width(30.dp)
                    .height(30.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color(selectedColor))
                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(6.dp)),
            )
            Text(text = label, modifier = Modifier.weight(1f).padding(start = 8.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            TextButton(onClick = { expanded = !expanded }) { Text(if (expanded) "收起" else "颜色选择器") }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            palette.take(5).forEach { colorInt ->
                ColorSwatch(colorInt = colorInt, selected = selectedColor == colorInt, onSelected = onSelected)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            palette.drop(5).forEach { colorInt ->
                ColorSwatch(colorInt = colorInt, selected = selectedColor == colorInt, onSelected = onSelected)
            }
        }
        if (expanded) {
            ColorChannelSlider(label = "红", value = red, onValueChange = { red = it; publish() })
            ColorChannelSlider(label = "绿", value = green, onValueChange = { green = it; publish() })
            ColorChannelSlider(label = "蓝", value = blue, onValueChange = { blue = it; publish() })
            Text("不透明度：${(opacity * 100).toInt()}%", style = MaterialTheme.typography.bodySmall)
            androidx.compose.material3.Slider(value = opacity, onValueChange = { opacity = it; publish() }, valueRange = 0f..1f)
        }
    }
}

@Composable
internal fun ColorChannelSlider(label: String, value: Float, onValueChange: (Float) -> Unit) {
    Text("$label：${value.toInt()}", style = MaterialTheme.typography.bodySmall)
    androidx.compose.material3.Slider(value = value, onValueChange = onValueChange, valueRange = 0f..255f)
}

@Composable
internal fun ColorSwatch(
    colorInt: Int,
    selected: Boolean,
    onSelected: (Int) -> Unit,
) {
    Box(
        modifier = Modifier
            .width(48.dp)
            .height(48.dp)
            .semantics { contentDescription = "颜色 ${colorInt.toHex()}" }
            .selectable(selected = selected, role = Role.RadioButton, onClick = { onSelected(colorInt) })
            .padding(8.dp)
            .clip(androidx.compose.foundation.shape.CircleShape)
            .background(Color(colorInt))
            .border(
                width = if (selected) 2.dp else 1.dp,
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                shape = androidx.compose.foundation.shape.CircleShape,
            )
        , contentAlignment = Alignment.Center,
    ) {
        if (selected) Text("✓", color = if (Color(colorInt).luminance() > 0.45f) Color.Black else Color.White)
    }
}
