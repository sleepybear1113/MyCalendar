package cn.sleepystar.mycalendar.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import cn.sleepystar.mycalendar.data.model.EventChangeScope

internal fun EventChangeScope.label() = when (this) {
    EventChangeScope.THIS_OCCURRENCE -> "仅这一次"
    EventChangeScope.ALL -> "整个系列"
    EventChangeScope.THIS_AND_FOLLOWING -> "这次及以后"
}

@Composable
internal fun EventScopeDialog(title: String, onChoose: (EventChangeScope) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(onDismissRequest = onDismiss, title = { Text(title) }, text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("请选择影响范围。单次修改会保留为例外；修改整个系列时保留已有例外。")
            listOf(EventChangeScope.THIS_OCCURRENCE, EventChangeScope.THIS_AND_FOLLOWING, EventChangeScope.ALL).forEach {
                OutlinedButton(onClick = { onChoose(it) }, modifier = Modifier.fillMaxWidth()) { Text(it.label()) }
            }
        }
    }, confirmButton = {}, dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } })
}
