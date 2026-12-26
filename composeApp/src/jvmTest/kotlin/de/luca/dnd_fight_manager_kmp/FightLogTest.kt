package de.luca.dnd_fight_manager_kmp

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import de.luca.dnd_exchange.*
import java.io.File
import kotlin.test.*

class FightLogTest {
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

    private fun fighter(name: String, hp: Int? = 20, maxHp: Int? = hp, tempHp: Int = 0, armorClass: Int? = null, entityType: String? = null) =
        Fighter(
            mutableStateOf(name),
            stats = mutableStateOf(CombatStats(armorClass, maxHp, hp, tempHp)),
            entityType = entityType
        ).also(GroupManager.freeGroup.value::addFighter)

    @Test
    fun damageRecordsSourceAndSelfSourceBecomesNull() {
        val mira = fighter("Mira", entityType = "PC")
        val ork = fighter("Ork", hp = 20)

        FightLog.changeStats(ork, FightEventKind.DAMAGE, 7, ork.stats.value.damage(7), source = mira)
        assertEquals(FightEvent(1, FightEventKind.DAMAGE, "Ork", "Mira", 7, 13, 20), FightLog.entries.single().event)

        FightLog.changeStats(ork, FightEventKind.DAMAGE, 3, ork.stats.value.damage(3), source = ork)
        assertNull(FightLog.entries.last().event.source)
    }

    @Test
    fun renamingAFighterUpdatesExistingEntries() {
        val ork = fighter("Ork", hp = 20)
        FightLog.changeStats(ork, FightEventKind.DAMAGE, 5, ork.stats.value.damage(5))
        ork.name.value = "Boss"
        assertEquals("Boss", FightLog.entries.single().event.fighter)
    }

    @Test
    fun undoRestoresHpAndTempHpButKeepsNewArmorClass() {
        val ork = fighter("Ork", hp = 20, tempHp = 3, armorClass = 14)
        FightLog.changeStats(ork, FightEventKind.DAMAGE, 50, ork.stats.value.damage(50))
        assertEquals(CombatStats(14, 20, 0, 0), ork.stats.value)

        // AC changes without changing HP, so nothing is recorded for it
        FightLog.changeStats(ork, FightEventKind.HP_SET, null, ork.stats.value.copy(armorClass = 17))
        assertEquals(1, FightLog.entries.size)

        FightLog.undo()
        assertEquals(CombatStats(17, 20, 20, 3), ork.stats.value)
        assertTrue(FightLog.entries.isEmpty())
    }

    @Test
    fun undoTargetsOnlyTheRightOneOfTwoEqualGoblins() {
        val first = fighter("Goblin", hp = 10)
        val second = fighter("Goblin", hp = 10)

        FightLog.changeStats(second, FightEventKind.DAMAGE, 4, second.stats.value.damage(4), source = first)
        assertEquals(10, first.stats.value.hp)
        assertEquals(6, second.stats.value.hp)

        FightLog.undo()
        assertEquals(10, first.stats.value.hp)
        assertEquals(10, second.stats.value.hp)
    }

    @Test
    fun undoWorksAcrossTurnsWithoutChangingTheTurn() {
        val mira = fighter("Mira", hp = 20, entityType = "PC")
        val ork = fighter("Ork", hp = 20)

        FightLog.changeStats(ork, FightEventKind.DAMAGE, 6, ork.stats.value.damage(6), source = mira)
        GroupManager.nextTurn()
        assertSame(ork, FightLog.currentFighter)

        FightLog.changeStats(ork, FightEventKind.HEALING, 4, ork.stats.value.heal(4), source = ork)
        assertEquals(18, ork.stats.value.hp)

        FightLog.undo()
        FightLog.undo()
        assertEquals(20, ork.stats.value.hp)
        assertTrue(FightLog.entries.isEmpty())
        assertSame(ork, FightLog.currentFighter)
    }

    @Test
    fun conditionReplacementAndRemovalCanBeUndone() {
        val ork = fighter("Ork")
        val unlimited = Condition("Vergiftet", null)
        FightLog.addCondition(ork, unlimited, turns = null)

        val timed = conditionFor("Vergiftet", 3, isTurnOver = false)
        FightLog.addCondition(ork, timed, turns = 3)
        assertEquals(3, FightLog.entries.last().event.amount)
        assertEquals(listOf(timed), ork.conditions.value)

        FightLog.undo()
        assertEquals(listOf(unlimited), ork.conditions.value)

        FightLog.removeCondition(ork, unlimited)
        assertTrue(ork.conditions.value.isEmpty())
        FightLog.undo()
        assertEquals(listOf(unlimited), ork.conditions.value)
    }

    @Test
    fun skippedStatsChangesAndDeletedFighterUndo() {
        val noHp = fighter("Geist", hp = null)
        FightLog.changeStats(noHp, FightEventKind.HP_SET, null, CombatStats(maxHp = 10, hp = 10))
        assertEquals(10, noHp.stats.value.hp)
        assertTrue(FightLog.entries.isEmpty())

        FightLog.changeStats(noHp, FightEventKind.DAMAGE, 0, noHp.stats.value.damage(0))
        assertTrue(FightLog.entries.isEmpty())

        FightLog.changeStats(noHp, FightEventKind.DAMAGE, 3, noHp.stats.value.damage(3))
        GroupManager.freeGroup.value.deleteFighter(noHp)
        FightLog.undo()
        assertTrue(FightLog.entries.isEmpty())
        assertEquals(7, noHp.stats.value.hp)
    }

    @Test
    fun startFightClearsEntries() {
        val ork = fighter("Ork")
        FightLog.changeStats(ork, FightEventKind.DAMAGE, 5, ork.stats.value.damage(5))
        assertEquals(1, FightLog.entries.size)

        startFight(Fight("Neu", listOf(Participant(EntityRef("1", null), "Mira", "PC", null))))
        assertTrue(FightLog.entries.isEmpty())
        assertEquals(1, FightLog.round)
    }

    private fun saveFolder() = File(System.getProperty("user.home"), "DnD-Fight-Manager-KMP").also { it.mkdirs() }

