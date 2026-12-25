package de.luca.dnd_fight_manager_kmp

import androidx.compose.foundation.ScrollbarStyle
import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlin.uuid.ExperimentalUuidApi

data class WaitingGroup(val name: String, val color: Color, val fighters: List<Fighter>)

object WaitingList {
    var groups by mutableStateOf<List<WaitingGroup>>(emptyList())
        private set

    val count: Int get() = groups.sumOf { it.fighters.size }

    fun add(name: String, color: Color, fighters: List<Fighter>) {
        if (fighters.isEmpty()) return
        val existingIndex = groups.indexOfFirst { it.name == name && it.color == color }
        groups = if (existingIndex >= 0) {
            groups.mapIndexed { index, group ->
                if (index == existingIndex) group.copy(fighters = group.fighters + fighters) else group
            }
        } else {
            groups + WaitingGroup(name, color, fighters)
        }
    }

    fun remove(fighter: Fighter) {
        groups = groups.mapNotNull { group ->
            val remaining = group.fighters.filterNot { it === fighter }
            if (remaining.isEmpty()) null else group.copy(fighters = remaining)
        }
    }

    fun clear() {
        groups = emptyList()
    }

    @OptIn(ExperimentalUuidApi::class)
    fun join(fighters: List<Fighter>) {
        val joined = mutableListOf<Fighter>()
        for (fighter in fighters) {
            val waitingGroup = groups.firstOrNull { group -> group.fighters.any { it === fighter } } ?: continue
            remove(fighter)
            val targetName = waitingGroup.name.ifBlank { "?" }
            val group = (listOf(GroupManager.freeGroup.value) + GroupManager.groups)
                .firstOrNull { it.name.value == targetName }
                ?: Group(
                    name = mutableStateOf(targetName),
                    color = mutableStateOf(waitingGroup.color)
                ).also(GroupManager::add)
            group.addFighter(fighter)
            FightLog.joined(fighter)
            joined += fighter
        }
        if (joined.isNotEmpty()) {
            Notices.show("Dazugekommen: ${joined.joinToString(", ") { it.name.value }}")
        }
    }

    fun sendToWait(fighter: Fighter) {
        val group = fighter.group.value
        val name = group.name.value
        val color = group.color.value
        FightLog.delete(fighter, onUndo = { remove(fighter) })
        add(name, color, listOf(fighter))
    }
}

@OptIn(ExperimentalUuidApi::class)
fun showWaitingListOverlay() = Overlay.showOverlay({
    combatOverlay("Warteliste", width = 560.dp) {
        if (WaitingList.groups.isEmpty()) {
            Text(
                "Niemand wartet. Im Dungeon Master Manager kannst du beim Vorbereiten ein Team auf \"Kommt später dazu\" stellen.",
                color = Color.Gray
            )
        } else {
            val scrollState = rememberScrollState()
            Box(Modifier.fillMaxWidth().heightIn(max = 340.dp)) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .padding(end = 12.dp)
                        .verticalScroll(scrollState),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    WaitingList.groups.forEach { group ->
                        waitingGroupSection(group)
                    }
                }
                if (scrollState.maxValue > 0) {
                    VerticalScrollbar(
                        modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight(),
                        adapter = rememberScrollbarAdapter(scrollState = scrollState),
                        style = ScrollbarStyle(
                            minimalHeight = 16.dp,
                            thickness = 8.dp,
                            shape = RoundedCornerShape(4.dp),
                            hoverDurationMillis = 300,
                            unhoverColor = Color.Gray,
                            hoverColor = Color.DarkGray
                        )
                    )
                }
            }
        }

        var sendExpanded by remember { mutableStateOf(false) }
        val hasFighters = GroupManager.fighters.isNotEmpty()
        Box {
            OutlinedButton(
                onClick = { sendExpanded = true },
                enabled = hasFighters,
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = Color.White,
                    contentColor = Color.Black,
                    disabledContainerColor = Color(0xFFEEEEEE),
                    disabledContentColor = Color.Gray
                )
            ) {
                Text("Aus dem Kampf auf die Warteliste")
            }
            DropdownMenu(
                expanded = sendExpanded,
                onDismissRequest = { sendExpanded = false },
                containerColor = Color.White
            ) {
                GroupManager.fighters.forEach { fighter ->
                    DropdownMenuItem(
                        text = { Text(fighter.name.value, color = Color.Black) },
                        onClick = {
                            WaitingList.sendToWait(fighter)
                            sendExpanded = false
                        }
                    )
                }
            }
        }
    }
})

@OptIn(ExperimentalUuidApi::class)
@Composable
private fun waitingGroupSection(group: WaitingGroup) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(Modifier.size(16.dp).background(group.color, RoundedCornerShape(4.dp)))
            Text(
                "${group.name} (${group.fighters.size})",
                color = Color.Black,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            smallButton("Alle dazuholen") {
                WaitingList.join(group.fighters)
                if (WaitingList.count == 0) Overlay.closeOverlay()
            }
        }
        group.fighters.forEach { fighter ->
            key(fighter.id) {
                waitingFighterRow(fighter)
            }
        }
    }
}

@OptIn(ExperimentalUuidApi::class)
@Composable
private fun waitingFighterRow(fighter: Fighter) {
    val stats = fighter.stats.value
    val statsText = listOfNotNull(
        stats.hp?.let { "TP $it" },
        stats.armorClass?.let { "RK $it" }
    ).joinToString("  ")

    Row(
        Modifier.fillMaxWidth().padding(start = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            fighter.name.value,
            color = Color.Black,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (statsText.isNotEmpty()) {
            Text(statsText, color = Color.DarkGray, maxLines = 1)
        }
        Text("Init.", color = Color.Black, maxLines = 1)
        var initiativeState by remember(fighter.id) { mutableStateOf(TextFieldValue(fighter.initiative.value.toString())) }
        textFieldInt(
            initiativeState,
            { newInit -> initiativeState = newInit; fighter.initiative.value = newInit.text.toInt() },
            modifier = Modifier.width(60.dp),
            focusAllOnSelect = true
        )
        smallButton("Dazuholen") {
            WaitingList.join(listOf(fighter))
            if (WaitingList.count == 0) Overlay.closeOverlay()
        }
    }
}
