package de.luca.dnd_fight_manager_kmp

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.Color
import de.luca.dnd_exchange.EntityRef
import de.luca.dnd_exchange.ExchangeApp
import de.luca.dnd_exchange.ExchangeFolder
import de.luca.dnd_exchange.Fight
import de.luca.dnd_exchange.NewerFormatException
import de.luca.dnd_exchange.Participant
import de.luca.dnd_exchange.ReceivedFight
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.awt.Frame
import java.io.Closeable
import java.io.IOException
import kotlin.uuid.ExperimentalUuidApi

/** Takes over fights that the Dungeon Master Manager sends. */
class FightInbox(private val exchange: ExchangeFolder = ExchangeFolder()) {
    private var lastFileName: String? = null
    private val handledReinforcements = mutableSetOf<String>()

    /** Runs until cancelled. Only one Fight Manager at a time receives fights. */
    suspend fun run() {
        var mark: Closeable? = null
        try {
            withContext(Dispatchers.IO) { reportProblems { exchange.saveOwnStartCommand(ExchangeApp.FIGHT_MANAGER) } }
            while (true) {
                if (mark == null) mark = withContext(Dispatchers.IO) { reportProblems { exchange.markRunning(ExchangeApp.FIGHT_MANAGER) } }
                if (mark != null && !Overlay.isActive) {
                    val received = withContext(Dispatchers.IO) { reportProblems { exchange.newestFight() } }
                    // An overlay may have been opened while reading. The fight waits until it is closed.
                    if (received != null && received.fileName != lastFileName && !Overlay.isActive) receive(received)
                }
                if (mark != null && !Overlay.isActive) {
                    val waiting = withContext(Dispatchers.IO) { reportProblems { exchange.waitingReinforcements() } }.orEmpty()
                    for (received in waiting) {
                        if (Overlay.isActive) break
                        if (received.fileName !in handledReinforcements) receiveReinforcements(received)
                    }
                }
                delay(500)
            }
        } finally {
            mark?.close()
        }
    }

    internal fun receiveReinforcements(received: ReceivedFight) {
        if (!handledReinforcements.add(received.fileName)) return
        fun done() {
            reportProblems { exchange.discardReinforcements(received) }
        }

        val fight = received.fight.getOrElse { problem ->
            problem.printStackTrace()
            done()
            Notices.show("Die Kämpfer aus dem Dungeon Master Manager konnten nicht gelesen werden", isError = true)
            bringToFront()
            return
        }

        val added = addReinforcements(fight)
        done()
        if (added.isNotEmpty()) {
            Notices.show("Dazugekommen: ${added.joinToString(", ") { it.name.value }}")
        }
        bringToFront()
    }

    internal fun receive(received: ReceivedFight) {
        // Even if the file cannot be deleted, the same fight must not come back
        lastFileName = received.fileName
        fun done() {
            reportProblems { exchange.discard(received) }
        }

        val fight = received.fight.getOrElse { problem ->
            problem.printStackTrace()
            done()
            Overlay.showMessageOverlay(
                "Der Kampf aus dem Dungeon Master Manager konnte nicht gelesen werden",
                if (problem is NewerFormatException) "Bitte aktualisiere den Fight Manager" else "Bitte schicke ihn noch einmal"
            )
            bringToFront()
            return
        }

        if (GroupManager.fighters.isEmpty() && GroupManager.groups.isEmpty() && WaitingList.count == 0 && GroupManager.notepad.isBlank()) {
            startFight(fight)
            done()
        } else {
            Overlay.showReplaceFightOverlay(fight.name, onReplace = { startFight(fight); done() }, onCancel = ::done)
        }
        bringToFront()
    }

    private fun <T> reportProblems(block: () -> T): T? = try {
        block()
    } catch (e: IOException) {
        println("Exchange with the Dungeon Master Manager failed: $e")
        null
    }

    private fun bringToFront() {
        val window = Frame.getFrames().firstOrNull { it.isVisible && it.title == WindowManager.mainWindowTitle.value } ?: return
        window.extendedState = window.extendedState and Frame.ICONIFIED.inv()
        window.toFront()
    }
}

/** Replaces everything in the app with [fight]. */
fun startFight(fight: Fight) {
    GroupManager.deleteEverything()
    FightLog.clear()
    val (activeGroups, waitingGroups) = groupsOf(fight)
    GroupManager.addAll(activeGroups)
    waitingGroups.forEach { WaitingList.add(it.name, it.color, it.fighters) }
    GroupManager.currentIndex = 0
    GroupManager.currentRound = 1
    GroupManager.notepad = fight.notes
    GroupManager.campaignPath = fight.projectPath
    // Suggested when saving, so the fight does not overwrite the one that was loaded before
    GroupManager.currentListName.value = fight.name.replace(Regex("""[\\/:*?"<>|\p{Cntrl}]"""), "_").trim().ifBlank { "encounter" }
}

private fun isWaiting(participant: Participant, fight: Fight): Boolean {
    val teamIndex = participant.team?.takeIf { it in fight.teams.indices } ?: return false
    return fight.teams[teamIndex].isWaiting
}

