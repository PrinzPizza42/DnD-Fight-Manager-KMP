package de.luca.dnd_fight_manager_kmp

import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.Color
import kotlinx.collections.immutable.PersistentList
import kotlinx.collections.immutable.persistentListOf
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

data class Group @OptIn(ExperimentalUuidApi::class) constructor(
    val name: MutableState<String> = mutableStateOf("Name"),
    var fighters: MutableState<PersistentList<Fighter>> = mutableStateOf(persistentListOf()),
    val color: MutableState<Color> = mutableStateOf(Color.random()),
    val uuid: MutableState<Uuid> = mutableStateOf(Uuid.random())
) {
    private fun fightersRemove(fighter: Fighter) {
        val index = fighters.value.indexOfFirst { it === fighter }
        if (index >= 0) fighters.value = fighters.value.removeAt(index)
    }

    private fun fightersAdd(fighter: Fighter) {
        fighters.value = fighters.value.add(fighter)
    }

    internal fun removeFromGroup(fighter: Fighter) = fightersRemove(fighter)

    internal fun addToGroup(fighter: Fighter) = fightersAdd(fighter)

    fun transferFighterToFreeGroup(fighter: Fighter) {
        fightersRemove(fighter)
        val free = GroupManager.freeGroup.value
        free.addToGroup(fighter)
        fighter.group.value = free

        println("Transferred ${fighter.name.value} from ${name.value} to free group")
    }

    fun deleteFighter(fighter: Fighter) {
        fightersRemove(fighter)
        // Whoever has the turn keeps it
        val index = GroupManager.fighters.indexOfFirst { it === fighter }
        if (index >= 0) {
            if (index < GroupManager.currentIndex) GroupManager.currentIndex--
            GroupManager.fighters.removeAt(index)
        }

        println("Deleted ${fighter.name.value} from ${name.value}")
    }

    fun addFighter(fighter: Fighter) {
        fightersAdd(fighter)
        GroupManager.fighters.add(fighter)
        fighter.group.value = this@Group

        println("Added ${fighter.name.value} to ${name.value}")
    }

    fun restoreFighter(fighter: Fighter, indexInGroup: Int, indexInFight: Int) {
        fighters.value = fighters.value.add(indexInGroup.coerceIn(0, fighters.value.size), fighter)
        val wasNotEmpty = GroupManager.fighters.isNotEmpty()
        val pos = indexInFight.coerceIn(0, GroupManager.fighters.size)
        GroupManager.fighters.add(pos, fighter)
        fighter.group.value = this@Group
        if (wasNotEmpty && pos <= GroupManager.currentIndex) GroupManager.currentIndex++
    }

    fun transferAllFightersToFreeGroup() {
        for (fighter in fighters.value) {
            transferFighterToFreeGroup(fighter)
        }
    }

    fun deleteAllFighters() {
        for (fighter in fighters.value) {
            deleteFighter(fighter)
        }
    }
}
