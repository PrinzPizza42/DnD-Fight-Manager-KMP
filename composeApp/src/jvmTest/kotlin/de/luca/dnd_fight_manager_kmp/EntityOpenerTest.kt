package de.luca.dnd_fight_manager_kmp

import androidx.compose.runtime.mutableStateOf
import de.luca.dnd_exchange.*
import kotlinx.coroutines.*
import java.io.File
import java.nio.file.Files
import kotlin.test.*

class EntityOpenerTest {
    private val root: File = Files.createTempDirectory("opener").toFile()
    private val exchange = ExchangeFolder(root)
    private val opener = EntityOpener(exchange, timeoutMs = 3_000)
    private val goblin = Fighter(mutableStateOf("Goblin 2"), entity = EntityRef("7", "/p"))

    @BeforeTest
    fun clear() = Overlay.closeOverlay()

    @AfterTest
    fun tearDown() {
        clear()
        root.deleteRecursively()
    }

    @Test
    fun theRunningAppGetsTheEntity() = runBlocking {
        exchange.markRunning(ExchangeApp.DUNGEON_MASTER_MANAGER)!!.use {
            opener.open(goblin)
            opener.open(Fighter())
        }
        assertEquals(listOf(EntityRequest(EntityRef("7", "/p"), "Goblin 2")), exchange.takeEntityRequests())
        assertFalse(Overlay.isActive)
    }

    @Test
    fun aFailureIsReportedAfterOpenQuestions() = runBlocking {
        Overlay.showDeleteEverythingOverlay()
        val question = Overlay.activeOverlay.value
        val opening = launch { opener.open(goblin) }
        delay(600)
        assertSame(question, Overlay.activeOverlay.value)
        Overlay.closeOverlay()
        withTimeout(5_000) { opening.join() }
        assertTrue(Overlay.isActive)
    }

    @Test
    fun clickingAgainWhileTheAppStartsDoesNotStartItTwice() = runBlocking {
        val java = File(System.getProperty("java.home"), "bin/java").path
        val source = File(root, "Wait.java").also { it.writeText(
            "public class Wait { public static void main(String[] a) throws Exception { " +
                "java.nio.file.Files.createTempFile(java.nio.file.Path.of(a[0]), \"started\", \"\"); Thread.sleep(20000); } }"
        ) }
        exchange.saveStartCommand(ExchangeApp.DUNGEON_MASTER_MANAGER, listOf(java, source.path, root.path), System.getenv("LD_LIBRARY_PATH"))
        val first = launch { opener.open(goblin) }
        withTimeout(2_000) { while (!opener.isStarting) delay(10) }
        withTimeout(1_000) { opener.open(goblin) }
        first.join()
        assertFalse(opener.isStarting)
        assertEquals(1, root.listFiles()!!.count { it.name.startsWith("started") })
        assertEquals(2, exchange.takeEntityRequests().size)
    }
}
