package de.luca.dnd_fight_manager_kmp

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import de.luca.dnd_exchange.CombatStats
import de.luca.dnd_exchange.FightEventKind
import kotlinx.coroutines.delay
import kotlin.test.*

class WaitingListTest {
    @BeforeTest
    @AfterTest
    fun clear() {
        GroupManager.deleteEverything()
        GroupManager.fighters.clear()
        GroupManager.currentIndex = 0
        GroupManager.currentRound = 1
        GroupManager.notepad = ""
        WaitingList.clear()
        Overlay.closeOverlay()
        FightLog.clear()
        Notices.clear()
    }

    private fun fighter(name: String, hp: Int? = 20, maxHp: Int? = 20) =
        Fighter(
            mutableStateOf(name),
            stats = mutableStateOf(CombatStats(maxHp = maxHp, hp = hp))
        )

    @Test
    fun joiningAddsToEndKeepsTurnAndReusesGroup() {
        val a = fighter("A").also(GroupManager.freeGroup.value::addFighter)
        val b = fighter("B").also(GroupManager.freeGroup.value::addFighter)
        GroupManager.currentIndex = 1 // B has the turn

        val c = fighter("C")
        val d = fighter("D")
        val color = Color(0xFF3B82F6)
        WaitingList.add("Wachen", color, listOf(c, d))
        assertEquals(2, WaitingList.count)

        WaitingList.join(listOf(c))
        assertEquals(listOf("A", "B", "C"), GroupManager.fighters.map { it.name.value })
        assertSame(b, FightLog.currentFighter)
        val group = GroupManager.groups.single { it.name.value == "Wachen" }
        assertEquals(color, group.color.value)
        assertSame(group, c.group.value)
        assertEquals(1, WaitingList.count)
        assertEquals(listOf("Dazugekommen: C"), Notices.all.map { it.text })
        assertEquals(listOf(FightEventKind.JOINED), FightLog.entries.map { it.event.kind })

        WaitingList.join(listOf(d))
        assertEquals(listOf("A", "B", "C", "D"), GroupManager.fighters.map { it.name.value })
        assertSame(group, d.group.value)
        assertEquals(0, WaitingList.count)
        assertTrue(WaitingList.groups.isEmpty())
        assertNotNull(a)
    }

    @Test
    fun sendToWaitKeepsTurnAndHpAndUndoRestoresFighter() {
        val a = fighter("A", hp = 7, maxHp = 20).also(GroupManager.freeGroup.value::addFighter)
        val b = fighter("B").also(GroupManager.freeGroup.value::addFighter)
        GroupManager.currentIndex = 1 // B has the turn

        WaitingList.sendToWait(a)
        assertEquals(listOf("B"), GroupManager.fighters.map { it.name.value })
        assertSame(b, FightLog.currentFighter)
        assertEquals(1, WaitingList.count)
        val waitingA = WaitingList.groups.single().fighters.single()
        assertSame(a, waitingA)
        assertEquals(7, waitingA.stats.value.hp)
        assertEquals(20, waitingA.stats.value.maxHp)

        FightLog.undo()
        assertEquals(listOf("A", "B"), GroupManager.fighters.map { it.name.value })
        assertSame(b, FightLog.currentFighter)
        assertEquals(0, WaitingList.count)
        assertTrue(WaitingList.groups.isEmpty())
    }

    @Test
    fun undoAfterRejoiningDoesNotDuplicateFighter() {
        val a = fighter("A").also(GroupManager.freeGroup.value::addFighter)
        fighter("B").also(GroupManager.freeGroup.value::addFighter)

        WaitingList.sendToWait(a)
        WaitingList.join(listOf(a))
        FightLog.undo()

        assertEquals(1, GroupManager.fighters.count { it === a })
        assertEquals(0, WaitingList.count)
    }