    @Test
    fun saveAndLoadPreservesEventsAndRoundOffset() {
        val mira = fighter("Mira", hp = 20, entityType = "PC")
        val ork = fighter("""Ork, "der" ;; 50%""", hp = 30)
        GroupManager.currentRound = 6

        FightLog.changeStats(ork, FightEventKind.DAMAGE, 7, ork.stats.value.damage(7), source = mira)
        FightLog.addCondition(mira, conditionFor("Vergiftet", 2, isTurnOver = false), turns = 2, source = ork)
        val expectedEvents = FightLog.entries.map { it.event }

        Data.save("log-round-6")
        FightLog.clear()
        GroupManager.currentRound = 1

        Data.load("log-round-6")
        assertEquals(expectedEvents, FightLog.entries.map { it.event })
        assertEquals(listOf(false, true), FightLog.entries.map { it.isPlayer })
        assertNull(FightLog.undoable)

        FightLog.note("Weiter gehts")
        assertEquals(6, FightLog.entries.last().event.round)
    }

    @Test
    fun loadThenDeleteEverythingKeepsEntries() {
        val ork = fighter("Ork", hp = 20)
        GroupManager.currentRound = 6
        FightLog.changeStats(ork, FightEventKind.DAMAGE, 4, ork.stats.value.damage(4))
        val expected = FightLog.entries.map { it.event }

        Data.save("log-delete-everything")
        FightLog.clear()

        val loadedGroups = Data.load("log-delete-everything")
        val freeGroup = loadedGroups.removeAt(0)
        GroupManager.deleteEverything()
        GroupManager.freeGroup.value = freeGroup
        GroupManager.addAll(loadedGroups)
        GroupManager.currentIndex = 0
        GroupManager.currentRound = 1

        assertEquals(expected, FightLog.entries.map { it.event })
        assertEquals(6, FightLog.round)
    }

    @Test
    fun saveWithoutEntriesLooksAsBeforeAndClearsExistingLogOnLoad() {
        fighter("Ork", hp = 20)
        GroupManager.notepad = "Notiz"
        Data.save("no-log")

        val lines = File(saveFolder(), "no-log.txt").readLines()
        assertTrue(lines.none { it.startsWith("Log:") || it.startsWith("L,") })
        assertEquals("}}", lines[lines.indexOf("Notepad:") - 1])

        FightLog.note("Vorheriger Kampf")
        assertEquals(1, FightLog.entries.size)

        Data.load("no-log")
        assertTrue(FightLog.entries.isEmpty())
        assertEquals(1, FightLog.round)

        // Old save format (same as InitiativeTest) also loads cleanly without entries
        FightLog.note("Noch ein Kampf")
        File(saveFolder(), "old-rules.txt").writeText("""
            Goblins;;1.0,0.0,0.0,1.0;;id;;MANUAL,20,NORMAL,5,true
            {{
            id;;Goblin;;Info;;12;;e,;;3;;15,7,4,0,true
            }}
            Notepad:
            = x
        """.trimIndent())
        Data.load("old-rules")
        assertTrue(FightLog.entries.isEmpty())
        assertEquals("x", GroupManager.notepad)
    }

    @Test
    fun notesWithLogPrefixStayNotesAndUnreadableLogLinesAreSkipped() {
        fighter("Ork", hp = 20)
        GroupManager.notepad = "Erste Zeile\nLog:3\nL,false,2,NOTE,,,,,,,Text"
        Data.save("note-with-log")

        FightLog.note("Alt")
        Data.load("note-with-log")
        assertEquals("Erste Zeile\nLog:3\nL,false,2,NOTE,,,,,,,Text", GroupManager.notepad)
        assertTrue(FightLog.entries.isEmpty())

        File(saveFolder(), "corrupt-log.txt").writeText("""
            Free;;1.0,1.0,1.0,1.0;;id
            {{
            }}
            Log:4
            L,false,2,TELEPORT,Ork,,,,,
            L,false,bad,DAMAGE,Ork,,,,,
            L,false,2,DAMAGE,,,,,,
            L,false,2,NOTE,,,,,,Hallo
            Notepad:
            = ok
        """.trimIndent())
        Data.load("corrupt-log")
        assertEquals(listOf(FightEvent(2, FightEventKind.NOTE, fighter = null, text = "Hallo")), FightLog.entries.map { it.event })
        assertEquals(4, FightLog.round)
        assertEquals("ok", GroupManager.notepad)
    }

    @Test
    fun joinedOnlyRecordsAfterStartAndUpdatesNameOnRename() {
        val early = fighter("Früh")
        assertFalse(FightLog.hasStarted)
        FightLog.joined(early)
        FightLog.delete(early)
        assertTrue(FightLog.entries.isEmpty())

        GroupManager.currentRound = 2
        assertTrue(FightLog.hasStarted)
        val late = fighter("Fighter-1")
        FightLog.joined(late)
        late.name.value = "Verstärkung"

        assertEquals(listOf(FightEvent(2, FightEventKind.JOINED, "Verstärkung")), FightLog.entries.map { it.event })
        // Only the hidden delete of 'early' is undoable, not the JOINED entry
        assertNotEquals(FightEventKind.JOINED, FightLog.undoable?.event?.kind)
    }

    @Test
    fun leftRulesForJustJoinedDamagedAndDefeatedFighters() {
        GroupManager.currentRound = 2
        val fleeting = fighter("Versehen", hp = 15)
        FightLog.joined(fleeting)
        FightLog.delete(fleeting)
        assertTrue(FightLog.entries.isEmpty())

        val runner = fighter("Ork", hp = 20)
        FightLog.joined(runner)
        FightLog.changeStats(runner, FightEventKind.DAMAGE, 5, runner.stats.value.damage(5))
        FightLog.delete(runner)
        assertEquals(
            listOf(FightEventKind.JOINED, FightEventKind.DAMAGE, FightEventKind.LEFT),
            FightLog.entries.map { it.event.kind }
        )

        val fallen = fighter("Goblin", hp = 0, maxHp = 10)
        FightLog.delete(fallen)
        assertEquals(3, FightLog.entries.size)
    }

    @OptIn(kotlin.uuid.ExperimentalUuidApi::class)
    @Test
    fun transferFighterInRoundTwoRecordsNothing() {
        val targetGroup = Group(mutableStateOf("Goblins"))
        GroupManager.add(targetGroup)
        val goblin = fighter("Goblin")
        GroupManager.currentRound = 2

        GroupManager.transferFighter(GroupManager.freeGroup.value, targetGroup, goblin)
        assertTrue(FightLog.entries.isEmpty())
    }

