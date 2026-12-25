package de.luca.dnd_fight_manager_kmp

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import de.luca.dnd_exchange.FightEvent
import de.luca.dnd_exchange.FightEventKind

internal fun FightEvent.describe(): String {
    val who = if (source != null) "$source → $fighter" else fighter.orEmpty()
    val hpText = hp?.let { "TP $it" + maxHp?.let { max -> "/$max" }.orEmpty() }
    val cause = text?.takeIf { it.isNotBlank() }?.let { " ($it)" }.orEmpty()
    return when (kind) {
        FightEventKind.DAMAGE -> {
            val after = if (hp == 0) "gefallen" else hpText
            "$who: ${listOfNotNull("${amount ?: 0} Schaden$cause", after).joinToString(", ")}"
        }
        FightEventKind.HEALING -> {
            "$who: ${listOfNotNull("${amount ?: 0} geheilt$cause", hpText).joinToString(", ")}"
        }
        FightEventKind.HP_SET -> "$who: ${hpText.orEmpty()}"
        FightEventKind.CONDITION_ADDED -> {
            val duration = when (amount) {
                null -> ""
                1 -> " (1 Zug)"
                else -> " ($amount Züge)"
            }
            "$who: ${text.orEmpty()}$duration"
        }
        FightEventKind.CONDITION_REMOVED -> "$who: nicht mehr ${text.orEmpty()}"
        FightEventKind.JOINED -> "${fighter.orEmpty()} kommt dazu"
        FightEventKind.LEFT -> "${fighter.orEmpty()} verlässt den Kampf"
        FightEventKind.NOTE -> "Notiz: ${text.orEmpty()}"
    }
}

internal fun List<FightEvent>.describeAction(): String {
    if (isEmpty()) return ""
    if (size == 1) return single().describe()
    val kind = first().kind
    if (all { it.kind == kind }) {
        if (kind == FightEventKind.LEFT) return "$size Kämpfer verlassen den Kampf"
        val what = when (kind) {
            FightEventKind.DAMAGE -> "${amountRange()} Schaden"
            FightEventKind.HEALING -> "${amountRange()} geheilt"
            FightEventKind.CONDITION_ADDED -> if (all { it.text == first().text }) {
                val duration = when (first().amount) {
                    null -> ""
                    1 -> " (1 Zug)"
                    else -> " (${first().amount} Züge)"
                }
                "${first().text.orEmpty()}$duration"
            } else null
            FightEventKind.CONDITION_REMOVED -> if (all { it.text == first().text }) "nicht mehr ${first().text.orEmpty()}" else null
            else -> null
        }
        if (what != null) {
            val source = firstNotNullOfOrNull { it.source }
            val who = if (source != null) "$source → $size Kämpfer" else "$size Kämpfer"
            return "$who: $what"
        }
    }
    return "$size Änderungen"
}

private fun List<FightEvent>.amountRange(): String {
    val min = minOf { it.amount ?: 0 }
    val max = maxOf { it.amount ?: 0 }
    return if (min == max) "$min" else "$min–$max"
}

fun showFightLogOverlay() = Overlay.showOverlay({
    var note by remember { mutableStateOf(TextFieldValue("")) }
    val noteFocus = remember { FocusRequester() }

    fun submit() {
        if (note.text.isBlank()) return
        FightLog.note(note.text)
        Overlay.closeOverlay()
    }

    combatOverlay("Verlauf") {
        // combatOverlay focuses itself in a LaunchedEffect that runs after its content
        LaunchedEffect(Unit) {
            withFrameNanos {}
            noteFocus.requestFocus()
        }

        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            textField(
                value = note,
                onValueChange = { if (it.text.length <= 200) note = it },
                label = "Notiz zu Runde ${FightLog.round}",
                modifier = Modifier.weight(1f).focusRequester(noteFocus),
                onEnter = ::submit
            )
            Button(
                onClick = ::submit,
                enabled = note.text.isNotBlank(),
                colors = ButtonDefaults.buttonColors(
                    contentColor = Color.White,
                    disabledContentColor = Color.DarkGray
                )
            ) {
                Text("Hinzufügen")
            }
        }

        val undoableEvents = FightLog.undoableEvents
        if (undoableEvents.isNotEmpty()) {
            OutlinedButton(
                onClick = { undoWithNotice() },
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = Color.White,
                    contentColor = Color.Black
                )
            ) {
                Text(
                    "Rückgängig: ${undoableEvents.describeAction()}",
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        val entries = FightLog.entries
        if (entries.isEmpty()) {
            Text("Noch nichts passiert", color = Color.Gray)
        } else {
            val byRound = entries.groupBy { it.event.round }.toSortedMap(compareByDescending { it })
            LazyColumn(
                Modifier.fillMaxWidth().heightIn(max = 300.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                byRound.forEach { (round, roundEntries) ->
                    item(key = "round-$round") {
                        Text(
                            "Runde $round",
                            fontWeight = FontWeight.Bold,
                            color = Color.Black,
                            modifier = Modifier.padding(top = 6.dp)
                        )
                    }
                    items(roundEntries) { entry ->
                        Text(
                            entry.event.describe(),
                            color = Color.Black,
                            modifier = Modifier.padding(start = 12.dp)
                        )
                    }
                }
            }
        }
    }
})
