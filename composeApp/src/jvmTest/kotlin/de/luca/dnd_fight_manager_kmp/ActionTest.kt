package de.luca.dnd_fight_manager_kmp

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import de.luca.dnd_exchange.CombatStats
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import java.nio.file.Files
import kotlin.test.*

class ActionTest {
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
        Files.deleteIfExists(SavedConditions.file)
        runBlocking { SavedConditions.load() }
    }

    private fun fighter(name: String, hp: Int? = 20, maxHp: Int? = hp, group: Group = GroupManager.freeGroup.value, skip: Boolean = true) =
        Fighter(
            mutableStateOf(name),
            stats = mutableStateOf(CombatStats(maxHp = maxHp, hp = hp)),
            group = mutableStateOf(group),
            skipWhenDown = mutableStateOf(skip)
        ).also(group::addFighter)

    @Test
    fun hpButtonFlashesRedOnDamageAndNotOnInitialLoad() {
        fighter("Ork", hp = 20, maxHp = 20)
        UiDriver.run(content = { App(mutableStateOf("x")) }) {
            click("Zahl")
            type("5")
            press(Key.Enter)
            waitForText("TP 15/20")

            val bounds = boundsOf("TP 15/20")
            val sample = Offset(bounds.left - 4f, bounds.center.y)
            val during = colorAt(sample)
            val red = (during shr 16) and 0xFF
            val green = (during shr 8) and 0xFF
            assertTrue(red > green, "Expected reddish pixel, got 0x${during.toString(16)}")

            delay(1500)
            frames()
            assertEquals(0xFFFFFFFF.toInt(), colorAt(sample))
        }

        clear()
        fighter("Verwundet", hp = 10, maxHp = 20)
        UiDriver.run(content = { App(mutableStateOf("x")) }) {
            waitForText("TP 10/20")
            val bounds = boundsOf("TP 10/20")
            val sample = Offset(bounds.left - 4f, bounds.center.y)
            assertEquals(0xFFFFFFFF.toInt(), colorAt(sample))
        }
    }

    @Test
    fun shareCalculatesFullHalfAndDouble() {
        assertEquals(13, Share.FULL.of(13))
        assertEquals(6, Share.HALF.of(13))
        assertEquals(26, Share.DOUBLE.of(13))
        assertEquals(0, Share.HALF.of(1))
    }

    @Test
    fun applyAmountHandlesSharesSkipsNoHpAndUndoesTogether() {
        val mira = fighter("Mira", hp = 23)
        val a = fighter("A", hp = 20)
        val b = fighter("B", hp = 20)
        val c = fighter("C", hp = null)

        applyAmount(ActionMode.DAMAGE, mira, 13, listOf(a to Share.FULL, b to Share.HALF, c to Share.FULL))
        assertEquals(listOf(7, 14, null), listOf(a.stats.value.hp, b.stats.value.hp, c.stats.value.hp))
        assertEquals(listOf("Mira → 2 Kämpfer: 6–13 Schaden"), Notices.all.map { it.text })

        FightLog.undo()
        assertEquals(listOf(20, 20, null), listOf(a.stats.value.hp, b.stats.value.hp, c.stats.value.hp))

        Notices.clear()
        applyAmount(ActionMode.DAMAGE, mira, 5, listOf(a to Share.FULL))
        assertEquals(15, a.stats.value.hp)
        assertTrue(Notices.all.isEmpty())

        applyAmount(ActionMode.HEAL, mira, 5, listOf(a to Share.DOUBLE))
        assertEquals(20, a.stats.value.hp)
    }

    @OptIn(kotlin.uuid.ExperimentalUuidApi::class)
    @Test
    fun actionOverlayAppliesDamageToGroupWithHalfShare() {
        val goblins = Group(mutableStateOf("Goblins"))
        GroupManager.add(goblins)
        val mira = fighter("Mira", hp = 20)
        val g1 = fighter("Goblin 1", hp = 7, group = goblins)
        val g2 = fighter("Goblin 2", hp = 7, group = goblins)

        UiDriver.run(content = { App(mutableStateOf("x")) }) {
            press(Key.A, alt = true)
            clickLast("Goblins")
            waitForText("Ziele (2)")
            clickLast("voll")
            screenshot("action-3-fighters")
            type("7")
            press(Key.Enter)
            waitFor("overlay closed") { !Overlay.isActive }
            assertEquals(listOf(20, 0, 4), listOf(mira.stats.value.hp, g1.stats.value.hp, g2.stats.value.hp))
        }
    }

    @Test
    fun actionOverlayRequiresAtLeastOneTarget() {
        fighter("Mira", hp = 20)
        UiDriver.run(content = { App(mutableStateOf("x")) }) {
            press(Key.A, alt = true)
            waitForText("Ziele (0)")
            press(Key.Enter)
            waitForText("Wähle mindestens ein Ziel")
            assertTrue(Overlay.isActive)
        }
    }

    @OptIn(kotlin.uuid.ExperimentalUuidApi::class)
    @Test
    fun actionOverlayWithManyFightersAndGroupsKeepsApplyButtonVisible() {
        val groups = (1..6).map { i -> Group(mutableStateOf("Gruppe $i")).also(GroupManager::add) }
        repeat(20) { i ->
            fighter("Kämpfer ${i + 1}", hp = 20, group = groups[i % groups.size])
        }
        UiDriver.run(content = { App(mutableStateOf("x")) }) {
            press(Key.A, alt = true)
            waitForText("Schaden zufügen")
            screenshot("action-20-fighters")
            val bounds = boundsOf("Schaden zufügen")
            assertTrue(bounds.bottom <= 563f && bounds.right <= 784f, "Apply button out of bounds: $bounds")
        }
    }

    @Test
    fun applyConditionCalculatesRemainingPerFighterAndUndoesTogether() {
        val a = fighter("A")
        val b = fighter("B")
        val c = fighter("C")
        GroupManager.nextTurn() // B has the turn

        applyCondition("Blind", 2, b, listOf(a, b, c))
        val remaining = listOf(a, b, c).mapIndexed { index, f ->
            f.conditions.value.single().remaining(index < GroupManager.currentIndex)
        }
        assertEquals(listOf(2, 2, 2), remaining)
        assertEquals(listOf("B → 3 Kämpfer: Blind (2 Züge)"), Notices.all.map { it.text })

        FightLog.undo()
        assertTrue(listOf(a, b, c).all { it.conditions.value.isEmpty() })
    }

    @Test
    fun plusConditionOpensWithFighterPreselectedAndSingleClickApplies() {
        val a = fighter("A")
        val b = fighter("B")
        UiDriver.run(content = { App(mutableStateOf("x")) }) {
            click("+ Zustand", index = 0)
            clickLast("Blind")
            waitFor("overlay closed") { !Overlay.isActive }
            assertEquals(listOf("Blind"), a.conditions.value.map { it.name })
            assertTrue(b.conditions.value.isEmpty())
        }
    }

    @Test
    fun ownConditionAppliedToTwoTargetsByTypingAndEnter() {
        val a = fighter("A")
        val b = fighter("B")
        UiDriver.run(content = { App(mutableStateOf("x")) }) {
            click("+ Zustand", index = 0)
            clickLast("B")
            clickLast("Eigener Zustand")
            type("Verflucht")
            press(Key.Enter)
            waitFor("overlay closed") { !Overlay.isActive }
            assertEquals(listOf("Verflucht"), a.conditions.value.map { it.name })
            assertEquals(listOf("Verflucht"), b.conditions.value.map { it.name })
        }
    }

    @Test
    fun removeConditionFromAllRemovesMatchingAndUndoesWithOriginalDurations() {
        val a = fighter("A")
        val b = fighter("B")
        val c = fighter("C")
        val condA = conditionFor("Blind", 2, isTurnOver = false)
        val condB = conditionFor("Blind", 5, isTurnOver = false)
        FightLog.addCondition(a, condA, 2)
        FightLog.addCondition(b, condB, 5)

        removeConditionFromAll("Blind", listOf(a, b, c))
        assertTrue(a.conditions.value.isEmpty())
        assertTrue(b.conditions.value.isEmpty())
        assertEquals(listOf("2 Kämpfer: nicht mehr Blind"), Notices.all.map { it.text })

        FightLog.undo()
        assertEquals(listOf(condA), a.conditions.value)
        assertEquals(listOf(condB), b.conditions.value)
    }

    @Test
    fun savedConditionCanBeSavedAndAppliedWithDefaultOrOverrideDuration() {
        val a = fighter("A")
        UiDriver.run(content = { App(mutableStateOf("x")) }) {
            click("+ Zustand")
            clickLast("Dauer in eigenen Zügen (leer = unbegrenzt)")
            type("10")
            clickLast("Eigener Zustand")
            type("Gesegnet")
            clickLast("Speichern")
            waitForText("Gesegnet 10")
            assertTrue(Overlay.isActive)

            // Clear duration field by reopening, then apply saved condition with its default 10 turns
            Overlay.closeOverlay()
            frames()
            click("+ Zustand")
            clickLast("Gesegnet 10")
            waitFor("overlay closed") { !Overlay.isActive }
            assertEquals(10, a.conditions.value.single().remaining(false))

            // Override duration with 2 in the duration field
            click("+ Zustand")
            clickLast("Dauer in eigenen Zügen (leer = unbegrenzt)")
            type("2")
            clickLast("Gesegnet 10")
            waitFor("overlay closed") { !Overlay.isActive }
            assertEquals(2, a.conditions.value.single().remaining(false))
        }
    }

    @Test
    fun twelveSavedConditionsKeepFieldsAndButtonsVisible() {
        runBlocking {
            repeat(12) { i -> SavedConditions.add(SavedCondition("Zustand ${i + 1}", (i % 4) + 1)) }
        }
        fighter("Mira", hp = 20)
        UiDriver.run(content = { App(mutableStateOf("x")) }) {
            click("+ Zustand")
            waitForText("Zustand 1 1")
            clickLast("Je Zug: nichts")
            waitForText("Je Zug: Schaden")
            waitForText("Zugbeginn")
            screenshot("action-12-saved-conditions")
            for (label in listOf("Dauer in eigenen Zügen (leer = unbegrenzt)", "Je Zug: Schaden", "Zugbeginn", "Eigener Zustand", "Hinzufügen", "Speichern")) {
                val b = boundsOf(label, index = if (label == "Speichern") 1 else 0)
                assertTrue(b.bottom <= 563f && b.top >= 0f, "$label out of bounds: $b")
            }
            val kindBounds = boundsOf("Je Zug: Schaden")
            val whenBounds = boundsOf("Zugbeginn")
            assertEquals(kindBounds.center.y, whenBounds.center.y, 4f)
            assertTrue(whenBounds.right <= 784f, "Zugbeginn out of bounds: $whenBounds")
        }
    }

    @Test
    fun deletingLastAndEmptyWithShortcutDoesNotCrashAndUndoRestores() {
        fighter("A")
        fighter("B")
        GroupManager.nextTurn() // B has the turn
        UiDriver.run(content = { App(mutableStateOf("x")) }) {
            press(Key.Delete, alt = true)
            waitForText("B entfernt")
            assertEquals(listOf("A"), GroupManager.fighters.map { it.name.value })

            clickLast("Rückgängig")
            waitFor("B restored") { GroupManager.fighters.map { it.name.value } == listOf("A", "B") }

            press(Key.Delete, alt = true)
            press(Key.Delete, alt = true)
            waitFor("empty") { GroupManager.fighters.isEmpty() }
            press(Key.Delete, alt = true) // must not crash on empty list

            press(Key.F, alt = true)
            waitFor("new fighter") { GroupManager.fighters.size == 1 }
        }
    }

    @Test
    fun sumInFighterListAppliesTotalDamage() {
        val ork = fighter("Ork", hp = 20, maxHp = 20)
        UiDriver.run(content = { App(mutableStateOf("x")) }) {
            click("Zahl")
            type("8+5")
            press(Key.Enter)
            waitForText("TP 7/20")
            assertEquals(7, ork.stats.value.hp)
        }
    }

    @Test
    fun shiftEnterHealsInFighterListAndActionOverlay() {
        val ork = fighter("Ork", hp = 10, maxHp = 20)
        UiDriver.run(content = { App(mutableStateOf("x")) }) {
            click("Zahl")
            type("5")
            press(Key.Enter, shift = true)
            waitForText("TP 15/20")
            assertEquals(15, ork.stats.value.hp)

            click("Zahl")
            type("5")
            press(Key.Enter)
            waitForText("TP 10/20")
            assertEquals(10, ork.stats.value.hp)

            press(Key.A, alt = true)
            clickLast("Ork")
            waitForText("Ziele (1)")
            type("4")
            press(Key.Enter, shift = true)
            waitFor("overlay closed") { !Overlay.isActive }
            assertEquals(14, ork.stats.value.hp)
        }
    }

    @Test
    fun giveTempHpKeepsHigherValueRecordsNoteAndUndoes() {
        val mira = fighter("Mira", hp = 20)
        val a = fighter("A", hp = 20)
        val b = fighter("B", hp = 20)
        b.stats.value = b.stats.value.copy(tempHp = 10)

        FightLog.giveTempHp(listOf(a, b), 8, mira)
        assertEquals(8, a.stats.value.tempHp)
        assertEquals(10, b.stats.value.tempHp)
        val entry = FightLog.entries.single()
        assertEquals(de.luca.dnd_exchange.FightEventKind.TEMP_HP, entry.event.kind)
        assertEquals("Mira → A: 8 temporäre TP", entry.event.describe())

        FightLog.undo()
        assertEquals(0, a.stats.value.tempHp)
        assertEquals(10, b.stats.value.tempHp)
        assertTrue(FightLog.entries.isEmpty())

        // Multi-target temp HP records one entry per fighter and undoes together
        FightLog.giveTempHp(listOf(a, b), 12, mira)
        assertEquals(2, FightLog.entries.size)
        assertEquals("Mira → 2 Kämpfer: 12 temporäre TP", FightLog.undoableEvents.describeAction())
        FightLog.undo()
        assertEquals(0, a.stats.value.tempHp)
        assertEquals(10, b.stats.value.tempHp)
        assertTrue(FightLog.entries.isEmpty())
    }

    @Test
    fun fourModesFitInOneRowNextToSourceButton() {
        fighter("Mira", hp = 20)
        UiDriver.run(content = { App(mutableStateOf("x")) }) {
            press(Key.A, alt = true)
            clickLast("Temp. TP")
            waitForText("Temporäre TP geben")
            screenshot("action-4-modes")
            val damageBounds = boundsOf("Schaden", index = 1)
            val tempBounds = boundsOf("Temp. TP")
            val sourceBounds = boundsOf("von Mira")
            assertEquals(damageBounds.center.y, tempBounds.center.y, 4f)
            assertEquals(damageBounds.center.y, sourceBounds.center.y, 4f)
            assertTrue(tempBounds.right < sourceBounds.left)
        }
    }

    @Test
    fun conditionEffectsCanBeEnteredShownInColorSavedAndReused() {
        val a = fighter("A", hp = 20)
        val b = fighter("B", hp = 20)
        UiDriver.run(content = { App(mutableStateOf("x")) }) {
            click("+ Zustand", index = 0)
            clickLast("Je Zug: nichts")
            waitForText("Je Zug: Schaden")
            clickLast("Zahl")
            type("5")
            clickLast("Eigener Zustand")
            type("Brennend")
            clickLast("Speichern")
            waitForText("Brennend (−5)")
            clickLast("Hinzufügen")
            waitFor("overlay closed") { !Overlay.isActive }

            assertEquals(ConditionEffect(false, 5, false), a.conditions.value.single().effect)
            waitForText("Brennend (−5)")
            val chipBounds = boundsOf("Brennend (−5)")
            val chipColor = colorAt(Offset(chipBounds.left - 3f, chipBounds.center.y))
            assertEquals(0xFFC62828.toInt(), chipColor, "Expected red chip, got 0x${chipColor.toString(16)}")

            // Use saved condition on B
            click("+ Zustand", index = 1)
            clickLast("Brennend (−5)")
            waitFor("overlay closed") { !Overlay.isActive }
            assertEquals(ConditionEffect(false, 5, false), b.conditions.value.single().effect)

            // With Zugende: save and reuse
            click("+ Zustand", index = 0)
            clickLast("Je Zug: nichts")
            clickLast("Zahl")
            type("5")
            clickLast("Zugbeginn")
            waitForText("Zugende")
            clickLast("Eigener Zustand")
            type("Glut")
            clickLast("Speichern")
            waitForText("Glut (−5, Ende)")
            clickLast("Hinzufügen")
            waitFor("overlay closed") { !Overlay.isActive }

            assertEquals(ConditionEffect(false, 5, true), a.conditions.value.last().effect)
            waitForText("Glut (−5, Ende)")

            click("+ Zustand", index = 1)
            clickLast("Glut (−5, Ende)")
            waitFor("overlay closed") { !Overlay.isActive }
            assertEquals(ConditionEffect(false, 5, true), b.conditions.value.last().effect)
        }
    }
}