    @Test
    fun undoOfHpSetRestoresMaxHpWhileDamageAndHealingKeepIt() {
        val ork = fighter("Ork", hp = 20, maxHp = 20, armorClass = 14)

        FightLog.changeStats(ork, FightEventKind.HP_SET, null, CombatStats(armorClass = 16, maxHp = 10, hp = 10))
        FightLog.undo()
        assertEquals(CombatStats(armorClass = 16, maxHp = 20, hp = 20), ork.stats.value)

        FightLog.changeStats(ork, FightEventKind.DAMAGE, 5, ork.stats.value.damage(5))
        FightLog.changeStats(ork, FightEventKind.HP_SET, null, ork.stats.value.copy(maxHp = 25, armorClass = 18))
        FightLog.undo()
        assertEquals(CombatStats(armorClass = 18, maxHp = 25, hp = 20), ork.stats.value)

        ork.stats.value = CombatStats(armorClass = 18, maxHp = 20, hp = 10)
        FightLog.changeStats(ork, FightEventKind.HEALING, 5, ork.stats.value.heal(5))
        FightLog.changeStats(ork, FightEventKind.HP_SET, null, ork.stats.value.copy(maxHp = 30, armorClass = 19))
        FightLog.undo()
        assertEquals(CombatStats(armorClass = 19, maxHp = 30, hp = 10), ork.stats.value)
    }

    @Test
    fun describeFormatsEveryEventKind() {
        assertEquals("Liufre → Boss: 12 Schaden, TP 28/40", FightEvent(2, FightEventKind.DAMAGE, "Boss", "Liufre", 12, 28, 40).describe())
        assertEquals("Liufre → Boss: 12 Schaden, gefallen", FightEvent(2, FightEventKind.DAMAGE, "Boss", "Liufre", 12, 0, 40).describe())
        assertEquals("Mira → Alrik: 10 Schaden (6 durch Temp. TP), TP 16/20", FightEvent(2, FightEventKind.DAMAGE, "Alrik", "Mira", 10, 16, 20, absorbed = 6).describe())
        assertEquals("Mira → Alrik: 10 Schaden (Brennend, 4 durch Temp. TP), TP 14/20", FightEvent(2, FightEventKind.DAMAGE, "Alrik", "Mira", 10, 14, 20, text = "Brennend", absorbed = 4).describe())
        assertEquals("Mira → Alrik: 18 Schaden, gefallen (6 Überschuss)", FightEvent(2, FightEventKind.DAMAGE, "Alrik", "Mira", 18, 0, 20, overkill = 6).describe())
        assertEquals("Mira: 5 Schaden (Brennend), TP 15/20", FightEvent(2, FightEventKind.DAMAGE, "Mira", null, 5, 15, 20, text = "Brennend").describe())
        assertEquals("Mira: 5 geheilt, TP 17/20", FightEvent(2, FightEventKind.HEALING, "Mira", null, 5, 17, 20).describe())
        assertEquals("Mira: 5 geheilt (Regeneration), TP 17/20", FightEvent(2, FightEventKind.HEALING, "Mira", null, 5, 17, 20, text = "Regeneration").describe())
        assertEquals("Mira → Alrik: wiederbelebt (+5 TP), TP 5/20", FightEvent(2, FightEventKind.REVIVED, "Alrik", "Mira", 5, 5, 20).describe())
        assertEquals("Alrik: wiederbelebt (+3 TP, Regeneration), TP 3/20", FightEvent(2, FightEventKind.REVIVED, "Alrik", null, 3, 3, 20, text = "Regeneration").describe())
        assertEquals("Alrik: wiederbelebt, TP 5/20", FightEvent(2, FightEventKind.REVIVED, "Alrik", null, null, 5, 20).describe())
        assertEquals("Alrik: Rettungswurf geschafft (1/3)", FightEvent(2, FightEventKind.DEATH_SAVE, "Alrik", amount = 1, text = "success").describe())
        assertEquals("Alrik: Rettungswurf geschafft (3/3, stabil)", FightEvent(2, FightEventKind.DEATH_SAVE, "Alrik", amount = 3, text = "success").describe())
        assertEquals("Alrik: Rettungswurf fehlgeschlagen (2/3)", FightEvent(2, FightEventKind.DEATH_SAVE, "Alrik", amount = 2, text = "failure").describe())
        assertEquals("Alrik: Rettungswurf fehlgeschlagen (3/3, tot)", FightEvent(2, FightEventKind.DEATH_SAVE, "Alrik", amount = 3, text = "failure").describe())
        assertEquals("Mira → Alrik: 8 temporäre TP", FightEvent(2, FightEventKind.TEMP_HP, "Alrik", "Mira", amount = 8).describe())
        assertEquals("Alrik: keine temporären TP mehr", FightEvent(2, FightEventKind.TEMP_HP, "Alrik", amount = 0).describe())
        assertEquals("Boss: TP 10/40", FightEvent(2, FightEventKind.HP_SET, "Boss", null, null, 10, 40).describe())
        assertEquals("Alrik: RK 15 → 18", FightEvent(2, FightEventKind.STAT_CHANGED, "Alrik", amount = 18, hp = 15, text = "ac").describe())
        assertEquals("Alrik: RK 15", FightEvent(2, FightEventKind.STAT_CHANGED, "Alrik", amount = 15, text = "ac").describe())
        assertEquals("Alrik: RK entfernt", FightEvent(2, FightEventKind.STAT_CHANGED, "Alrik", hp = 15, text = "ac").describe())
        assertEquals("Alrik: Max. TP 20 → 25", FightEvent(2, FightEventKind.STAT_CHANGED, "Alrik", amount = 25, hp = 20, text = "max_hp").describe())
        assertEquals("Alrik: Zauberplatz 2/3", FightEvent(2, FightEventKind.COUNTER_CHANGED, "Alrik", amount = 2, maxHp = 3, text = "Zauberplatz").describe())
        assertEquals("Alrik: Ki 4", FightEvent(2, FightEventKind.COUNTER_CHANGED, "Alrik", amount = 4, text = "Ki").describe())
        assertEquals("Liufre → Boss: Vergiftet (3 Züge)", FightEvent(2, FightEventKind.CONDITION_ADDED, "Boss", "Liufre", 3, text = "Vergiftet").describe())
        assertEquals("Liufre → Boss: Vergiftet (1 Zug)", FightEvent(2, FightEventKind.CONDITION_ADDED, "Boss", "Liufre", 1, text = "Vergiftet").describe())
        assertEquals("Liufre → Boss: Vergiftet", FightEvent(2, FightEventKind.CONDITION_ADDED, "Boss", "Liufre", null, text = "Vergiftet").describe())
        assertEquals("Boss: nicht mehr Vergiftet", FightEvent(2, FightEventKind.CONDITION_REMOVED, "Boss", text = "Vergiftet").describe())
        assertEquals("Goblin: Vergiftet vorbei", FightEvent(2, FightEventKind.CONDITION_REMOVED, "Goblin", amount = 1, text = "Vergiftet").describe())
        assertEquals("Ork kommt dazu", FightEvent(2, FightEventKind.JOINED, "Ork").describe())
        assertEquals("Ork verlässt den Kampf", FightEvent(2, FightEventKind.LEFT, "Ork").describe())
        assertEquals("Notiz: Die Brücke stürzt ein", FightEvent(3, FightEventKind.NOTE, null, text = "Die Brücke stürzt ein").describe())

        assertEquals(
            "Mira → 3 Kämpfer: 8 temporäre TP",
            List(3) { FightEvent(1, FightEventKind.TEMP_HP, "K$it", "Mira", amount = 8) }.describeAction()
        )
        assertEquals(
            "Mira → 2 Kämpfer: wiederbelebt",
            List(2) { FightEvent(1, FightEventKind.REVIVED, "K$it", "Mira", amount = 5, hp = 5, maxHp = 20) }.describeAction()
        )
    }

