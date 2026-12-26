package de.luca.dnd_fight_manager_kmp

import androidx.compose.runtime.mutableStateOf
import de.luca.dnd_exchange.*
import kotlin.test.*

class CombatTest {
    @BeforeTest
    @AfterTest
    fun clear() {
        GroupManager.deleteEverything()
        GroupManager.fighters.clear()
        GroupManager.currentIndex = 0
        GroupManager.currentRound = 1
        Overlay.closeOverlay()
        FightLog.clear()
        Notices.clear()
    }

    private fun fighter(name: String, hp: Int? = 10, skip: Boolean = true) =
        Fighter(mutableStateOf(name), stats = mutableStateOf(CombatStats(maxHp = hp, hp = hp)), skipWhenDown = mutableStateOf(skip))
            .also(GroupManager.freeGroup.value::addFighter)

    private val current get() = GroupManager.fighters[GroupManager.currentIndex].name.value to GroupManager.currentRound

    private fun remaining(fighter: Fighter) =
        fighter.conditions.value.single().remaining(GroupManager.fighters.indexOf(fighter) < GroupManager.currentIndex)

    @Test
    fun damageUsesTemporaryHitPointsFirstAndStaysInRange() {
        val stats = CombatStats(15, 20, 10, 4)
        assertEquals(stats.copy(tempHp = 1), stats.damage(3))
        assertEquals(stats.copy(hp = 7, tempHp = 0), stats.damage(7))
        assertEquals(0, stats.damage(99).hp)
        assertEquals(stats.copy(hp = 20), stats.heal(99))
        assertEquals(25, CombatStats(maxHp = 20, hp = 25).heal(3).hp)
        assertEquals(CombatStats(), CombatStats().damage(5))
    }

    @Test
    fun defeatedMonstersAreSkippedButPlayersAreNot() {
        fighter("A")
        val monster = fighter("B")
        val player = fighter("C", skip = false)
        val last = fighter("D")
        listOf(monster, player, last).forEach { it.stats.value = it.stats.value.damage(99) }
        val turns = List(3) { GroupManager.nextTurn(); current }
        assertEquals(listOf("C" to 1, "A" to 2, "C" to 2), turns)
        assertEquals(listOf("A" to 2, "C" to 1), List(2) { GroupManager.previousTurn(); current })
    }

    @Test
    fun turnsEndEvenIfEveryoneIsDefeated() {
        repeat(2) { fighter("X$it", hp = 0) }
        GroupManager.nextTurn()
        GroupManager.nextTurn()
        assertEquals("X0" to 2, current)
        clear()
        GroupManager.nextTurn()
        GroupManager.previousTurn()
        assertEquals(0, GroupManager.currentIndex)
    }

    @Test
    fun conditionsCountTheTurnsOfTheirFighterAndGoingBackRestoresThem() {
        val a = fighter("A")
        val b = fighter("B")
        fighter("C")
        GroupManager.nextTurn() // The turn of A is over, B has the turn
        a.conditions.value = listOf(conditionFor("Blind", 2, isTurnOver = true))
        b.conditions.value = listOf(conditionFor("Blind", 1, isTurnOver = false))
        assertEquals(2 to 1, remaining(a) to remaining(b))
        GroupManager.nextTurn()
        assertEquals(2 to 0, remaining(a) to remaining(b))
        GroupManager.nextTurn()
        assertEquals(2, remaining(a))
        GroupManager.nextTurn()
        assertEquals(1, remaining(a))
        repeat(2) { GroupManager.previousTurn() }
        assertEquals(2 to 0, remaining(a) to remaining(b))
        assertNull(Condition("Taub", null).remaining(true))
    }

    @Test
    fun removingSomeoneEarlierKeepsTheTurn() {
        val a = fighter("A")
        fighter("B")
        GroupManager.nextTurn()
        GroupManager.freeGroup.value.deleteFighter(a)
        assertEquals("B" to 1, current)
    }

