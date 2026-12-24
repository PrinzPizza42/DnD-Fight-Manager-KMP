package de.luca.dnd_fight_manager_kmp

import androidx.compose.runtime.mutableStateOf
import de.luca.dnd_exchange.*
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
}