    @Test
    fun notesIgnoreBlankCutTo200AndCanBeUndone() {
        FightLog.note("")
        FightLog.note("   ")
        assertTrue(FightLog.entries.isEmpty())

        FightLog.note("a".repeat(300))
        assertEquals("a".repeat(200), FightLog.entries.single().event.text)

        FightLog.undo()
        assertTrue(FightLog.entries.isEmpty())
    }

    @Test
    fun changeStatsWithoutSourceHasNoArrowInDescription() {
        val boss = fighter("Boss", hp = 40, maxHp = 40)
        FightLog.changeStats(boss, FightEventKind.DAMAGE, 12, boss.stats.value.damage(12), source = null)
        assertEquals("Boss: 12 Schaden, TP 28/40", FightLog.entries.single().event.describe())
    }

    @Test
    fun asOneActionGroupsEntriesForDescriptionAndUndo() {
        val mira = fighter("Mira", hp = 23, entityType = "PC")
        val g1 = fighter("Goblin 1", hp = 15)
        val g2 = fighter("Goblin 2", hp = 15)
        val ork = fighter("Ork", hp = 20)

        FightLog.changeStats(ork, FightEventKind.DAMAGE, 2, ork.stats.value.damage(2), source = mira)

        FightLog.asOneAction {
            FightLog.changeStats(g1, FightEventKind.DAMAGE, 12, g1.stats.value.damage(12), source = mira)
            FightLog.changeStats(g2, FightEventKind.DAMAGE, 6, g2.stats.value.damage(6), source = mira)
            FightLog.changeStats(ork, FightEventKind.DAMAGE, 12, ork.stats.value.damage(12), source = mira)
        }

        assertEquals(4, FightLog.entries.size)
        assertEquals("Mira → 3 Kämpfer: 6–12 Schaden", FightLog.undoableEvents.describeAction())

        val undone = FightLog.undo()
        assertEquals(3, undone.size)
        assertEquals(listOf(15, 15, 18), listOf(g1.stats.value.hp, g2.stats.value.hp, ork.stats.value.hp))
        assertEquals(1, FightLog.entries.size)

        val secondUndo = FightLog.undo()
        assertEquals(1, secondUndo.size)
        assertEquals(20, ork.stats.value.hp)
        assertTrue(FightLog.undo().isEmpty())
    }

    @Test
    fun sameFighterHitTwiceInOneActionRestoresInitialHp() {
        val goblin = fighter("Goblin", hp = 7)
        FightLog.asOneAction {
            FightLog.changeStats(goblin, FightEventKind.DAMAGE, 3, goblin.stats.value.damage(3))
            FightLog.changeStats(goblin, FightEventKind.DAMAGE, 3, goblin.stats.value.damage(3))
        }
        assertEquals(1, goblin.stats.value.hp)
        FightLog.undo()
        assertEquals(7, goblin.stats.value.hp)
    }

    @Test
    fun exceptionInAsOneActionDoesNotLeakActionNumber() {
        val ork = fighter("Ork", hp = 20)
        assertFailsWith<IllegalStateException> {
            FightLog.asOneAction {
                FightLog.changeStats(ork, FightEventKind.DAMAGE, 3, ork.stats.value.damage(3))
                error("boom")
            }
        }
        FightLog.changeStats(ork, FightEventKind.DAMAGE, 4, ork.stats.value.damage(4))
        assertNotEquals(FightLog.entries[0].action, FightLog.entries[1].action)
    }

    @Test
    fun deleteAndUndoPreservesOrderAndTurnRules() {
        val a = fighter("A")
        val b = fighter("B")
        val c = fighter("C")
        GroupManager.nextTurn() // B has the turn

        FightLog.delete(a)
        FightLog.undo()
        assertEquals(listOf("A", "B", "C"), GroupManager.fighters.map { it.name.value })
        assertSame(b, FightLog.currentFighter)

        FightLog.delete(b)
        assertSame(c, FightLog.currentFighter)
        FightLog.undo()
        assertSame(b, FightLog.currentFighter)

        FightLog.delete(b)
        GroupManager.nextTurn() // A has the turn in round 2
        assertSame(a, FightLog.currentFighter)
        FightLog.undo()
        assertEquals(listOf("A", "B", "C"), GroupManager.fighters.map { it.name.value })
        assertSame(a, FightLog.currentFighter)
    }

