package de.luca.dnd_fight_manager_kmp

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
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
