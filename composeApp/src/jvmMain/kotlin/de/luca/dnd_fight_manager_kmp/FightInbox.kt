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
                delay(500)
            }
        } finally {
            mark?.close()
        }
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

        if (GroupManager.fighters.isEmpty() && GroupManager.groups.isEmpty() && GroupManager.notepad.isBlank()) {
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
    GroupManager.addAll(groupsOf(fight))
    GroupManager.currentIndex = 0
    GroupManager.currentRound = 1
    GroupManager.notepad = fight.notes
    GroupManager.campaignPath = fight.projectPath
    // Suggested when saving, so the fight does not overwrite the one that was loaded before
    GroupManager.currentListName.value = fight.name.replace(Regex("""[\\/:*?"<>|\p{Cntrl}]"""), "_").trim().ifBlank { "encounter" }
}

/** Teams become groups in order. Participants without a team are grouped as before: players together, every other entity on its own. */
@OptIn(ExperimentalUuidApi::class)
private fun groupsOf(fight: Fight): List<Group> {
    val totals = fight.participants.groupingBy { it.entity }.fold(0) { sum, participant -> sum + participant.count }
    val nextNumber = mutableMapOf<EntityRef, Int>()
    val fighters = fight.participants.map { participant ->
        val start = nextNumber[participant.entity] ?: 1
        nextNumber[participant.entity] = start + participant.count
        fightersOf(participant, start, numbered = (totals[participant.entity] ?: 0) > 1)
    }

    val indexed = fight.participants.withIndex().groupBy { (_, participant) ->
        participant.team?.takeIf { it in fight.teams.indices }
    }
    val teamGroups = fight.teams.mapIndexedNotNull { index, team ->
        val members = indexed[index].orEmpty()
        if (members.isEmpty()) null else Triple(team.name, parseColor(team.color), members)
    }
    val (players, others) = indexed[null].orEmpty().partition { (_, participant) -> participant.type == "PC" }
    val ungrouped = (if (players.isEmpty()) emptyList() else listOf("Spieler" to players)) + others.map { it.value.name to listOf(it) }
    val fallbackGroups = ungrouped.map { (name, members) ->
        Triple(name, members.firstNotNullOfOrNull { parseColor(it.value.color) }, members)
    }

    return (teamGroups + fallbackGroups).map { (name, color, members) ->
        val group = Group(
            name = mutableStateOf(name.ifBlank { "?" }),
            color = mutableStateOf(color ?: Color.random())
        )
        members.flatMap { fighters[it.index] }.forEach(group::addFighter)
        group
    }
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
