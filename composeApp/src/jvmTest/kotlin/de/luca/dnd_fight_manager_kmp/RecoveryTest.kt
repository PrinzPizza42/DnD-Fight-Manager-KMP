package de.luca.dnd_fight_manager_kmp

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.input.key.Key
import de.luca.dnd_exchange.CombatStats
import de.luca.dnd_exchange.FightEventKind
import kotlinx.coroutines.delay
import java.io.File
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.*
import kotlin.uuid.ExperimentalUuidApi

class RecoveryTest {
    private lateinit var tempDir: Path
    private lateinit var file: Path
    private lateinit var recovery: Recovery

    @BeforeTest
    fun setUp() {
        clear()
        tempDir = Files.createTempDirectory("recovery-test")
        file = tempDir.resolve("recovery.txt")
        recovery = Recovery(file)
    }

    @AfterTest
    fun tearDown() {
        clear()
        tempDir.toFile().deleteRecursively()
    }

    private fun clear() {
        GroupManager.deleteEverything()
        GroupManager.fighters.clear()
        GroupManager.currentIndex = 0
        GroupManager.currentRound = 1
        GroupManager.currentListName.value = "encounter_1"
        GroupManager.notepad = ""
        Overlay.closeOverlay()
        FightLog.clear()
        Notices.clear()
    }

    @OptIn(ExperimentalUuidApi::class)
    private fun setupFight(priorLogRound: Int? = null) {
        val g1 = Group(mutableStateOf("G1"))
        val g2 = Group(mutableStateOf("G2"))
        GroupManager.addAll(listOf(g1, g2))

        val a = Fighter(mutableStateOf("A"), stats = mutableStateOf(CombatStats(maxHp = 20, hp = 15))).also(g1::addFighter)
        val b = Fighter(mutableStateOf("B"), stats = mutableStateOf(CombatStats(maxHp = 20, hp = 20))).also(g2::addFighter)
        val c = Fighter(mutableStateOf("C"), stats = mutableStateOf(CombatStats(maxHp = 20, hp = 20))).also(g2::addFighter)

        // Order C, A, B (different from group order A, B, C)
        GroupManager.fighters.clear()
        GroupManager.fighters.addAll(listOf(c, a, b))

        if (priorLogRound != null) {
            FightLog.restore(priorLogRound, emptyList())
        }
        GroupManager.currentRound = 4
        GroupManager.currentIndex = 2 // B has the turn
        GroupManager.currentListName.value = "Wald"
        GroupManager.campaignPath = "/tmp/kampagne"
        GroupManager.notepad = "Erste Zeile\nTurn:9"

        // A is at index 1 (< currentIndex 2, so isTurnOver = true), B is at index 2 (isTurnOver = false)
        FightLog.addCondition(a, conditionFor("Blind", 2, isTurnOver = true), 2)
        FightLog.addCondition(b, conditionFor("Taub", 1, isTurnOver = false), 1)
        FightLog.changeStats(a, FightEventKind.DAMAGE, 5, a.stats.value.damage(5), source = b)
    }

    @Test
    fun textAndRestorePreserveOrderTurnRoundConditionsLogAndNotes() {
        setupFight()
        val expectedRound = FightLog.round
        val expectedEvents = FightLog.entries.map { it.event }
        val saved = assertNotNull(recovery.text())

        clear()
        recovery.restore(saved.lines())

        assertEquals(listOf("C", "A", "B"), GroupManager.fighters.map { it.name.value })
        assertEquals(2, GroupManager.currentIndex)
        assertEquals(4, GroupManager.currentRound)
        assertEquals("Wald", GroupManager.currentListName.value)
        assertEquals("/tmp/kampagne", GroupManager.campaignPath)
        assertEquals("Erste Zeile\nTurn:9", GroupManager.notepad)
        assertEquals(expectedRound, FightLog.round)
        assertEquals(expectedEvents, FightLog.entries.map { it.event })

        val a = GroupManager.fighters[1]
        val b = GroupManager.fighters[2]
        assertEquals(2, a.conditions.value.single().remaining(isTurnOver = true))
        assertEquals(1, b.conditions.value.single().remaining(isTurnOver = false))
    }

    @Test
    fun textAndRestorePreserveRestoredLogRoundOffset() {
        setupFight(priorLogRound = 6)
        assertEquals(9, FightLog.round)
        val saved = assertNotNull(recovery.text())

        clear()
        recovery.restore(saved.lines())

        assertEquals(4, GroupManager.currentRound)
        assertEquals(9, FightLog.round)
    }

    @Test
    fun dataSaveMatchesPreviousFormatWithoutTurnOrOrder() {
        val ork = Fighter(mutableStateOf("Ork"), stats = mutableStateOf(CombatStats(maxHp = 20, hp = 20)))
        GroupManager.freeGroup.value.addFighter(ork)
        GroupManager.notepad = "Hallo"

        assertTrue(Data.save("plain-format"))
        val folder = File(System.getProperty("user.home"), "DnD-Fight-Manager-KMP")
        val content = File(folder, "plain-format.txt").readText()
        assertFalse(content.contains("Turn:"))
        assertFalse(content.contains("Order:"))
        assertEquals(Data.fightAsText(), content)
    }

