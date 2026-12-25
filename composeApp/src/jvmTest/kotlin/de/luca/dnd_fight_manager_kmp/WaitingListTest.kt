package de.luca.dnd_fight_manager_kmp

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.Color
import de.luca.dnd_exchange.CombatStats
import de.luca.dnd_exchange.FightEventKind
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
}