    @Test
    fun deletingLastFighterAdvancesRoundAndUndoRestoresBoth() {
        val a = fighter("A")
        val b = fighter("B")
        GroupManager.nextTurn() // B in round 1
        assertEquals(1, GroupManager.currentRound)
        assertSame(b, FightLog.currentFighter)

        FightLog.delete(b)
        assertSame(a, FightLog.currentFighter)
        assertEquals(2, GroupManager.currentRound)

        FightLog.undo()
        assertSame(b, FightLog.currentFighter)
        assertEquals(1, GroupManager.currentRound)
    }

    @Test
    fun damageThenDeleteThenUndoTwiceRestoresFullHp() {
        val ork = fighter("Ork", hp = 20)
        FightLog.changeStats(ork, FightEventKind.DAMAGE, 5, ork.stats.value.damage(5))
        FightLog.delete(ork)
        assertTrue(GroupManager.fighters.isEmpty())

        FightLog.undo()
        assertEquals(15, ork.stats.value.hp)
        FightLog.undo()
        assertEquals(20, ork.stats.value.hp)
    }

    @Test
    fun deleteBeforeStartIsHiddenButUndoable() {
        val a = fighter("A")
        FightLog.delete(a)
        assertTrue(FightLog.entries.isEmpty())
        assertFalse(FightLog.hasStarted)

        FightLog.undo()
        assertEquals(listOf("A"), GroupManager.fighters.map { it.name.value })
    }

    @OptIn(kotlin.uuid.ExperimentalUuidApi::class)
    @Test
    fun deletingGroupOfThreeRestoresGroupOrderAndTurnInOneUndo() {
        val goblins = Group(mutableStateOf("Goblins"))
        GroupManager.add(goblins)
        val a = fighter("A")
        val g1 = Fighter(mutableStateOf("G1")).also(goblins::addFighter)
        val g2 = Fighter(mutableStateOf("G2")).also(goblins::addFighter)
        val g3 = Fighter(mutableStateOf("G3")).also(goblins::addFighter)
        val b = fighter("B")
        GroupManager.nextTurn() // G1 has the turn

        FightLog.asOneAction { goblins.fighters.value.forEach(FightLog::delete) }
        GroupManager.deleteGroupWithAllFighters(goblins)
        assertEquals(listOf("A", "B"), GroupManager.fighters.map { it.name.value })
        assertTrue(GroupManager.groups.isEmpty())

        FightLog.undo()
        assertEquals(listOf("A", "G1", "G2", "G3", "B"), GroupManager.fighters.map { it.name.value })
        assertEquals(listOf("Goblins"), GroupManager.groups.map { it.name.value })
        assertSame(g1, FightLog.currentFighter)
        assertNotNull(a); assertNotNull(g2); assertNotNull(g3); assertNotNull(b)
    }

    @OptIn(kotlin.uuid.ExperimentalUuidApi::class)
    @Test
    fun undoingDeletionOfJoinedGroupRestoresAllFightersEntriesAndTurn() {
        fighter("A")
        val b = fighter("B")
        GroupManager.nextTurn() // B has the turn

        val goblins = Group(mutableStateOf("Goblins"))
        GroupManager.add(goblins)
        listOf("G1", "G2", "G3").forEach { name ->
            val f = Fighter(mutableStateOf(name)).also(goblins::addFighter)
            FightLog.joined(f)
        }
        val entriesBefore = FightLog.entries.map { it.event }

        FightLog.asOneAction { goblins.fighters.value.forEach(FightLog::delete) }
        GroupManager.deleteGroupWithAllFighters(goblins)

        FightLog.undo()
        assertEquals(listOf("A", "B", "G1", "G2", "G3"), GroupManager.fighters.map { it.name.value })
        assertEquals(entriesBefore, FightLog.entries.map { it.event })
        assertSame(b, FightLog.currentFighter)
    }

    @OptIn(kotlin.uuid.ExperimentalUuidApi::class)
    @Test
    fun transferFighterKeepsOrderTurnAndFreeGroup() {
        val goblins = Group(mutableStateOf("Goblins"))
        GroupManager.add(goblins)
        val freeBefore = GroupManager.freeGroup.value
        val a = Fighter(mutableStateOf("A")).also(GroupManager.freeGroup.value::addFighter)
        fighter("B")
        fighter("C")

        GroupManager.transferFighter(GroupManager.freeGroup.value, goblins, a)
        assertEquals(listOf("A", "B", "C"), GroupManager.fighters.map { it.name.value })
        assertSame(a, FightLog.currentFighter)
        assertSame(freeBefore, GroupManager.freeGroup.value)
        assertSame(goblins, a.group.value)
    }

    @Test
    fun describeStyledMatchesDescribeForEveryEventKindAndTrickyNames() {
        val events = listOf(
            FightEvent(2, FightEventKind.DAMAGE, "Boss", "Liufre", 12, 28, 40),
            FightEvent(2, FightEventKind.DAMAGE, "Boss", "Liufre", 12, 0, 40),
            FightEvent(2, FightEventKind.DAMAGE, "Boss", "Liufre", 18, 0, 40, absorbed = 4, overkill = 6),
            FightEvent(2, FightEventKind.HEALING, "Mira", null, 5, 17, 20),
            FightEvent(2, FightEventKind.REVIVED, "Mira", "Cleric", 5, 5, 20),
            FightEvent(2, FightEventKind.DEATH_SAVE, "Mira", amount = 3, text = "success"),
            FightEvent(2, FightEventKind.DEATH_SAVE, "Mira", amount = 2, text = "failure"),
            FightEvent(2, FightEventKind.TEMP_HP, "Mira", "Bard", amount = 8),
            FightEvent(2, FightEventKind.TEMP_HP, "Mira", amount = 0),
            FightEvent(2, FightEventKind.HP_SET, "Boss", null, null, 10, 40),
            FightEvent(2, FightEventKind.STAT_CHANGED, "Boss", amount = 18, hp = 15, text = "ac"),
            FightEvent(2, FightEventKind.STAT_CHANGED, "Boss", amount = 25, text = "max_hp"),
            FightEvent(2, FightEventKind.COUNTER_CHANGED, "Mira", amount = 2, maxHp = 3, text = "Zauberplatz"),
            FightEvent(2, FightEventKind.CONDITION_ADDED, "Boss", "Liufre", 3, text = "Vergiftet"),
            FightEvent(2, FightEventKind.CONDITION_ADDED, "Boss", "Liufre", 1, text = "Vergiftet"),
            FightEvent(2, FightEventKind.CONDITION_ADDED, "Boss", "Liufre", null, text = "Vergiftet"),
            FightEvent(2, FightEventKind.CONDITION_REMOVED, "Boss", text = "Vergiftet"),
            FightEvent(2, FightEventKind.CONDITION_REMOVED, "Boss", amount = 1, text = "Vergiftet"),
            FightEvent(2, FightEventKind.JOINED, "Ork"),
            FightEvent(2, FightEventKind.LEFT, "Ork"),
            FightEvent(3, FightEventKind.NOTE, null, text = "Die Brücke stürzt ein"),
            FightEvent(1, FightEventKind.DAMAGE, "5", "Schaden", 5, 0, 10)
        )
        for (event in events) {
            assertEquals(event.describe(), event.describeStyled().text)
        }
    }

