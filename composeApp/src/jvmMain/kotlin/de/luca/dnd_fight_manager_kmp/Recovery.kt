package de.luca.dnd_fight_manager_kmp

import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.URLDecoder
import java.net.URLEncoder
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption

class Recovery(private val file: Path = Data.globalSettingsFolder.resolve("recovery.txt")) {

    internal fun text(): String? {
        if (GroupManager.fighters.isEmpty() && GroupManager.groups.isEmpty() && GroupManager.notepad.isBlank()) {
            return null
        }
        val inFileOrder = GroupManager.freeGroup.value.fighters.value + GroupManager.groups.flatMap { it.fighters.value }
        val order = GroupManager.fighters.map { fighter -> inFileOrder.indexOfFirst { it === fighter } }
        val encodedName = URLEncoder.encode(GroupManager.currentListName.value, Charsets.UTF_8)
        val encodedCampaign = GroupManager.campaignPath?.let { URLEncoder.encode(it, Charsets.UTF_8) }.orEmpty()
        val extra = listOf(
            "Turn:${GroupManager.currentIndex},${GroupManager.currentRound},$encodedName,$encodedCampaign",
            "Order:${order.joinToString(",")}"
        )
        return Data.fightAsText(extra)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    suspend fun run() {
        var sawFight = false
        var reportedError = false
        snapshotFlow(::text).collectLatest { content ->
            delay(1000)
            if (content != null) {
                sawFight = true
                try {
                    withContext(Dispatchers.IO) { writeAtomically(file, content) }
                    reportedError = false
                } catch (e: CancellationException) {
                    throw e
                } catch (e: IOException) {
                    if (!reportedError) {
                        reportedError = true
                        Notices.show("Automatische Sicherung fehlgeschlagen: ${e.message ?: e.javaClass.simpleName}", isError = true)
                    }
                }
            } else if (sawFight) {
                try {
                    withContext(Dispatchers.IO) { Files.deleteIfExists(file) }
                    reportedError = false
                } catch (e: CancellationException) {
                    throw e
                } catch (e: IOException) {
                    if (!reportedError) {
                        reportedError = true
                        Notices.show("Automatische Sicherung fehlgeschlagen: ${e.message ?: e.javaClass.simpleName}", isError = true)
                    }
                }
            }
        }
    }

    suspend fun offer() {
        val lines = try {
            withContext(Dispatchers.IO) {
                if (!Files.exists(file)) return@withContext null
                Files.readAllLines(file, Charsets.UTF_8)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            handleDamaged()
            return
        } ?: return

        val turn = readTurn(lines)
        val name = turn?.name?.ifBlank { "Kampf" } ?: "Kampf"
        val round = turn?.round ?: 1
        Overlay.showRecoveryOverlay(
            name = name,
            round = round,
            onRestore = { restore(lines) },
            onDiscard = { runCatching { Files.deleteIfExists(file) } }
        )
    }

    internal fun restore(lines: List<String>) {
        try {
            val turn = readTurn(lines)
            val order = readOrder(lines)
            val restoredRound = turn?.round?.coerceAtLeast(1) ?: 1
            val groups = Data.parseFight(lines, currentRound = restoredRound)
            Data.showLoaded(groups, turn?.name ?: GroupManager.currentListName.value)
            if (order != null && order.size == GroupManager.fighters.size &&
                order.toSet().size == order.size && order.all { it in GroupManager.fighters.indices }
            ) {
                val reordered = order.map { GroupManager.fighters[it] }
                GroupManager.fighters.clear()
                GroupManager.fighters.addAll(reordered)
            }
            GroupManager.campaignPath = turn?.campaignPath
            GroupManager.currentRound = restoredRound
            GroupManager.currentIndex = if (GroupManager.fighters.isEmpty()) 0 else (turn?.index ?: 0).coerceIn(0, GroupManager.fighters.lastIndex)
            GroupManager.fighters.forEachIndexed { index, fighter ->
                FightLog.rebaseConditions(fighter, isTurnOver = index < GroupManager.currentIndex, round = GroupManager.currentRound)
            }
        } catch (_: Exception) {
            handleDamaged()
        }
    }

    private fun handleDamaged() {
        GroupManager.deleteEverything()
        GroupManager.fighters.clear()
        FightLog.clear()
        runCatching {
            if (Files.exists(file)) {
                Files.move(file, file.resolveSibling("recovery-damaged.txt"), StandardCopyOption.REPLACE_EXISTING)
            }
        }
        Notices.show("Der letzte Kampf konnte nicht gelesen werden", isError = true)
    }

    private data class TurnInfo(val index: Int, val round: Int, val name: String, val campaignPath: String?)

    private fun readTurn(lines: List<String>): TurnInfo? {
        val header = lines.takeWhile { it != "Notepad:" }
        val line = header.firstOrNull { it.startsWith("Turn:") } ?: return null
        val parts = line.removePrefix("Turn:").split(",")
        val index = parts.getOrNull(0)?.toIntOrNull() ?: return null
        val round = parts.getOrNull(1)?.toIntOrNull() ?: return null
        val name = runCatching { URLDecoder.decode(parts.getOrNull(2).orEmpty(), Charsets.UTF_8) }.getOrNull() ?: return null
        val campaign = runCatching { URLDecoder.decode(parts.getOrNull(3).orEmpty(), Charsets.UTF_8) }.getOrNull()?.ifEmpty { null }
        return TurnInfo(index, round, name, campaign)
    }

    private fun readOrder(lines: List<String>): List<Int>? {
        val header = lines.takeWhile { it != "Notepad:" }
        val line = header.firstOrNull { it.startsWith("Order:") } ?: return null
        val raw = line.removePrefix("Order:")
        if (raw.isEmpty()) return emptyList()
        val nums = raw.split(",").map { it.toIntOrNull() ?: return null }
        return nums
    }
}
