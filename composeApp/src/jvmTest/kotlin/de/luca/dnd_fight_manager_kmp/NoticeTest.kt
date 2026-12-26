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

    @Test
    fun conditionEffectAppliesEachTurnOnceAndStopsWhenOver() {
        fighter("A", hp = 20)
        val b = fighter("B", hp = 20)
        b.conditions.value = listOf(conditionFor("Brennend", 2, isTurnOver = false, effect = ConditionEffect(false, 5)))

        advanceTurn()
        assertEquals(15, b.stats.value.hp)
        assertEquals(1, FightLog.entries.size)
        assertEquals(listOf("B: 5 Schaden (Brennend)"), Notices.all.map { it.text })

        GroupManager.previousTurn()
        advanceTurn()
        assertEquals(15, b.stats.value.hp)
        assertEquals(1, FightLog.entries.size)

        advanceTurn() // B -> A (round 2)
        advanceTurn() // A -> B (round 2)
        assertEquals(10, b.stats.value.hp)

        advanceTurn() // B -> A (round 3), condition ends
        advanceTurn() // A -> B (round 3), condition is over
        assertEquals(10, b.stats.value.hp)
        assertTrue((b.conditions.value.single().remaining(isTurnOver = false) ?: 0) <= 0)

        FightLog.undo()
        assertEquals(15, b.stats.value.hp)
    }

    @Test
    fun multipleEffectsUndoTogetherAndLethalEffectKeepsTurn() {
        fighter("A", hp = 20)
        val b = fighter("B", hp = 10, maxHp = 20)
        b.conditions.value = listOf(
            Condition("Brennend", null, ConditionEffect(false, 5)),
            Condition("Regeneration", null, ConditionEffect(true, 3))
        )

        advanceTurn()
        assertEquals(8, b.stats.value.hp)
        FightLog.undo()
        assertEquals(10, b.stats.value.hp)

        clear()
        fighter("A", hp = 20)
        val c = fighter("C", hp = 20, skip = true)
        c.conditions.value = listOf(Condition("Feuer", null, ConditionEffect(false, 30)))

        advanceTurn()
        assertEquals(0, c.stats.value.hp)
        assertTrue(Notices.all.any { "Bei 0 TP" in it.text })
        assertSame(c, FightLog.currentFighter)
    }

    @Test
    fun fullHpHealingRolledEffectsAndDefeatedFightersBehaveCorrectly() {
        fighter("A", hp = 20)
        val full = fighter("Full", hp = 20, maxHp = 20)
        full.conditions.value = listOf(Condition("Regeneration", null, ConditionEffect(true, 10)))
        val rolled = fighter("Rolled", hp = 20)
        rolled.conditions.value = listOf(Condition("Brennend", null, ConditionEffect(false, null)))
        val dead = fighter("Dead", hp = 0, maxHp = 10, skip = true)
        dead.conditions.value = listOf(Condition("Regeneration", null, ConditionEffect(true, 5)))

        advanceTurn() // -> Full
        assertTrue(FightLog.entries.isEmpty())
        assertTrue(Notices.all.isEmpty())

        advanceTurn() // -> Rolled
        assertTrue(FightLog.entries.isEmpty())
        assertEquals(1, Notices.all.size)
        assertEquals("Rolled: Schaden würfeln (Brennend)", Notices.all.single().text)
        assertNotNull(Notices.all.single().button)
        assertTrue(Notices.all.single().isForTurn)

        advanceTurn() // -> A (Dead skipped); turn notice closed
        assertTrue(Notices.all.isEmpty())
        assertEquals(0, dead.stats.value.hp)
    }

    @Test
    fun endOfTurnEffectsApplyBeforeNextTurnAndUndoSeparatelyFromNextBegin() {
        val a = fighter("A", hp = 20)
        val b = fighter("B", hp = 20)
        a.conditions.value = listOf(conditionFor("Brennend", 1, isTurnOver = false, effect = ConditionEffect(false, 5, atEnd = true)))

        advanceTurn()
        assertEquals(15, a.stats.value.hp)
        assertSame(b, FightLog.currentFighter)
        assertEquals(0, a.conditions.value.single().remaining(isTurnOver = true))

        GroupManager.previousTurn()
        advanceTurn()
        assertEquals(15, a.stats.value.hp)

        // A with D5E and B with D3: two messages, two separate undo steps
        clear()
        val x = fighter("A", hp = 20)
        val y = fighter("B", hp = 20)
        x.conditions.value = listOf(Condition("Glut", null, ConditionEffect(false, 5, atEnd = true)))
        y.conditions.value = listOf(Condition("Gift", null, ConditionEffect(false, 3, atEnd = false)))

        advanceTurn()
        assertEquals(15, x.stats.value.hp)
        assertEquals(17, y.stats.value.hp)
        assertEquals(2, Notices.all.size)

        FightLog.undo()
        assertEquals(20, y.stats.value.hp)
        assertEquals(15, x.stats.value.hp)

        FightLog.undo()
        assertEquals(20, x.stats.value.hp)
    }

    @Test
    fun lethalEndEffectAdvancesToNextAndSingleFighterGetsBothEffects() {
        val a = fighter("A", hp = 5, maxHp = 5, skip = true)
        val b = fighter("B", hp = 20)
        a.conditions.value = listOf(Condition("Gift", null, ConditionEffect(false, 5, atEnd = true)))

        advanceTurn()
        assertEquals(0, a.stats.value.hp)
        assertSame(b, FightLog.currentFighter)

        clear()
        val solo = fighter("Solo", hp = 20)
        solo.conditions.value = listOf(
            Condition("Anfang", null, ConditionEffect(false, 2, atEnd = false)),
            Condition("Ende", null, ConditionEffect(false, 3, atEnd = true))
        )
        advanceTurn()
        assertEquals(15, solo.stats.value.hp)
    }

    @Test
    fun roundEventOffersWaitingListButtonOnlyWhenSomeoneWaitsAndKeepsMessage() {
        fighter("A")
        GroupManager.notepad = "Runde 2: Wachen kommen"

        // Nobody waits -> no button
        advanceTurn()
        assertEquals(2, GroupManager.currentRound)
        assertNull(Notices.all.single().button)

        // Someone waits -> button opens waiting list and keeps the message
        clear()
        fighter("A")
        GroupManager.notepad = "Runde 2: Wachen kommen"
        WaitingList.add("Wachen", Color(0xFF3B82F6), listOf(Fighter(mutableStateOf("Wache 1"))))

        advanceTurn()
        val notice = Notices.all.single()
        assertEquals("Runde 2: Wachen kommen", notice.text)
        assertEquals("Warteliste", notice.button?.label)
        assertEquals(false, notice.button?.closes)

        UiDriver.run(content = { App(mutableStateOf("x")) }) {
            waitForText("Runde 2: Wachen kommen")
            clickLast("Warteliste")
            waitFor("waiting list opened") { Overlay.isActive }
            waitForText("Wache 1")
            assertEquals(listOf("Runde 2: Wachen kommen"), Notices.all.map { it.text })
        }
    }

    @Test
    fun effectsApplyAgainAfterSettingRoundBack() {
        fighter("A", hp = 100)
        val b = fighter("B", hp = 100)
        b.conditions.value = listOf(
            Condition("Brennend", null, ConditionEffect(false, 5, atEnd = false)),
            Condition("Glut", null, ConditionEffect(false, 1, atEnd = true))
        )

        repeat(8) { advanceTurn() }
        assertEquals(5, GroupManager.currentRound)
        assertEquals(76, b.stats.value.hp)

        repeat(4) { GroupManager.previousRound() }
        assertEquals(1, GroupManager.currentRound)

        repeat(4) { advanceTurn() }
        assertEquals(64, b.stats.value.hp)
    }

    @Test
    fun concentrationCheckTriggersWithCorrectDcAndSkipsAtZeroHp() {
        assertEquals(10, concentrationDc(8))
        assertEquals(10, concentrationDc(20))
        assertEquals(15, concentrationDc(30))

        val mira = fighter("Mira", hp = 50, maxHp = 50, skip = false)
        mira.conditions.value = listOf(Condition("Konzentration (Segen)", null))

        applyAmount(ActionMode.DAMAGE, null, 8, listOf(mira to Share.FULL))
        assertEquals(listOf("Mira: Konzentrationswurf (SG 10)"), Notices.all.map { it.text })

        Notices.clear()
        applyAmount(ActionMode.DAMAGE, null, 30, listOf(mira to Share.FULL))
        assertEquals(listOf("Mira: Konzentrationswurf (SG 15)"), Notices.all.map { it.text })

        // Lethal hit drops to 0 HP -> no concentration reminder
        Notices.clear()
        applyAmount(ActionMode.DAMAGE, null, 20, listOf(mira to Share.FULL))
        assertEquals(0, mira.stats.value.hp)
        assertTrue(Notices.all.none { "Konzentrationswurf" in it.text })

        // Automatic condition damage also triggers concentration reminder
        clear()
        fighter("A", hp = 20)
        val caster = fighter("Caster", hp = 40, maxHp = 40, skip = false)
        caster.conditions.value = listOf(
            Condition("konzentration", null),
            Condition("Brennend", null, ConditionEffect(false, 24))
        )
        advanceTurn()
        assertTrue(Notices.all.any { it.text == "Caster: Konzentrationswurf (SG 12)" })
    }

    @Test
    fun conditionExpirationAndRoundEventsLogOnceWithoutDuplication() {
        val goblin = fighter("Goblin", hp = 20)
        fighter("B", hp = 20)
        GroupManager.notepad = "Runde 2: Wachen kommen"
        goblin.conditions.value = listOf(conditionFor("Vergiftet", 1, isTurnOver = false))

        // Condition expires on advanceTurn -> logged once
        advanceTurn()
        assertEquals(listOf("Goblin: Vergiftet vorbei"), FightLog.entries.map { it.event.describe() })
        assertNull(FightLog.undoable)

        // Going back and advancing again does not duplicate
        GroupManager.previousTurn()
        advanceTurn()
        assertEquals(1, FightLog.entries.size)

        // Advancing to round 2 logs round event once
        advanceTurn()
        assertEquals(
            listOf("Goblin: Vergiftet vorbei", "Notiz: Runde 2: Wachen kommen"),
            FightLog.entries.map { it.event.describe() }
        )

        // Going back a round and advancing again does not duplicate
        GroupManager.previousTurn()
        advanceTurn()
        assertEquals(2, FightLog.entries.size)
    }

    @Test
    fun rolledConditionEffectEintragenLogsConditionCause() {
        fighter("A", hp = 20)
        val b = fighter("B", hp = 20)
        b.conditions.value = listOf(Condition("Brennend", null, ConditionEffect(false, null)))

        UiDriver.run(content = { App(mutableStateOf("x")) }) {
            advanceTurn()
            waitForText("B: Schaden würfeln (Brennend)")
            clickLast("Eintragen")
            waitFor("overlay open") { Overlay.isActive }
            type("7")
            press(Key.Enter)
            waitFor("overlay closed") { !Overlay.isActive }
            assertEquals("B: 7 Schaden (Brennend), TP 13/20", FightLog.entries.single().event.describe())
        }
    }
}