/** Teams become groups in order. Participants without a team are grouped as before: players together, every other entity on its own. */
@OptIn(ExperimentalUuidApi::class)
private fun groupsOf(fight: Fight): Pair<List<Group>, List<WaitingGroup>> {
    val totals = fight.participants.groupingBy { it.entity }.fold(0) { sum, participant -> sum + participant.count }
    val nextNumber = mutableMapOf<EntityRef, Int>()
    val fighters = arrayOfNulls<List<Fighter>>(fight.participants.size)
    val (waitingParticipants, fightingParticipants) = fight.participants.withIndex().partition { (_, participant) ->
        isWaiting(participant, fight)
    }
    for ((index, participant) in fightingParticipants + waitingParticipants) {
        val start = nextNumber[participant.entity] ?: 1
        nextNumber[participant.entity] = start + participant.count
        fighters[index] = fightersOf(participant, start, numbered = (totals[participant.entity] ?: 0) > 1)
    }

    val indexed = fight.participants.withIndex().groupBy { (_, participant) ->
        participant.team?.takeIf { it in fight.teams.indices }
    }
    val teamGroups = mutableListOf<Triple<String, Color?, List<IndexedValue<Participant>>>>()
    val waitingGroups = mutableListOf<WaitingGroup>()
    fight.teams.forEachIndexed { index, team ->
        val members = indexed[index].orEmpty()
        if (members.isNotEmpty()) {
            if (team.isWaiting) {
                waitingGroups += WaitingGroup(
                    name = team.name.ifBlank { "?" },
                    color = parseColor(team.color) ?: Color.random(),
                    fighters = members.flatMap { fighters[it.index]!! }
                )
            } else {
                teamGroups += Triple(team.name, parseColor(team.color), members)
            }
        }
    }
    val (players, others) = indexed[null].orEmpty().partition { (_, participant) -> participant.type == "PC" }
    val ungrouped = (if (players.isEmpty()) emptyList() else listOf("Spieler" to players)) + others.map { it.value.name to listOf(it) }
    val fallbackGroups = ungrouped.map { (name, members) ->
        Triple(name, members.firstNotNullOfOrNull { parseColor(it.value.color) }, members)
    }

    val activeGroups = (teamGroups + fallbackGroups).map { (name, color, members) ->
        val group = Group(
            name = mutableStateOf(name.ifBlank { "?" }),
            color = mutableStateOf(color ?: Color.random())
        )
        members.flatMap { fighters[it.index]!! }.forEach(group::addFighter)
        group
    }
    return activeGroups to waitingGroups
}

/** Adds fighters from [fight] to the running fight without replacing anything. */
@OptIn(ExperimentalUuidApi::class)
fun addReinforcements(fight: Fight): List<Fighter> {
    if (GroupManager.campaignPath == null && fight.projectPath != null) {
        GroupManager.campaignPath = fight.projectPath
    }
    val totals = fight.participants.groupingBy { it.entity }.fold(0) { sum, p -> sum + p.count }
    val added = mutableListOf<Fighter>()

    for (participant in fight.participants) {
        val sameEntityInFight = GroupManager.fighters.filter { it.entity == participant.entity }
        val sameEntity = sameEntityInFight + WaitingList.groups.flatMap { it.fighters }.filter { it.entity == participant.entity }
        val pattern = Regex("^${Regex.escape(participant.name)} (\\d+)$")
        val highest = sameEntity.mapNotNull { pattern.matchEntire(it.name.value)?.groupValues?.get(1)?.toIntOrNull() }.maxOrNull() ?: 0
        val firstNumber = maxOf(highest, sameEntity.size) + 1
        val numbered = firstNumber > 1 || (totals[participant.entity] ?: participant.count) > 1
        val newFighters = fightersOf(participant, firstNumber, numbered)

        val group = resolveReinforcementGroup(participant, fight, sameEntityInFight)
        newFighters.forEach { fighter ->
            group.addFighter(fighter)
            FightLog.joined(fighter)
            added += fighter
        }
    }
    return added
}

@OptIn(ExperimentalUuidApi::class)
private fun resolveReinforcementGroup(participant: Participant, fight: Fight, sameEntity: List<Fighter>): Group {
    val teamIndex = participant.team?.takeIf { it in fight.teams.indices }
    if (teamIndex != null) {
        val team = fight.teams[teamIndex]
        val targetName = team.name.ifBlank { "?" }
        val existing = (listOf(GroupManager.freeGroup.value) + GroupManager.groups).firstOrNull { it.name.value == targetName }
        if (existing != null) return existing
        return Group(
            name = mutableStateOf(targetName),
            color = mutableStateOf(parseColor(team.color) ?: Color.random())
        ).also(GroupManager::add)
    }

    sameEntity.firstOrNull()?.group?.value?.let { return it }

    if (participant.type == "PC") {
        GroupManager.fighters.firstOrNull { it.isPlayer }?.group?.value?.let { return it }
        GroupManager.groups.firstOrNull { it.name.value == "Spieler" }?.let { return it }
        return Group(
            name = mutableStateOf("Spieler"),
            color = mutableStateOf(parseColor(participant.color) ?: Color.random())
        ).also(GroupManager::add)
    }

    return Group(
        name = mutableStateOf(participant.name.ifBlank { "?" }),
        color = mutableStateOf(parseColor(participant.color) ?: Color.random())
    ).also(GroupManager::add)
}

private fun fightersOf(participant: Participant, firstNumber: Int, numbered: Boolean): List<Fighter> = List(participant.count) { index ->
    Fighter(
        name = mutableStateOf(if (numbered) "${participant.name} ${firstNumber + index}" else participant.name),
        extraInfo = mutableStateOf(""),
        initiative = mutableStateOf(0),
        entity = participant.entity,
        stats = mutableStateOf(participant.stats.let { it.copy(hp = it.hp ?: it.maxHp) }),
        skipWhenDown = mutableStateOf(participant.type != "PC"),
        entityType = participant.type
    )
}

private fun parseColor(text: String?): Color? =
    text?.removePrefix("#")?.takeIf { it.length == 6 }?.toIntOrNull(16)?.let { Color(0xFF000000.toInt() or it) }
