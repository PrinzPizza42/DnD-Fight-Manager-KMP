package de.luca.dnd_fight_manager_kmp

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.toArgb
import de.luca.dnd_exchange.EntityRequest
import de.luca.dnd_exchange.ExchangeApp
import de.luca.dnd_exchange.ExchangeFolder
import de.luca.dnd_exchange.FightResult
import de.luca.dnd_exchange.FighterRequest
import de.luca.dnd_exchange.Team
import de.luca.dnd_exchange.WindowKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.IOException

/** Sends things to the Dungeon Master Manager and opens that app if necessary. */
class DungeonMasterLink(private val exchange: ExchangeFolder = ExchangeFolder(), private val timeoutMs: Long = 30_000) {
    /** True while the other app starts, which takes a few seconds. */
    var isStarting by mutableStateOf(false)
        private set

    /** Shows the entity of [fighter]. Does nothing for fighters that were created here. */
    suspend fun open(fighter: Fighter) {
        val entity = fighter.entity ?: return
        val isSent = send { exchange.send(EntityRequest(entity, fighter.name.value)) }
        // The app that is already starting will find this request too
        if (isSent && isStarting) return
        if (isSent && isOpenOrOpens()) return
        showMessage(
            "Der Dungeon Master Manager konnte nicht geöffnet werden",
            "Öffne ihn einmal selbst. Danach klappt es auch von hier."
        )
    }

    /** Asks the Dungeon Master Manager for more fighters or prepared fights. */
    suspend fun requestFighters(kind: WindowKind = WindowKind.REINFORCEMENTS) {
        val groups = if (kind == WindowKind.REINFORCEMENTS) {
            GroupManager.groups.map { group ->
                Team(group.name.value, "#%06X".format(group.color.value.toArgb() and 0xFFFFFF))
            }
        } else emptyList()
        val isSent = send { exchange.send(FighterRequest(campaignPath(), groups, kind)) }
        if (isSent && isStarting) return
        if (isSent) {
            val running = withContext(Dispatchers.IO) { runCatching { exchange.isRunning(ExchangeApp.DUNGEON_MASTER_MANAGER) }.getOrDefault(false) }
            if (running) return
            Notices.show("Der Dungeon Master Manager wird geöffnet…")
            if (isOpenOrOpens()) return
        }
        showMessage(
            "Der Dungeon Master Manager konnte nicht geöffnet werden",
            "Öffne ihn einmal selbst. Danach klappt es auch von hier."
        )
    }

    /** Calls [onSent] as soon as [result] is safely stored, even if the other app cannot be opened. */
    suspend fun finish(result: FightResult, onSent: () -> Unit) {
        if (!send { exchange.send(result) }) {
            showMessage("Das Ergebnis konnte nicht gespeichert werden", "Der Kampf ist noch hier. Versuche es noch einmal.")
            return
        }
        onSent()
        if (isStarting || isOpenOrOpens()) {
            showMessage("Das Ergebnis wurde an den Dungeon Master Manager geschickt", result.name)
        } else {
            showMessage("Das Ergebnis wartet auf den Dungeon Master Manager", "Er konnte nicht geöffnet werden. Öffne ihn selbst, dann übernimmt er es.")
        }
    }

    private suspend fun send(write: () -> Unit): Boolean = try {
        withContext(Dispatchers.IO) { write() }
        true
    } catch (e: IOException) {
        e.printStackTrace()
        false
    }

    private suspend fun isOpenOrOpens(): Boolean = try {
        isStarting = true
        withContext(Dispatchers.IO) { exchange.ensureRunning(ExchangeApp.DUNGEON_MASTER_MANAGER, timeoutMs) }
    } catch (e: IOException) {
        e.printStackTrace()
        false
    } finally {
        isStarting = false
    }

    private suspend fun showMessage(title: String, text: String) {
        // Must not replace a question that was opened in the meantime
        while (Overlay.isActive) delay(200)
        Overlay.showMessageOverlay(title, text)
    }
}

val dungeonMasterLink = DungeonMasterLink()
