package de.luca.dnd_fight_manager_kmp

import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.withContext
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption

class Recovery(private val file: Path = Data.globalSettingsFolder.resolve("recovery.txt")) {

    internal fun text(): String? {
        if (GroupManager.fighters.isEmpty() && GroupManager.groups.isEmpty() && WaitingList.count == 0 && GroupManager.notepad.isBlank()) {
            return null
        }
        return Data.fightAsText(Data.turnAndOrderLines())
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

        val turn = Data.readTurn(lines)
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
            Data.restoreFromLines(lines)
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
}
