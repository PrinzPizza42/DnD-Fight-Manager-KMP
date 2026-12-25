package de.luca.dnd_fight_manager_kmp

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.text.AnnotatedString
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

    @Test
    fun roundEventsParseCorrectlyAndTriggerOnlyWhenRoundAdvances() {
        val notes = """
            runde 5 : A
            Runde 50: B
            In Runde 5: C
            Runde 5: D
            Runde 1: Ignoriert
        """.trimIndent()

        assertEquals(listOf("Runde 5: A", "Runde 5: D"), eventsOf(notes, 5))
        assertEquals(emptyList(), eventsOf(notes, 1))

        fighter("A")
        fighter("B")
        GroupManager.notepad = notes
        GroupManager.currentRound = 4

        // Advancing within round 4 shows nothing
        advanceTurn()
        assertTrue(Notices.all.isEmpty())

        // Advancing into round 5 shows sticky non-error notice
        advanceTurn()
        val notice = Notices.all.single()
        assertTrue(notice.isSticky)
        assertFalse(notice.isError)
        assertEquals("Runde 5: A\nRunde 5: D", notice.text)
    }

    @Test
    fun stickyAndErrorNoticesAreNotPushedOutByTransientOnes() {
        Notices.show("E", isSticky = true)
        Notices.show("m0")
        Notices.show("m1")
        Notices.show("m2")
        assertEquals(listOf("E", "m1", "m2"), Notices.all.map { it.text })

        Notices.clear()
        Notices.show("E", isError = true)
        Notices.show("m0")
        Notices.show("m1")
        Notices.show("m2")
        assertEquals(listOf("E", "m1", "m2"), Notices.all.map { it.text })
    }

    @Test
    fun markEventsHighlightsUpcomingAndPastRecognisedLines() {
        val text = "Runde 5: A\nRunde5: B\nRunde 1: C\nrunde 2 : D\nRunde 7:"
        val marked = markEvents(AnnotatedString(text), currentRound = 3)

        assertEquals(text, marked.text)
        assertEquals(2, marked.spanStyles.size)

        val first = marked.spanStyles[0]
        assertEquals(0, first.start)
        assertEquals(10, first.end)
        assertEquals(Color(0xFFD1C4E9), first.item.background)
        assertEquals(Color.Black, first.item.color)

        val fourthStart = text.indexOf("runde 2 : D")
        val second = marked.spanStyles[1]
        assertEquals(fourthStart, second.start)
        assertEquals(fourthStart + "runde 2 : D".length, second.end)
        assertEquals(Color(0xFFE0E0E0), second.item.background)
        assertEquals(Color.DarkGray, second.item.color)
    }

    @Test
    fun forTurnNoticeCanBePushedOutWhileStickyStays() {
        Notices.show("Sticky", isSticky = true)
        Notices.show("Turn", isForTurn = true)
        Notices.show("m1")
        Notices.show("m2")
        assertEquals(listOf("Sticky", "m1", "m2"), Notices.all.map { it.text })
    }

    @Test
    fun noticeButtonRunsClosesOptionalAndHidesWhileOverlayIsOpen() {
        fighter("Mira", hp = 20)
        var clicks = 0
        var stayClicks = 0
        UiDriver.run(content = { App(mutableStateOf("x")) }) {
            Notices.show("Mit Knopf", button = NoticeButton("Ausführen", { clicks++ }), isForTurn = true)
            waitForText("Mit Knopf")
            assertTrue(isShown("Ausführen"))
            assertTrue(isShown("Schließen"))

            // Hidden while an overlay is open
            press(Key.A, alt = true)
            waitForText("Schaden zufügen")
            assertFalse(isShown("Ausführen"))
            press(Key.Escape)
            waitFor("overlay closed") { !Overlay.isActive }
            waitForText("Ausführen")

            clickLast("Ausführen")
            waitFor("notice closed") { Notices.all.isEmpty() }
            assertEquals(1, clicks)

            Notices.show("Bleibt", button = NoticeButton("Weiter", { stayClicks++ }, closes = false), isForTurn = true)
            waitForText("Weiter")
            clickLast("Weiter")
            frames()
            assertEquals(1, stayClicks)
            assertEquals(listOf("Bleibt"), Notices.all.map { it.text })
        }
    }
}