    @Test
    fun saveAndLoadPreservesExtendedEventKindsAbsorbedOverkillAndOldNineFieldLines() {
        fighter("Alrik", hp = 20, entityType = "PC")
        val events = listOf(
            FightEvent(1, FightEventKind.DAMAGE, "Alrik", "Ork", 10, 16, 20, absorbed = 6),
            FightEvent(1, FightEventKind.DAMAGE, "Alrik", "Ork", 22, 0, 20, overkill = 6),
            FightEvent(1, FightEventKind.DEATH_SAVE, "Alrik", amount = 1, text = "success"),
            FightEvent(2, FightEventKind.REVIVED, "Alrik", "Mira", 5, 5, 20),
            FightEvent(2, FightEventKind.TEMP_HP, "Alrik", "Mira", amount = 8),
            FightEvent(2, FightEventKind.STAT_CHANGED, "Alrik", amount = 18, hp = 15, text = "ac"),
            FightEvent(2, FightEventKind.COUNTER_CHANGED, "Alrik", amount = 2, maxHp = 3, text = "Zauberplatz")
        )
        FightLog.restore(2, events.map { LogEntry(it, null, null, true, null) }, currentRound = 1)
        Data.save("extended-events")

        val lines = File(saveFolder(), "extended-events.txt").readLines().filter { it.startsWith("L,") }
        // Lines without absorbed/overkill stay 9 fields
        assertEquals(9, lines[2].removePrefix("L,").split(",").size)
        // Lines with absorbed/overkill have 11 fields
        assertEquals(11, lines[0].removePrefix("L,").split(",").size)
        assertEquals(11, lines[1].removePrefix("L,").split(",").size)

        FightLog.clear()
        Data.load("extended-events")
        assertEquals(events, FightLog.entries.map { it.event })

        // Old 9-field log line still loads cleanly
        File(saveFolder(), "old-nine-field-log.txt").writeText("""
            Free;;1.0,1.0,1.0,1.0;;id
            {{
            }}
            Log:2
            L,false,1,DAMAGE,Ork,Mira,7,13,20,
            Notepad:
        """.trimIndent())
        Data.load("old-nine-field-log")
        assertEquals(listOf(FightEvent(1, FightEventKind.DAMAGE, "Ork", "Mira", 7, 13, 20)), FightLog.entries.map { it.event })
    }

    @Test
    fun reviveFromZeroHpLogsRevivedAndUndoes() {
        val mira = fighter("Mira", hp = 20, entityType = "PC")
        val alrik = fighter("Alrik", hp = 0, maxHp = 20, entityType = "PC")
        alrik.deathSaves.value = DeathSaves(successes = 2, failures = 1)

        FightLog.changeStats(alrik, FightEventKind.HEALING, 5, alrik.stats.value.heal(5), source = mira)
        assertEquals(FightEvent(1, FightEventKind.REVIVED, "Alrik", "Mira", 5, 5, 20), FightLog.entries.single().event)
        assertEquals(DeathSaves(), alrik.deathSaves.value)

        FightLog.undo()
        assertEquals(0, alrik.stats.value.hp)
        assertEquals(DeathSaves(2, 1), alrik.deathSaves.value)
        assertTrue(FightLog.entries.isEmpty())

        // Also via HP_SET
        FightLog.changeStats(alrik, FightEventKind.HP_SET, null, alrik.stats.value.copy(hp = 4))
        assertEquals(FightEvent(1, FightEventKind.REVIVED, "Alrik", null, null, 4, 20), FightLog.entries.single().event)
        FightLog.undo()
        assertEquals(0, alrik.stats.value.hp)
    }

    @Test
    fun absorbedTempHpAndOverkillAreRecordedOnlyWhenApplicable() {
        val mira = fighter("Mira", hp = 20, entityType = "PC")
        val alrik = fighter("Alrik", hp = 20, maxHp = 20, tempHp = 6)

        FightLog.changeStats(alrik, FightEventKind.DAMAGE, 10, alrik.stats.value.damage(10), source = mira)
        assertEquals(FightEvent(1, FightEventKind.DAMAGE, "Alrik", "Mira", 10, 16, 20, absorbed = 6), FightLog.entries.last().event)

        // Overkill reduces from 16 to 0 with 22 damage -> 6 overkill
        FightLog.changeStats(alrik, FightEventKind.DAMAGE, 22, alrik.stats.value.damage(22), source = mira)
        assertEquals(FightEvent(1, FightEventKind.DAMAGE, "Alrik", "Mira", 22, 0, 20, overkill = 6), FightLog.entries.last().event)

        // Already at 0 HP -> no overkill recorded
        FightLog.changeStats(alrik, FightEventKind.DAMAGE, 10, alrik.stats.value.damage(10), source = mira)
        assertNull(FightLog.entries.last().event.overkill)
    }

    @Test
    fun setDeathSavesLogsIncreasesOnlyAndUndoes() {
        val alrik = fighter("Alrik", hp = 0, maxHp = 20, entityType = "PC")

        FightLog.setDeathSaves(alrik, DeathSaves(successes = 1, failures = 0))
        assertEquals(FightEvent(1, FightEventKind.DEATH_SAVE, "Alrik", amount = 1, text = "success"), FightLog.entries.single().event)

        // Decreasing updates silently without adding a log entry
        FightLog.setDeathSaves(alrik, DeathSaves(successes = 0, failures = 0))
        assertEquals(1, FightLog.entries.size)
        assertEquals(DeathSaves(0, 0), alrik.deathSaves.value)

        FightLog.setDeathSaves(alrik, DeathSaves(successes = 0, failures = 2))
        assertEquals(FightEvent(1, FightEventKind.DEATH_SAVE, "Alrik", amount = 2, text = "failure"), FightLog.entries.last().event)

        FightLog.undo()
        assertEquals(DeathSaves(0, 0), alrik.deathSaves.value)
        assertEquals(1, FightLog.entries.size)
    }

