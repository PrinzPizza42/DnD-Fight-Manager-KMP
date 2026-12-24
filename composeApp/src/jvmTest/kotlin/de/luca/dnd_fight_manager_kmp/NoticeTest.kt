package de.luca.dnd_fight_manager_kmp

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.input.key.Key
import de.luca.dnd_exchange.CombatStats
import kotlin.test.*

class NoticeTest {
    @BeforeTest
    @AfterTest
    fun clear() {
        GroupManager.deleteEverything()
        GroupManager.fighters.clear()
        GroupManager.currentIndex = 0
        GroupManager.currentRound = 1
        GroupManager.notepad = ""
        Overlay.closeOverlay()
        FightLog.clear()
        Notices.clear()
    }

    private fun fighter(name: String, hp: Int? = 20, maxHp: Int? = hp, skip: Boolean = true) =
        Fighter(
            mutableStateOf(name),
            stats = mutableStateOf(CombatStats(maxHp = maxHp, hp = hp)),
            skipWhenDown = mutableStateOf(skip)
        ).also(GroupManager.freeGroup.value::addFighter)

    @Test
    fun advanceTurnReportsEndingConditionsAndSkipsDefeated() {
        val a = fighter("A")
        val b = fighter("B")
        val defeated = fighter("C", hp = 0, maxHp = 10, skip = true)
        FightLog.addCondition(a, conditionFor("Blind", 1, isTurnOver = false), 1)
        FightLog.addCondition(defeated, conditionFor("Taub", 1, isTurnOver = false), 1)

        advanceTurn()
        assertEquals(listOf("Blind ist vorbei: A"), Notices.all.map { it.text })

        Notices.clear()
        advanceTurn()
        assertTrue(Notices.all.isEmpty())
        assertSame(a, FightLog.currentFighter)
        assertNotNull(b)
    }

    @Test
    fun noticesKeepAtMostThreeMessages() {
        Notices.show("Eins")
        Notices.show("Zwei")
        Notices.show("Drei")
        Notices.show("Vier")
        assertEquals(listOf("Zwei", "Drei", "Vier"), Notices.all.map { it.text })
    }

    @Test
    fun clearAllMenuItemAsksForConfirmation() {
        fighter("Ork")
        UiDriver.run(content = { App(mutableStateOf("x")) }) {
            click("Extra Funktionen")
            clickLast("Kämpfer- und Gruppenliste leeren")
            waitForText("Wirklich alles löschen?")
            assertEquals(1, GroupManager.fighters.size)
        }
    }

    @Test
    fun saveReportsSuccessAndFailure() {
        fighter("Ork")
        assertFalse(Data.save("a/b"))
        assertTrue(Notices.all.last().isError)
        assertTrue(Notices.all.last().text.startsWith("Speichern fehlgeschlagen:"))

        Notices.clear()
        assertTrue(Data.save("ok"))
        assertFalse(Notices.all.single().isError)
        assertEquals("Gespeichert: ok", Notices.all.single().text)
    }

    @Test
    fun fallenNoticeUndoesAndKeepsShortcutsWorking() {
        fighter("Ork", hp = 5, maxHp = 5)
        UiDriver.run(content = { App(mutableStateOf("x")) }) {
            click("Zahl")
            type("9")
            press(Key.Enter)
            waitForText("Ork ist bei 0 TP")

            clickLast("Rückgängig")
            waitForText("TP 5/5")
            waitForText("Rückgängig gemacht")

            press(Key.F, alt = true)
            waitFor("new fighter") { GroupManager.fighters.size == 2 }
        }
    }

    @Test
    fun undoButtonDisappearsAfterAnotherAction() {
        fighter("Ork", hp = 5, maxHp = 5)
        fighter("A", hp = 20, maxHp = 20)
        UiDriver.run(content = { App(mutableStateOf("x")) }) {
            click("Zahl", index = 0)
            type("9")
            press(Key.Enter)
            waitForText("Ork ist bei 0 TP")
            assertTrue(isShown("Rückgängig"))

            click("Zahl", index = 1)
            type("3")
            press(Key.Enter)
            waitForText("TP 17/20")
            assertFalse(isShown("Rückgängig"))
        }
    }
}