    @Test
    fun savingKeepsWoundsAndTheRemainingTurns() {
        val a = fighter("A")
        fighter("B")
        a.stats.value = CombatStats(null, 20, 8, 3)
        GroupManager.currentRound = 4
        a.conditions.value = listOf(conditionFor("Von; Hexe,: verflucht", 2, false), Condition("Taub", null), Condition("Alt", 1))
        GroupManager.nextTurn()
        val loaded = Data.getFighterFromLine(a.toString())
        assertEquals(a.stats.value, loaded.stats.value)
        assertTrue(loaded.skipWhenDown.value)
        assertNull(loaded.entity)
        assertEquals(listOf("Von; Hexe,: verflucht" to 1, "Taub" to null), loaded.conditions.value.map { it.name to it.remaining(false, round = 1) })
    }

    @Test
    fun conditionEffectsSaveAndLoadAndStayCompatibleWithOlderLines() {
        val plain = fighter("A")
        plain.conditions.value = listOf(conditionFor("Blind", 2, false), Condition("Taub", null))
        assertTrue(plain.toString().endsWith(";;Blind:2,Taub:"))

        val a = fighter("B")
        val d5 = ConditionEffect(isHealing = false, amount = 5, atEnd = false)
        val d5e = ConditionEffect(isHealing = false, amount = 5, atEnd = true)
        val h = ConditionEffect(isHealing = true, amount = null, atEnd = false)
        val he = ConditionEffect(isHealing = true, amount = null, atEnd = true)
        a.conditions.value = listOf(
            conditionFor("Brennend", 3, false, effect = d5),
            conditionFor("Brennend Ende", 3, false, effect = d5e),
            Condition("Von; Hexe,:", null, effect = h),
            Condition("Von; Hexe,: Ende", null, effect = he)
        )
        val loaded = Data.getFighterFromLine(a.toString())
        assertEquals(
            listOf(
                Triple("Brennend", 3, d5),
                Triple("Brennend Ende", 3, d5e),
                Triple("Von; Hexe,:", null, h),
                Triple("Von; Hexe,: Ende", null, he)
            ),
            loaded.conditions.value.map { Triple(it.name, it.remaining(false, round = 1), it.effect) }
        )

        val oldLoaded = conditionsFromText("Blind:2,Taub:")
        assertEquals(listOf(Condition("Blind", 2, null), Condition("Taub", null, null)), oldLoaded)

        val unknownEffect = conditionsFromText("Blind:2:X9")
        assertEquals(listOf(Condition("Blind", 2, null)), unknownEffect)

        assertNull(effectFromText("D0"))
        assertNull(effectFromText("D10000"))
        assertNull(effectFromText("X9"))
    }

    @Test
    fun copiesAreUnhurt() {
        val a = fighter("A")
        a.stats.value = a.stats.value.damage(4).copy(tempHp = 2)
        a.conditions.value = listOf(Condition("Taub", null))
        val copy = a.copy()
        assertEquals(CombatStats(maxHp = 10, hp = 10) to emptyList(), copy.stats.value to copy.conditions.value)
        copy.stats.value = copy.stats.value.damage(1)
        assertEquals(6, a.stats.value.hp)
    }

    @Test
    fun aFightBringsItsValues() {
        startFight(Fight("x", listOf(
            Participant(EntityRef("1", null), "Mira", "PC", null, stats = CombatStats(18, 23, 9, 5)),
            Participant(EntityRef("2", null), "Goblin", "Monster", null, 2, stats = CombatStats(15, 7))
        )))
        val (mira, goblin, other) = GroupManager.fighters
        assertEquals(CombatStats(18, 23, 9, 5) to false, mira.stats.value to mira.skipWhenDown.value)
        assertEquals(CombatStats(15, 7, 7) to true, goblin.stats.value to goblin.skipWhenDown.value)
        goblin.stats.value = goblin.stats.value.damage(7)
        assertEquals(7, other.stats.value.hp)
    }

    @Test
    fun hpChangeTracksTotalHitPointsAndIgnoresMissingOrArmorOnly() {
        assertEquals(-3, hpChange(CombatStats(maxHp = 20, hp = 10, tempHp = 4), CombatStats(maxHp = 20, hp = 10, tempHp = 1)))
        assertEquals(5, hpChange(CombatStats(maxHp = 20, hp = 10), CombatStats(maxHp = 20, hp = 15)))
        assertEquals(0, hpChange(CombatStats(), CombatStats(maxHp = 20, hp = 20)))
        assertEquals(0, hpChange(CombatStats(14, 20, 10), CombatStats(17, 20, 10)))
    }

