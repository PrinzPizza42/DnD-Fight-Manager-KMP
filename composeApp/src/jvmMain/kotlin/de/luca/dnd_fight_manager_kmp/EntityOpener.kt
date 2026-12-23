package de.luca.dnd_fight_manager_kmp

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import de.luca.dnd_exchange.EntityRequest
import de.luca.dnd_exchange.ExchangeApp
import de.luca.dnd_exchange.ExchangeFolder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.IOException

/** Shows the entity of a fighter in the Dungeon Master Manager. */
class EntityOpener(private val exchange: ExchangeFolder = ExchangeFolder(), private val timeoutMs: Long = 30_000) {
    /** True while the other app starts, which takes a few seconds. */
    var isStarting by mutableStateOf(false)
        private set

    /** Does nothing for fighters that were created here. */
    suspend fun open(fighter: Fighter) {
        val entity = fighter.entity ?: return
        val isSent = try {
            withContext(Dispatchers.IO) { exchange.send(EntityRequest(entity, fighter.name.value)) }
            true
        } catch (e: IOException) {
            e.printStackTrace()
            false
        }
        // The app that is already starting will find this request too
        if (isSent && isStarting) return
        val isOpen = isSent && try {
            isStarting = true
            withContext(Dispatchers.IO) { exchange.ensureRunning(ExchangeApp.DUNGEON_MASTER_MANAGER, timeoutMs) }
        } catch (e: IOException) {
            e.printStackTrace()
            false
        } finally {
            isStarting = false
        }
        if (isOpen) return

        // Must not replace a question that was opened in the meantime
        while (Overlay.isActive) delay(200)
        Overlay.showMessageOverlay(
            "Der Dungeon Master Manager konnte nicht geöffnet werden",
            "Öffne ihn einmal selbst. Danach klappt es auch von hier."
        )
    }
}

val entityOpener = EntityOpener()