    @Test
    fun joiningAndImmediatelySendingToWaitInRoundTwoLeavesNoLogEntries() {
        fighter("A").also(GroupManager.freeGroup.value::addFighter)
        GroupManager.currentRound = 2
        val c = fighter("C")
        WaitingList.add("Wachen", Color.Red, listOf(c))

        WaitingList.join(listOf(c))
        assertEquals(1, FightLog.entries.size)

        WaitingList.sendToWait(c)
        assertTrue(FightLog.entries.isEmpty())
    }

    @Test
    fun uiEmptyWaitingListOpensWithAltW() {
        UiDriver.run(content = { App(mutableStateOf("x")) }) {
            press(Key.W, alt = true)
            waitForText("Niemand wartet.")
            assertTrue(isShown("Aus dem Kampf auf die Warteliste"))
        }
    }

    @Test
    fun uiBringInOneAndAllClosesWindow() {
        WaitingList.add("Wachen", Color(0xFF3B82F6), listOf(fighter("Goblin 3"), fighter("Goblin 4")))
        WaitingList.add("Bosse", Color(0xFFEF4444), listOf(fighter("Hauptmann")))

        UiDriver.run(content = { App(mutableStateOf("x")) }) {
            press(Key.W, alt = true)
            waitForText("Wachen (2)")
            assertTrue(isShown("Bosse (1)"))

            click("Dazuholen", index = 0)
            waitFor("Goblin 3 joined") { GroupManager.fighters.any { it.name.value == "Goblin 3" } }
            assertTrue(Overlay.isActive)

            click("Alle dazuholen", index = 0)
            waitFor("Goblin 4 joined") { GroupManager.fighters.any { it.name.value == "Goblin 4" } }
            assertTrue(Overlay.isActive)

            click("Alle dazuholen", index = 0)
            waitFor("overlay closed") { !Overlay.isActive }
            assertEquals(listOf("Goblin 3", "Goblin 4", "Hauptmann"), GroupManager.fighters.map { it.name.value })
        }
    }

    @Test
    fun uiInitiativeStaysOnRightFighterAndSurvivesJoiningAndSaveLoad() {
        val f1 = fighter("Goblin 1").also { it.initiative.value = 0 }
        val f2 = fighter("Goblin 2").also { it.initiative.value = 0 }
        WaitingList.add("Wachen", Color(0xFF3B82F6), listOf(f1, f2))

        UiDriver.run(content = { App(mutableStateOf("x")) }) {
            press(Key.W, alt = true)
            waitForText("Goblin 2")

            click("0", index = 1)
            delay(100)
            frames()
            type("12")
            frames()
            assertEquals(12, f2.initiative.value)

            click("Dazuholen", index = 0)
            waitFor("Goblin 1 joined") { GroupManager.fighters.any { it.name.value == "Goblin 1" } }
            assertTrue(isShown("12"))
            assertEquals(12, f2.initiative.value)

            val saved = Data.fightAsText(Data.turnAndOrderLines())
            click("Dazuholen", index = 0)
            waitFor("overlay closed") { !Overlay.isActive }
            assertEquals(12, GroupManager.fighters.first { it.name.value == "Goblin 2" }.initiative.value)

            clear()
            Data.restoreFromLines(saved.lines())
            assertEquals(12, WaitingList.groups.single().fighters.single().initiative.value)
        }
    }

    @Test
    fun uiTwelveWaitingFightersKeepBottomButtonVisible() {
        val fighters = (1..12).map { i ->
            Fighter(
                mutableStateOf("Goblin $i"),
                initiative = mutableStateOf(0),
                stats = mutableStateOf(CombatStats(armorClass = 15, maxHp = 7, hp = 7))
            )
        }
        WaitingList.add("Wachen", Color(0xFF3B82F6), fighters)
        fighter("Mira").also(GroupManager.freeGroup.value::addFighter)

        UiDriver.run(content = { App(mutableStateOf("x")) }) {
            press(Key.W, alt = true)
            waitForText("Wachen (12)")
            screenshot("waiting-list-12")
            val buttonBounds = boundsOf("Aus dem Kampf auf die Warteliste")
            assertTrue(buttonBounds.bottom <= 563f, "Bottom button cut off: $buttonBounds")
        }
    }
}