    @Test
    fun editStatsLogsAcMaxHpAndTempHpWithCombinedUndo() {
        val alrik = fighter("Alrik", hp = 20, maxHp = 20, tempHp = 0, armorClass = 15)

        // Change AC, Max HP and Temp HP while HP stays unchanged
        FightLog.editStats(alrik, CombatStats(armorClass = 18, maxHp = 25, hp = 20, tempHp = 6))
        assertEquals(
            listOf(
                FightEvent(1, FightEventKind.STAT_CHANGED, "Alrik", amount = 18, hp = 15, text = "ac"),
                FightEvent(1, FightEventKind.STAT_CHANGED, "Alrik", amount = 25, hp = 20, text = "max_hp"),
                FightEvent(1, FightEventKind.TEMP_HP, "Alrik", amount = 6)
            ),
            FightLog.entries.map { it.event }
        )

        FightLog.undo()
        assertEquals(CombatStats(armorClass = 15, maxHp = 20, hp = 20, tempHp = 0), alrik.stats.value)
        assertTrue(FightLog.entries.isEmpty())

        // Clearing AC logs STAT_CHANGED with amount = null
        FightLog.editStats(alrik, CombatStats(armorClass = null, maxHp = 20, hp = 20, tempHp = 0))
        assertEquals("Alrik: RK entfernt", FightLog.entries.single().event.describe())
        FightLog.undo()
        assertEquals(15, alrik.stats.value.armorClass)
    }

    @Test
    fun buildFightSummaryAggregatesDamageKillsHealingRevivesSavesTempHpAndOrdering() {
        val events = listOf(
            FightEvent(1, FightEventKind.DAMAGE, "Ork", "Mira", 10, 10, 20),
            FightEvent(1, FightEventKind.DAMAGE, "Ork", "Mira", 14, 0, 20, overkill = 4),
            // Second hit on already downed Ork does not double-count kill or fall
            FightEvent(1, FightEventKind.DAMAGE, "Ork", "Mira", 5, 0, 20),
            FightEvent(1, FightEventKind.DAMAGE, "Alrik", "Ork", 20, 0, 20),
            FightEvent(1, FightEventKind.DEATH_SAVE, "Alrik", amount = 1, text = "success"),
            FightEvent(2, FightEventKind.DEATH_SAVE, "Alrik", amount = 1, text = "failure"),
            FightEvent(2, FightEventKind.REVIVED, "Alrik", "Mira", 6, 6, 20),
            FightEvent(2, FightEventKind.HEALING, "Alrik", "Mira", 4, 10, 20),
            FightEvent(2, FightEventKind.TEMP_HP, "Alrik", "Mira", 8),
            FightEvent(2, FightEventKind.CONDITION_ADDED, "Alrik", "Ork", 2, text = "Vergiftet"),
            FightEvent(2, FightEventKind.CONDITION_ADDED, "Alrik", "Ork", 2, text = "Vergiftet")
        )

        val summary = buildFightSummary(events, rounds = 2, fighterOrder = listOf("Alrik", "Mira"))
        assertEquals(2, summary.rounds)
        assertEquals(49, summary.totalDamage)
        assertEquals(10, summary.totalHealing)
        assertEquals("Ork" to 20, summary.biggestHit)
        assertEquals("Runde 2 (12 Sek.) · 49 Schaden gesamt · 10 Heilung · Höchster Treffer: 20 (Ork)", summary.highlightLine())
        assertEquals(listOf("Alrik", "Mira", "Ork"), summary.fighters.map { it.name })

        val alrik = summary.fighters[0]
        assertEquals(
            "Alrik: 20 Schaden erlitten · 10 geheilt · 8 Temp. TP · Rettungswürfe: 1✓ 1✗ · gefallen in Runde 1 · wiederbelebt in Runde 2 · Zustände: Vergiftet",
            alrik.describeLine()
        )
        val mira = summary.fighters[1]
        assertEquals(
            "Mira: 29 Schaden ausgeteilt (3 Treffer, max. 14) · 1 besiegt · 10 Heilung gewirkt",
            mira.describeLine()
        )
        val ork = summary.fighters[2]
        assertEquals(
            "Ork: 20 Schaden ausgeteilt (1 Treffer) · 1 besiegt · 29 Schaden erlitten · gefallen in Runde 1",
            ork.describeLine()
        )
    }

    @Test
    fun summaryTabDisplaysLiveStatsInFightLogContent() {
        val mira = fighter("Mira", hp = 20, entityType = "PC")
        val ork = fighter("Ork", hp = 15)
        FightLog.changeStats(ork, FightEventKind.DAMAGE, 15, ork.stats.value.damage(15), source = mira)

        UiDriver.run(width = 520, height = 600, content = {
            Column(Modifier.fillMaxSize()) {
                fightLogContent(isWindow = true, onNoteAdded = {})
            }
        }) {
            clickLast("Zusammenfassung")
            waitForText("Runde 1 (6 Sek.) · 15 Schaden gesamt · Höchster Treffer: 15 (Mira)")
            waitForText("Mira: 15 Schaden ausgeteilt (1 Treffer) · 1 besiegt")
            waitForText("Ork: 15 Schaden erlitten · gefallen in Runde 1")
        }
    }

