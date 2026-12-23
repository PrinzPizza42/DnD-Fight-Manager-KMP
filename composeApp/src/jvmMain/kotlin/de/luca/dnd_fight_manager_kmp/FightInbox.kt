package de.luca.dnd_fight_manager_kmp

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.Color
import de.luca.dnd_exchange.ExchangeFolder
import de.luca.dnd_exchange.Fight
import de.luca.dnd_exchange.InitiativeMode
import de.luca.dnd_exchange.NewerFormatException
import de.luca.dnd_exchange.Participant
import de.luca.dnd_exchange.ReceivedFight
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.awt.Frame
import java.io.Closeable
import java.io.File
import java.io.IOException
import kotlin.uuid.ExperimentalUuidApi

/** Takes over fights that the Dungeon Master Manager sends. */
class FightInbox(private val exchange: ExchangeFolder = ExchangeFolder()) {
    private var lastFileName: String? = null

    /** Runs until cancelled. Only one Fight Manager at a time receives fights. */
    suspend fun run() {
        var mark: Closeable? = null
        try {
            withContext(Dispatchers.IO) { reportProblems { exchange.saveStartCommand(startCommand(), System.getenv("LD_LIBRARY_PATH")) } }
            while (true) {
                if (mark == null) mark = withContext(Dispatchers.IO) { reportProblems { exchange.markRunning() } }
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
    GroupManager.addAll(groupsOf(fight))
    GroupManager.currentIndex = 0
    GroupManager.currentRound = 1
    GroupManager.notepad = fight.notes
    // Nothing is rolled without asking
    if (GroupManager.groups.any { it.rule.value.mode != InitiativeMode.MANUAL }) showInitiativeOverlay()
    // Suggested when saving, so the fight does not overwrite the one that was loaded before
    GroupManager.currentListName.value = fight.name.replace(Regex("""[\\/:*?"<>|\p{Cntrl}]"""), "_").trim().ifBlank { "encounter" }
}

/** All players share a group. Every other entity gets its own, so it keeps its color. */
@OptIn(ExperimentalUuidApi::class)
private fun groupsOf(fight: Fight): List<Group> {
    val (players, others) = fight.participants.partition { it.type == "PC" }
    val groups = others.map { it.name to listOf(it) }
    return (if (players.isEmpty()) groups else listOf("Spieler" to players) + groups).map { (name, members) ->
        val group = Group(
            name = mutableStateOf(name.ifBlank { "?" }),
            color = mutableStateOf(members.firstNotNullOfOrNull { parseColor(it.color) } ?: Color.random()),
            rule = mutableStateOf(members.first().rule)
        )
        members.flatMap(::fightersOf).forEach(group::addFighter)
        group
    }
}

private fun fightersOf(participant: Participant): List<Fighter> = List(participant.count) { index ->
    Fighter(
        name = mutableStateOf(if (participant.count > 1) "${participant.name} ${index + 1}" else participant.name),
        extraInfo = mutableStateOf(""),
        initiative = mutableStateOf(0),
        entity = participant.entity,
        initiativeBonus = participant.initiativeBonus,
        stats = mutableStateOf(participant.stats.let { it.copy(hp = it.hp ?: it.maxHp) }),
        skipWhenDown = mutableStateOf(participant.type != "PC")
    )
}

private fun parseColor(text: String?): Color? =
    text?.removePrefix("#")?.takeIf { it.length == 6 }?.toIntOrNull(16)?.let { Color(0xFF000000.toInt() or it) }

/** How this app was started, without anything that changes with the next update if possible. */
private fun startCommand(): List<String> {
    System.getProperty("jpackage.app-path")?.let { return listOf(it) }
    val classPath = System.getProperty("java.class.path")
    if (classPath.startsWith("/nix/store/")) {
        // The path in the store belongs to one version. The command on the PATH always starts the current one.
        System.getenv("PATH").orEmpty().split(File.pathSeparator)
            .map { File(it, "dnd-fight-manager") }
            .firstOrNull { it.canExecute() }
            ?.let { return listOf(it.path) }
    }
    val java = File(System.getProperty("java.home"), "bin/java").path
    return listOf(java, "-cp", classPath, "de.luca.dnd_fight_manager_kmp.MainKt")
}