    @Test
    fun uiRecoveryAutosavesRestoresDiscardsAndDefers() {
        // 1. Add fighter -> autosaves after 1s
        UiDriver.run(content = { App(mutableStateOf("x"), recovery) }) {
            press(Key.F, alt = true)
            delay(1500)
            frames()
            assertTrue(Files.exists(file))
        }

        // 2. Empty app -> "Später (Esc)" keeps the file even after 1.5s
        clear()
        UiDriver.run(content = { App(mutableStateOf("x"), Recovery(file)) }) {
            waitForText("Der letzte Kampf ist noch da")
            clickLast("Später (Esc)")
            waitFor("closed") { !Overlay.isActive }
            delay(1500)
            frames()
            assertTrue(Files.exists(file))
        }

        // 3. Empty app -> "Wiederherstellen" shows the fighter
        clear()
        UiDriver.run(content = { App(mutableStateOf("x"), Recovery(file)) }) {
            waitForText("Der letzte Kampf ist noch da")
            clickLast("Wiederherstellen")
            waitForText("Fighter-0")
            assertEquals(listOf("Fighter-0"), GroupManager.fighters.map { it.name.value })
        }

        // 4. Empty app -> "Verwerfen" deletes the file
        clear()
        UiDriver.run(content = { App(mutableStateOf("x"), Recovery(file)) }) {
            waitForText("Der letzte Kampf ist noch da")
            clickLast("Verwerfen")
            waitFor("closed") { !Overlay.isActive }
            assertFalse(Files.exists(file))
        }
    }

    @Test
    fun damagedRecoveryFileShowsErrorAndMovesFile() {
        Files.writeString(file, "kaputt", Charsets.UTF_8)
        recovery.restore(listOf("kaputt"))

        assertTrue(Notices.all.any { it.isError && it.text == "Der letzte Kampf konnte nicht gelesen werden" })
        assertTrue(Files.exists(tempDir.resolve("recovery-damaged.txt")))
        assertFalse(Files.exists(file))
    }

    @Test
    fun savedMidFightCanBeContinuedOrRestartedWithOrder() {
        setupFight()
        val expectedEvents = FightLog.entries.map { it.event }
        assertTrue(Data.save("mid-fight"))
        val lines = Data.readSavedLines("mid-fight")
        assertTrue(lines.any { it.startsWith("Turn:") })
        assertTrue(lines.any { it.startsWith("Order:") })

        // Continued
        clear()
        Data.restoreFromLines(lines, fallbackName = "mid-fight", fromStart = false)
        assertEquals(listOf("C", "A", "B"), GroupManager.fighters.map { it.name.value })
        assertEquals(2, GroupManager.currentIndex)
        assertEquals(4, GroupManager.currentRound)
        assertEquals("/tmp/kampagne", GroupManager.campaignPath)
        assertEquals(4, FightLog.round)
        assertEquals(expectedEvents, FightLog.entries.map { it.event })
        assertEquals(2, GroupManager.fighters[1].conditions.value.single().remaining(isTurnOver = true))
        assertEquals(1, GroupManager.fighters[2].conditions.value.single().remaining(isTurnOver = false))

        // From start
        clear()
        Data.restoreFromLines(lines, fallbackName = "mid-fight", fromStart = true)
        assertEquals(listOf("C", "A", "B"), GroupManager.fighters.map { it.name.value })
        assertEquals(0, GroupManager.currentIndex)
        assertEquals(1, GroupManager.currentRound)
        assertEquals("/tmp/kampagne", GroupManager.campaignPath)
        assertEquals(10, GroupManager.fighters[1].stats.value.hp)
    }

    @Test
    fun conditionEffectsSurviveRestoreFromLinesInRoundTwo() {
        val a = Fighter(mutableStateOf("A"), stats = mutableStateOf(CombatStats(maxHp = 20, hp = 20))).also(GroupManager.freeGroup.value::addFighter)
        Fighter(mutableStateOf("B"), stats = mutableStateOf(CombatStats(maxHp = 20, hp = 20))).also(GroupManager.freeGroup.value::addFighter)
        GroupManager.currentRound = 2
        GroupManager.currentIndex = 1
        val effect = ConditionEffect(isHealing = false, amount = 5, atEnd = true)
        FightLog.addCondition(a, conditionFor("Brennend", 3, isTurnOver = true, effect = effect), 3)

        assertTrue(Data.save("effects-round-2"))
        val lines = Data.readSavedLines("effects-round-2")

        clear()
        Data.restoreFromLines(lines, fallbackName = "effects-round-2", fromStart = false)
        assertEquals(2, GroupManager.currentRound)
        val restored = GroupManager.fighters[0].conditions.value.single()
        assertEquals("Brennend", restored.name)
        assertEquals(3, restored.remaining(isTurnOver = true))
        assertEquals(effect, restored.effect)
    }

    @Test
    fun uiLoadMidFightAsksAndContinues() {
        Fighter(mutableStateOf("Mira"), stats = mutableStateOf(CombatStats(maxHp = 20, hp = 20))).also(GroupManager.freeGroup.value::addFighter)
        Fighter(mutableStateOf("Goblin 2"), stats = mutableStateOf(CombatStats(maxHp = 7, hp = 7))).also(GroupManager.freeGroup.value::addFighter)
        GroupManager.currentRound = 3
        GroupManager.currentIndex = 1
        assertTrue(Data.save("00-weiter-test"))

        clear()
        UiDriver.run(content = { App(mutableStateOf("x")) }) {
            press(Key.L, alt = true)
            clickLast("00-weiter-test")
            waitForText("Gespeichert in Runde 3, Goblin 2 ist am Zug")
            assertTrue(GroupManager.fighters.isEmpty())

            clickLast("Fortsetzen")
            waitFor("restored") { GroupManager.currentRound == 3 && GroupManager.currentIndex == 1 }
            assertEquals(listOf("Mira", "Goblin 2"), GroupManager.fighters.map { it.name.value })
        }
    }
}
