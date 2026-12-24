package de.luca.dnd_fight_manager_kmp

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.net.URLDecoder
import java.net.URLEncoder

data class Counter(val name: String, val value: Int, val max: Int? = null, val refills: Boolean = false)

internal const val MAX_COUNTERS = 6
internal const val MAX_COUNTER_NAME_LENGTH = 16

internal fun countersToText(counters: List<Counter>): String = counters.joinToString(",") { c ->
    val encoded = URLEncoder.encode(c.name, Charsets.UTF_8)
    "$encoded:${c.value}:${c.max ?: ""}:${c.refills}"
}

internal fun countersFromText(text: String?): List<Counter> = text.orEmpty().split(",").mapNotNull { item ->
    val parts = item.split(":")
    if (parts.size < 4) return@mapNotNull null
    val name = runCatching { URLDecoder.decode(parts[0], Charsets.UTF_8) }.getOrNull()?.trim()?.take(MAX_COUNTER_NAME_LENGTH) ?: return@mapNotNull null
    if (name.isEmpty()) return@mapNotNull null
    val value = parts[1].toIntOrNull()?.coerceAtLeast(0) ?: return@mapNotNull null
    val max = parts[2].toIntOrNull()?.takeIf { it > 0 }
    val refills = parts[3] == "true" && max != null
    Counter(name, if (max != null) value.coerceAtMost(max) else value, max, refills)
}

internal class CounterDraft(
    name: String = "",
    max: Int? = null,
    refills: Boolean = false,
    val existingValue: Int? = null
) {
    val name: MutableState<TextFieldValue> = mutableStateOf(TextFieldValue(name))
    val max: MutableState<TextFieldValue> = mutableStateOf(TextFieldValue(max?.toString().orEmpty()))
    val refills: MutableState<Boolean> = mutableStateOf(refills)

    fun toCounter(): Counter? {
        val clean = name.value.text.trim().take(MAX_COUNTER_NAME_LENGTH)
        if (clean.isEmpty()) return null
        val maxVal = max.value.text.toIntOrNull()?.takeIf { it > 0 }
        val value = when {
            existingValue != null && maxVal != null -> existingValue.coerceIn(0, maxVal)
            existingValue != null -> existingValue.coerceAtLeast(0)
            maxVal != null -> maxVal
            else -> 0
        }
        return Counter(clean, value, maxVal, refills = refills.value && maxVal != null)
    }
}

@Composable
internal fun counterChip(counter: Counter, onChange: (Counter) -> Unit) {
    val bg = if (counter.value == 0) Color.Gray else Color(0xFF37474F)
    val valueText = if (counter.max != null) "${counter.value}/${counter.max}" else "${counter.value}"
    Row(
        Modifier
            .height(28.dp)
            .background(bg, RoundedCornerShape(5.dp)),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .size(24.dp, 28.dp)
                .clickable { onChange(counter.copy(value = (counter.value - 1).coerceAtLeast(0))) },
            contentAlignment = Alignment.Center
        ) {
            Text("−", color = Color.White)
        }
        Text(
            "${counter.name} $valueText",
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 2.dp)
        )
        Box(
            Modifier
                .size(24.dp, 28.dp)
                .clickable {
                    val next = counter.max?.let { (counter.value + 1).coerceAtMost(it) } ?: (counter.value + 1)
                    onChange(counter.copy(value = next))
                },
            contentAlignment = Alignment.Center
        ) {
            Text("+", color = Color.White)
        }
    }
}

@Composable
internal fun counterEditorSection(drafts: SnapshotStateList<CounterDraft>, onEnter: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Zähler", fontWeight = FontWeight.Bold, color = Color.Black)
        if (drafts.isNotEmpty()) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = 160.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                drafts.forEach { draft ->
                    val hasMax = draft.max.value.text.toIntOrNull()?.let { it > 0 } == true
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        textField(
                            value = draft.name.value,
                            onValueChange = { if (it.text.length <= MAX_COUNTER_NAME_LENGTH) draft.name.value = it },
                            label = "Name",
                            modifier = Modifier.weight(1f),
                            onEnter = onEnter
                        )
                        optionalNumberField(
                            value = draft.max.value,
                            onChange = {
                                draft.max.value = it
                                if (it.text.toIntOrNull()?.let { m -> m > 0 } != true) draft.refills.value = false
                            },
                            label = "Max.",
                            modifier = Modifier.width(68.dp),
                            onEnter = onEnter
                        )
                        Row(
                            Modifier.clickable(enabled = hasMax) { draft.refills.value = !draft.refills.value },
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = draft.refills.value && hasMax,
                                onCheckedChange = { draft.refills.value = it },
                                enabled = hasMax
                            )
                            Text("je Zug auffüllen", color = if (hasMax) Color.Black else Color.Gray)
                        }
                        IconButton(onClick = { drafts.remove(draft) }) {
                            Icon(Icons.Default.Delete, contentDescription = "Zähler entfernen")
                        }
                    }
                }
            }
        }
        if (drafts.size < MAX_COUNTERS) {
            smallButton("+ Zähler") { drafts.add(CounterDraft()) }
        }
    }
}