    @Test
    fun matchesFilterChecksFighterCategoryAndQuery() {
        val dmg = FightEvent(1, FightEventKind.DAMAGE, "Ork", "Mira", 12, 8, 20)
        val heal = FightEvent(1, FightEventKind.REVIVED, "Alrik", "Mira", 5, 5, 20)
        val cond = FightEvent(1, FightEventKind.CONDITION_ADDED, "Ork", "Mira", 2, text = "Vergiftet")
        val note = FightEvent(1, FightEventKind.NOTE, null, text = "Brücke brennt")

        assertTrue(dmg.matchesFilter("Ork", LogFilter.ALL, ""))
        assertTrue(dmg.matchesFilter("Mira", LogFilter.DAMAGE, ""))
        assertFalse(dmg.matchesFilter("Alrik", LogFilter.ALL, ""))
        assertFalse(dmg.matchesFilter(null, LogFilter.HEALING, ""))
        assertTrue(heal.matchesFilter(null, LogFilter.HEALING, ""))
        assertTrue(cond.matchesFilter(null, LogFilter.CONDITIONS, "vergiftet"))
        assertFalse(cond.matchesFilter(null, LogFilter.CONDITIONS, "blind"))
        assertTrue(note.matchesFilter(null, LogFilter.NOTES, "brücke"))
        assertFalse(note.matchesFilter("Mira", LogFilter.NOTES, ""))
    }

    @Test
    fun standaloneFightLogFiltersByCategoryAndSearchQuery() {
        val mira = fighter("Mira", hp = 20, entityType = "PC")
        val ork = fighter("Ork", hp = 20)
        FightLog.changeStats(ork, FightEventKind.DAMAGE, 7, ork.stats.value.damage(7), source = mira)
        FightLog.addCondition(ork, conditionFor("Vergiftet", 2, isTurnOver = false), turns = 2, source = mira)
        FightLog.note("Fackel erlischt")

        UiDriver.run(width = 520, height = 600, content = {
            Column(Modifier.fillMaxSize()) {
                fightLogContent(isWindow = true, onNoteAdded = {})
            }
        }) {
            waitForText("Mira → Ork: 7 Schaden, TP 13/20")
            waitForText("Notiz: Fackel erlischt")

            clickLast("Schaden")
            waitFor("non-damage hidden") { !isShown("Vergiftet") && !labels.contains("Notiz: Fackel erlischt") }
            assertTrue(isShown("Mira → Ork: 7 Schaden, TP 13/20"))

            clickLast("Suchen…")
            type("xyz-nicht-da")
            waitForText("Keine passenden Einträge")
        }
    }

    @Test
    fun formatLogForClipboardFormatsSummaryRoundsAndEmptyState() {
        assertEquals("Noch nichts passiert", formatLogForClipboard(emptyList(), rounds = 1))

        val entries = listOf(
            LogEntry(FightEvent(1, FightEventKind.DAMAGE, "Ork", "Mira", 12, 8, 20), null, null, false, null),
            LogEntry(FightEvent(2, FightEventKind.NOTE, null, text = "Fackel erlischt"), null, null, false, null)
        )
        val expected = """
            ## Zusammenfassung
            Runde 2 (12 Sek.) · 12 Schaden gesamt · Höchster Treffer: 12 (Mira)

            - Mira: 12 Schaden ausgeteilt (1 Treffer)
            - Ork: 12 Schaden erlitten

            ## Verlauf

            ### Runde 1
            - Mira → Ork: 12 Schaden, TP 8/20

            ### Runde 2
            - Notiz: Fackel erlischt
        """.trimIndent()
        assertEquals(expected, formatLogForClipboard(entries, rounds = 2, fighterOrder = listOf("Mira", "Ork")))
    }

    @Test
    fun fightLogConsoleShowsNewestEntryAndAppendsAtBottom() {
        val mira = fighter("Mira", hp = 20, maxHp = 30, entityType = "PC")
        val goblin = fighter("Goblin", hp = 200, maxHp = 200)
        GroupManager.currentRound = 1
        repeat(28) { i -> FightLog.note("Runde 1 Eintrag ${i + 1}") }
        GroupManager.currentRound = 2
        repeat(28) { i -> FightLog.note("Runde 2 Eintrag ${i + 1}") }
        GroupManager.currentRound = 3
        FightLog.changeStats(goblin, FightEventKind.DAMAGE, 7, goblin.stats.value.damage(7), source = mira)
        FightLog.addCondition(goblin, conditionFor("Vergiftet", 2, isTurnOver = false), turns = 2, source = mira)
        FightLog.changeStats(mira, FightEventKind.HEALING, 4, mira.stats.value.heal(4), source = mira)
        FightLog.note("Die Brücke brennt")
        assertEquals(60, FightLog.entries.size)
        val lastInitial = FightLog.entries.last().event.describe()

        UiDriver.run(content = { App(mutableStateOf("x")) }) {
            press(Key.R, alt = true)
            waitForText(lastInitial)
            assertTrue(isShown("── Runde 3 ──"))

            FightLog.changeStats(goblin, FightEventKind.DAMAGE, 200, goblin.stats.value.damage(200), source = mira)
            val added = FightLog.entries.last().event.describe()
            waitForText(added)
            screenshot("fight-log-console")
        }
    }

    @Test
    fun fightLogWindowContentAddsMultipleNotesWithoutApp() {
        UiDriver.run(width = 520, height = 600, content = {
            Column(Modifier.fillMaxSize()) {
                fightLogContent(isWindow = true, onNoteAdded = {})
            }
        }) {
            type("Erste Notiz")
            press(Key.Enter)
            waitForText("Notiz: Erste Notiz")
            assertEquals(listOf("Erste Notiz"), FightLog.entries.map { it.event.text })
            assertFalse(labels.contains("Erste Notiz"))

            type("Zweite Notiz")
            press(Key.Enter)
            waitForText("Notiz: Zweite Notiz")
            assertEquals(listOf("Erste Notiz", "Zweite Notiz"), FightLog.entries.map { it.event.text })
        }
    }

    @Test
    fun openAsWindowClosesOverlayAndKeepsSingleVerlaufWindow() {
        try {
            UiDriver.run(content = { App(mutableStateOf("x")) }) {
                press(Key.R, alt = true)
                waitFor("overlay open") { Overlay.isActive }
                clickLast("Open as window")
                waitFor("overlay closed") { !Overlay.isActive }
                assertEquals(listOf("Verlauf"), WindowManager.windowList.map { it.title.value })

                press(Key.R, alt = true)
                waitFor("overlay open again") { Overlay.isActive }
                clickLast("Open as window")
                waitFor("overlay closed again") { !Overlay.isActive }
                assertEquals(listOf("Verlauf"), WindowManager.windowList.map { it.title.value })
            }
        } finally {
            WindowManager.windowList.filter { it.title.value == "Verlauf" }.forEach(WindowManager::removeWindow)
        }
    }
}
