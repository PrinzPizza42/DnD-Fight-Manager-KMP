package de.luca.dnd_fight_manager_kmp

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import de.luca.dnd_exchange.EntityOutcome
import de.luca.dnd_exchange.FightResult
import de.luca.dnd_exchange.FighterResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit

/** The campaign of this fight. Loaded fights only know it from their fighters. */
fun campaignPath(): String? = GroupManager.campaignPath ?: GroupManager.fighters.firstNotNullOfOrNull { it.entity?.projectPath }

/**
 * Those whose wounds can be kept: the only fighter of an entity, because several cannot share its hit points.
 * Players keep track of their characters themselves.
 */
fun fightersWithOutcome(): List<Fighter> = GroupManager.fighters
    .filter { it.entity != null && !it.isPlayer }
    .groupBy { it.entity }.values
    .mapNotNull { it.singleOrNull() }

/** [outcomes] contains the fighters whose state is kept, and whether they are dead. */
fun fightResult(
    name: String,
    withLog: Boolean,
    withNotes: Boolean,
    outcomes: Map<Fighter, Boolean>,
    withEvents: Boolean = true,
    isShort: Boolean = false
) = FightResult(
    name = name.trim().ifBlank { "Kampf" },
    endedAt = LocalDateTime.now().truncatedTo(ChronoUnit.MINUTES).toString(),
    rounds = FightLog.round,
    projectPath = if(withLog) campaignPath() else null,
    notes = if(withNotes) GroupManager.notepad else "",
    fighters = GroupManager.fighters.map { fighter ->
        val group = fighter.group.value
        val team = if(group == GroupManager.freeGroup.value) null else group.name.value.ifBlank { null }
        FighterResult(fighter.name.value, fighter.entity, fighter.isPlayer, fighter.stats.value.hp, fighter.stats.value.maxHp, team)
    },
    outcomes = outcomes.map { (fighter, isDead) ->
        val stats = fighter.stats.value
        val isHurt = stats.hp != null && (stats.maxHp == null || stats.hp!! < stats.maxHp!!)
        EntityOutcome(fighter.entity!!, fighter.name.value, stats.hp.takeIf { isHurt && !isDead }, isDead)
    },
    events = if(withLog && withEvents) FightLog.entries.map { entry ->
        val event = entry.event
        // Players can see the campaign log, so hide character HP except when they drop to 0
        if(entry.isPlayer) event.copy(hp = event.hp?.takeIf { it == 0 }, maxHp = null) else event
    } else emptyList(),
    isShortLog = withLog && withEvents && isShort
)

private fun clearFight() {
    GroupManager.deleteEverything()
    FightLog.clear()
    GroupManager.notepad = ""
    GroupManager.currentIndex = 0
    GroupManager.currentRound = 1
}

/** Nothing is sent before the user confirms it. [scope] must outlive the overlay. */
fun showEndFightOverlay(scope: CoroutineScope) = Overlay.showOverlay({
    val candidates = remember { fightersWithOutcome() }
    val canLog = remember { campaignPath() != null }
    var name by remember { mutableStateOf(TextFieldValue(GroupManager.currentListName.value)) }
    var withLog by remember { mutableStateOf(canLog) }
    var withNotes by remember { mutableStateOf(GroupManager.notepad.isNotBlank()) }
    var withEvents by remember { mutableStateOf(true) }
    var isShort by remember { mutableStateOf(false) }
    var clearAfterwards by remember { mutableStateOf(false) }
    // A monster is often a template for many, so it only keeps its wounds if the user wants that
    val chosen = remember { mutableStateMapOf<Fighter, Boolean>().apply { candidates.forEach { put(it, it.entityType == "NPC" && it.stats.value.hp != null) } } }
    val dead = remember { mutableStateMapOf<Fighter, Boolean>().apply { candidates.forEach { put(it, it.stats.value.hp == 0) } } }

    combatOverlay("Kampf beenden") {
        if(!canLog && candidates.isEmpty()) {
            Text("Hier ist niemand aus dem Dungeon Master Manager dabei, deshalb gibt es nichts zu übertragen.")
            return@combatOverlay
        }

        val down = GroupManager.fighters.filter { it.stats.value.hp == 0 }
        Text(
            "Runde ${FightLog.round}, ${GroupManager.fighters.size} Kämpfer" +
                if(down.isEmpty()) "" else ". Bei 0 TP: ${down.joinToString { it.name.value }}",
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        textField(name, { name = it }, "Name des Kampfes", Modifier.fillMaxWidth())
        Column {
            checkRow("Protokoll in der Kampagne speichern", withLog, isEnabled = canLog) { withLog = it }
            if(withLog && GroupManager.notepad.isNotBlank()) checkRow("Notizen ins Protokoll übernehmen", withNotes) { withNotes = it }
            if(withLog && FightLog.entries.isNotEmpty()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    checkRow("Rundenverlauf ins Protokoll übernehmen", withEvents, Modifier.weight(1f)) { withEvents = it }
                    if(withEvents) checkRow("kurz", isShort) { isShort = it }
                }
            }
        }

        if(candidates.isNotEmpty()) {
            Text("Zustand im Dungeon Master Manager merken:")
            // Leaves the button visible in the default window
            Column(Modifier.heightIn(max = 108.dp).verticalScroll(rememberScrollState())) {
                candidates.forEach { fighter ->
                    val stats = fighter.stats.value
                    val hp = stats.hp?.let { " (TP $it" + stats.maxHp?.let { max -> "/$max" }.orEmpty() + ")" }.orEmpty()
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        checkRow(fighter.name.value + hp, chosen[fighter] == true, Modifier.weight(1f)) { chosen[fighter] = it }
                        if(chosen[fighter] == true) checkRow("tot", dead[fighter] == true) { dead[fighter] = it }
                    }
                }
            }
        }
        checkRow("Danach Kämpfer und Notizen hier löschen", clearAfterwards) { clearAfterwards = it }

        val outcomes = candidates.filter { chosen[it] == true }.associateWith { dead[it] == true }
        Button(
            onClick = {
                val result = fightResult(name.text, withLog, withNotes, outcomes, withEvents, isShort)
                val clear = clearAfterwards
                Overlay.closeOverlay()
                scope.launch { dungeonMasterLink.finish(result) { if(clear) clearFight() } }
            },
            enabled = withLog || outcomes.isNotEmpty(),
            modifier = Modifier.align(Alignment.CenterHorizontally),
            content = { Text("An den Dungeon Master Manager senden") }
        )
    }
})

@Composable
private fun checkRow(text: String, isChecked: Boolean, modifier: Modifier = Modifier, isEnabled: Boolean = true, onChange: (Boolean) -> Unit) {
    Row(modifier.height(36.dp).clickable(enabled = isEnabled) { onChange(!isChecked) }, verticalAlignment = Alignment.CenterVertically) {
        Checkbox(checked = isChecked, onCheckedChange = onChange, enabled = isEnabled)
        Text(text, color = if(isEnabled) Color.Black else Color.Gray, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
