package de.luca.dnd_fight_manager_kmp

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.URLDecoder
import java.net.URLEncoder
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption

data class SavedCondition(val name: String, val turns: Int?)

internal fun writeAtomically(file: Path, text: String) {
    val parent = file.parent
    if (parent != null) Files.createDirectories(parent)
    val temp = Files.createTempFile(parent, file.fileName.toString(), ".tmp")
    try {
        Files.writeString(temp, text, Charsets.UTF_8)
        try {
            Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
        } catch (_: AtomicMoveNotSupportedException) {
            Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING)
        }
    } catch (e: Throwable) {
        runCatching { Files.deleteIfExists(temp) }
        throw e
    }
}

object SavedConditions {
    var all: List<SavedCondition>? by mutableStateOf(null)
        private set

    private val mutex = Mutex()
    internal val file: Path get() = Data.globalSettingsFolder.resolve("conditions.txt")

    suspend fun load() = mutex.withLock {
        try {
            val loaded = withContext(Dispatchers.IO) {
                if (!Files.exists(file)) return@withContext emptyList()
                Files.readAllLines(file, Charsets.UTF_8).mapNotNull(::parseLine)
            }
            all = loaded
        } catch (e: CancellationException) {
            throw e
        } catch (_: IOException) {
            all = null
            Notices.show("Gespeicherte Zustände konnten nicht gelesen werden", isError = true)
        }
    }

    suspend fun add(condition: SavedCondition) = mutex.withLock {
        val current = all ?: return
        val cleanName = condition.name.trim().take(40)
        if (cleanName.isEmpty()) return
        val normalized = SavedCondition(cleanName, condition.turns?.takeIf { it > 0 })
        if (normalized in current) return
        val updated = current + normalized
        if (write(updated)) all = updated
    }

    suspend fun remove(condition: SavedCondition) = mutex.withLock {
        val current = all ?: return
        if (condition !in current) return
        val updated = current.filterNot { it == condition }
        if (write(updated)) all = updated
    }

    private suspend fun write(list: List<SavedCondition>): Boolean {
        return try {
            val text = list.joinToString("\n") { c ->
                "${URLEncoder.encode(c.name, Charsets.UTF_8)}:${c.turns ?: ""}"
            }
            withContext(Dispatchers.IO) {
                writeAtomically(file, if (text.isEmpty()) "" else "$text\n")
            }
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            Notices.show("Speichern fehlgeschlagen: ${e.message ?: e.javaClass.simpleName}", isError = true)
            false
        }
    }

    private fun parseLine(line: String): SavedCondition? {
        if (":" !in line) return null
        val encodedName = line.substringBefore(":")
        val turnsText = line.substringAfter(":")
        val name = runCatching { URLDecoder.decode(encodedName, Charsets.UTF_8) }.getOrNull()?.trim()?.take(40) ?: return null
        if (name.isEmpty()) return null
        val turns = if (turnsText.isEmpty()) null else turnsText.toIntOrNull()?.takeIf { it > 0 } ?: return null
        return SavedCondition(name, turns)
    }
}
