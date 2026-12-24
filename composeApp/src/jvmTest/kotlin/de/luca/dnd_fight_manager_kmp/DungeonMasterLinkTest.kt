package de.luca.dnd_fight_manager_kmp

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import de.luca.dnd_exchange.*
import kotlinx.coroutines.*
import java.io.File
import java.nio.file.Files
import kotlin.test.*

class DungeonMasterLinkTest {
    private val root: File = Files.createTempDirectory("link").toFile()
    private val exchange = ExchangeFolder(root)
    private val link = DungeonMasterLink(exchange, timeoutMs = 3_000)
    private val goblin = Fighter(mutableStateOf("Goblin 2"), entity = EntityRef("7", "/p"))

    @BeforeTest
    fun clear() {
        GroupManager.deleteEverything()
        GroupManager.fighters.clear()
        Overlay.closeOverlay()
        Notices.clear()
    }

    @AfterTest
    fun tearDown() {
        clear()
        root.deleteRecursively()
    }

    @Test
    fun theRunningAppGetsTheEntity() = runBlocking {
        exchange.markRunning(ExchangeApp.DUNGEON_MASTER_MANAGER)!!.use {
            link.open(goblin)
            link.open(Fighter())
        }
        assertEquals(listOf(EntityRequest(EntityRef("7", "/p"), "Goblin 2")), exchange.takeEntityRequests())
        assertFalse(Overlay.isActive)
    }

    @Test
    fun aFailureIsReportedAfterOpenQuestions() = runBlocking {
        Overlay.showDeleteEverythingOverlay()
        val question = Overlay.activeOverlay.value
        val opening = launch { link.open(goblin) }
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
        val first = launch { link.open(goblin) }
        withTimeout(2_000) { while (!link.isStarting) delay(10) }
        withTimeout(1_000) { link.open(goblin) }
        first.join()
        assertFalse(link.isStarting)
        assertEquals(1, root.listFiles()!!.count { it.name.startsWith("started") })
        assertEquals(2, exchange.takeEntityRequests().size)
    }

    private val result = FightResult("x", "2026-12-23T20:15", 1, null, "", emptyList(), emptyList())

    @Test
    fun aResultIsStoredEvenIfTheOtherAppCannotBeOpened() = runBlocking {
        var isSent = false
        link.finish(result) { isSent = true }
        assertTrue(isSent && Overlay.isActive)
        assertEquals(result, exchange.waitingResults().single().result.getOrThrow())
    }

    @Test
    fun aResultThatCannotBeStoredKeepsTheFight() = runBlocking {
        File(root, "results").writeText("in the way")
        link.finish(result) { fail("not sent") }
        assertTrue(Overlay.isActive)
    }

    @OptIn(kotlin.uuid.ExperimentalUuidApi::class)
    @Test
    fun requestFightersSendsCampaignPathAndGroupColors() = runBlocking {
        GroupManager.campaignPath = "/p/kampagne"
        GroupManager.add(Group(name = mutableStateOf("Gegner"), color = mutableStateOf(Color.Red)))
        GroupManager.add(Group(name = mutableStateOf("Helden"), color = mutableStateOf(Color(0xFF112233))))

        exchange.markRunning(ExchangeApp.DUNGEON_MASTER_MANAGER)!!.use {
            link.requestFighters()
        }

        assertEquals(
            listOf(
                FighterRequest(
                    projectPath = "/p/kampagne",
                    groups = listOf(Team("Gegner", "#FF0000"), Team("Helden", "#112233")),
                    kind = WindowKind.REINFORCEMENTS
                )
            ),
            exchange.takeFighterRequests()
        )
        assertFalse(Overlay.isActive)
    }

    @Test
    fun preparedFightsRequestSendsCampaignPathOrNull() = runBlocking {
        exchange.markRunning(ExchangeApp.DUNGEON_MASTER_MANAGER)!!.use {
            GroupManager.campaignPath = "/p/kampagne"
            link.requestFighters(WindowKind.PREPARED_FIGHTS)
            delay(5)
            GroupManager.campaignPath = null
            link.requestFighters(WindowKind.PREPARED_FIGHTS)
        }
        assertEquals(
            listOf(
                FighterRequest("/p/kampagne", emptyList(), WindowKind.PREPARED_FIGHTS),
                FighterRequest(null, emptyList(), WindowKind.PREPARED_FIGHTS)
            ),
            exchange.takeFighterRequests()
        )
    }

    @Test
    fun loadOverlayShowsPreparedFightsButtonWithoutAnyFiles() {
        val folder = File(System.getProperty("user.home"), "DnD-Fight-Manager-KMP")
        folder.listFiles { f -> f.isFile && f.name.endsWith(".txt") }?.forEach { it.delete() }

        UiDriver.run(content = { App(mutableStateOf("x")) }) {
            press(Key.L, alt = true)
            waitForText("Keine Dateien gefunden.")
            waitForText("Vorbereitete Kämpfe aus dem Dungeon Master Manager")
        }
    }

    @Test
    fun followSendsStartThenUpdateOnlyWhenEntityChangesAndAppIsRunning() = runBlocking {
        val g1 = Fighter(mutableStateOf("Goblin 1"), entity = EntityRef("g", "/p")).also(GroupManager.freeGroup.value::addFighter)
        val g2 = Fighter(mutableStateOf("Goblin 2"), entity = EntityRef("g", "/p")).also(GroupManager.freeGroup.value::addFighter)
        val ork = Fighter(mutableStateOf("Ork"), entity = EntityRef("o", "/p")).also(GroupManager.freeGroup.value::addFighter)
        val local = Fighter(mutableStateOf("Ohne Entity")).also(GroupManager.freeGroup.value::addFighter)

        exchange.markRunning(ExchangeApp.DUNGEON_MASTER_MANAGER)!!.use {
            link.toggleFollowing()
            assertTrue(link.isFollowing)
            delay(5)
            // Same entity (second goblin) -> nothing sent
            link.follow(g2)
            // Fighter without entity -> nothing sent
            link.follow(local)
            // Different entity -> UPDATE sent
            link.follow(ork)
            assertEquals(
                listOf(
                    EntityRequest(EntityRef("g", "/p"), "Goblin 1", FollowMode.START),
                    EntityRequest(EntityRef("o", "/p"), "Ork", FollowMode.UPDATE)
                ),
                exchange.takeEntityRequests()
            )

            // Switch off -> nothing sent
            link.toggleFollowing()
            assertFalse(link.isFollowing)
            link.follow(g1)
            assertEquals(emptyList(), exchange.takeEntityRequests())

            // Switch back on
            link.toggleFollowing()
            assertTrue(link.isFollowing)
            exchange.takeEntityRequests()
        }

        // Other app closed -> nothing sent and does not start it
        link.follow(ork)
        assertEquals(emptyList(), exchange.takeEntityRequests())
        assertFalse(Overlay.isActive)
    }
}