    @Test
    fun sumOfAddsNumbersCapsAt9999AndHandlesEdgeCases() {
        assertEquals(16, sumOf("8+5+3"))
        assertEquals(8, sumOf("8+"))
        assertNull(sumOf("+"))
        assertNull(sumOf(""))
        assertEquals(9999, sumOf("9999+9999"))
        assertEquals(9999, sumOf("9".repeat(20)))
    }

    @Test
    fun deathSavesPersistResetOnHealingRestoreOnUndoAndHideForMonsters() {
        val hero = fighter("Mira", hp = 0, skip = false)
        hero.stats.value = CombatStats(maxHp = 20, hp = 0)
        hero.deathSaves.value = DeathSaves(successes = 2, failures = 1)

        val loaded = Data.getFighterFromLine(hero.toString())
        assertEquals(DeathSaves(2, 1), loaded.deathSaves.value)
        assertEquals(DeathSaves(), hero.copy().deathSaves.value)

        FightLog.changeStats(hero, FightEventKind.HEALING, 5, hero.stats.value.heal(5))
        assertEquals(5, hero.stats.value.hp)
        assertEquals(DeathSaves(), hero.deathSaves.value)

        FightLog.undo()
        assertEquals(0, hero.stats.value.hp)
        assertEquals(DeathSaves(2, 1), hero.deathSaves.value)

        // Monster with skipWhenDown shows no death saves in UI
        clear()
        fighter("Goblin", hp = 0, skip = true)
        UiDriver.run(content = { App(mutableStateOf("x")) }) {
            assertFalse(isShown("Rettung 1"))
        }

        // Character at 0 HP shows death saves, clicking Rettung 3 toggles "stabil"
        clear()
        val pc = fighter("Mira", hp = 0, skip = false)
        pc.stats.value = CombatStats(maxHp = 20, hp = 0)
        UiDriver.run(content = { App(mutableStateOf("x")) }) {
            click("Rettung 3")
            click("Nur stabil")
            waitForText("stabil")
            assertEquals(3, pc.deathSaves.value.successes)

            click("Rettung 3")
            waitFor("stabil gone") { !isShown("stabil") }
            assertEquals(2, pc.deathSaves.value.successes)
        }
    }

    @Test
    fun threeDeathSaveSuccessesOfferReviveAndCanBeUndone() {
        val pc = fighter("Mira", hp = 0, skip = false)
        pc.stats.value = CombatStats(maxHp = 20, hp = 0)
        UiDriver.run(content = { App(mutableStateOf("x")) }) {
            click("Rettung 3")
            waitForText("Mira wiederbeleben?")
            screenshot("revive-dialog")
            click("Wiederbeleben")
            waitFor("overlay closed") { !Overlay.isActive }
            assertEquals(1, pc.stats.value.hp)
            assertEquals(DeathSaves(), pc.deathSaves.value)
            assertEquals(listOf(FightEventKind.DEATH_SAVE, FightEventKind.REVIVED), FightLog.entries.map { it.event.kind })

            FightLog.undo()
            frames()
            assertEquals(0, pc.stats.value.hp)
            assertEquals(DeathSaves(successes = 3, failures = 0), pc.deathSaves.value)
            assertFalse(Overlay.isActive)

            click("stabil")
            waitForText("Mira wiederbeleben?")
            click("Nur stabil")
            waitFor("overlay closed") { !Overlay.isActive }

            FightLog.undo()
            frames()
            assertEquals(DeathSaves(successes = 0, failures = 0), pc.deathSaves.value)
            assertTrue(FightLog.entries.isEmpty())

            pc.deathSaves.value = DeathSaves(successes = 0, failures = 3)
            frames()
            click("Rettung 3")
            assertEquals(3, pc.deathSaves.value.successes)
            assertFalse(Overlay.isActive)
        }
    }
}
