package de.luca.dnd_fight_manager_kmp

import androidx.compose.runtime.mutableStateOf
import de.luca.dnd_exchange.*
import java.io.File
import kotlin.random.Random
import kotlin.test.*

class InitiativeTest {
    @BeforeTest
    @AfterTest
    fun clear() {
        GroupManager.deleteEverything()
        GroupManager.fighters.clear()
        GroupManager.currentIndex = 0
        GroupManager.currentRound = 1
        GroupManager.notepad = ""
        Overlay.closeOverlay()
    }

    @OptIn(kotlin.uuid.ExperimentalUuidApi::class)
    private fun group(name: String, vararg initiatives: Int, bonus: Int = 0) = Group(name = mutableStateOf(name)).also { group ->
        GroupManager.add(group)
        initiatives.forEachIndexed { index, value ->
            group.addFighter(Fighter(mutableStateOf("$name$index"), initiative = mutableStateOf(value), entity = EntityRef(name, null), initiativeBonus = bonus))
        }
    }

    private val order get() = GroupManager.fighters.map { it.name.value }
    private fun Group.values() = fighters.value.map { it.initiative.value }

    @Test
    fun typedValuesStayAndTheBonusOnlyChangesTheOrder() {
        val players = group("P", 12, 8)
        val goblins = group("G", 10)
        repeat(2) { applyInitiative(mapOf(players to InitiativeRule(), goblins to InitiativeRule(modifier = 5))) }
        assertEquals(listOf("G0", "P0", "P1"), order)
        assertEquals(listOf(10), goblins.values())
    }

    @Test
    fun whoeverIsAlwaysFirstBeatsEveryValue() {
        val players = group("P", 30)
        val goblins = group("G", 1)
        applyInitiative(mapOf(players to InitiativeRule(modifier = 10), goblins to InitiativeRule(alwaysFirst = true)))
        assertEquals(listOf("G0", "P0"), order)
    }

    @Test
    fun rollsStayInRangeAndUseTheBonus() {
        val goblins = group("G", *IntArray(200), bonus = 2)
        setInitiative(goblins, InitiativeRule(InitiativeMode.ROLL_EACH), Random(1))
        assertEquals((3..22).toSet(), goblins.values().toSet())
        fun average(kind: RollKind) = setInitiative(goblins, InitiativeRule(InitiativeMode.ROLL_EACH, roll = kind), Random(1)).let { goblins.values().average() }
        assertTrue(average(RollKind.DISADVANTAGE) + 3 < average(RollKind.NORMAL))
        assertTrue(average(RollKind.NORMAL) + 1.5 < average(RollKind.ADVANTAGE))
        setInitiative(goblins, InitiativeRule(InitiativeMode.ROLL_ONCE), Random(1))
        assertEquals(1, goblins.values().toSet().size)
        setInitiative(goblins, InitiativeRule(InitiativeMode.FIXED, fixedValue = 20))
        assertEquals(setOf(20), goblins.values().toSet())
    }

    @Test
    fun theTurnStaysWithTheSameFighterAndOldRollsAreNotRepeated() {
        val players = group("P", 15, 5)
        val goblins = group("G", 0)
        GroupManager.currentRound = 2
        GroupManager.currentIndex = 1
        applyInitiative(mapOf(players to InitiativeRule(), goblins to InitiativeRule(InitiativeMode.FIXED, 10, modifier = 1)))
        assertEquals(listOf("P0", "G0", "P1"), order)
        assertEquals("P1", GroupManager.fighters[GroupManager.currentIndex].name.value)
        assertEquals(InitiativeRule(InitiativeMode.MANUAL, 10, modifier = 1), goblins.rule.value)
    }

    @Test
    fun aFightWithRollsAsksBeforeRolling() {
        val rule = InitiativeRule(InitiativeMode.ROLL_EACH, modifier = 5)
        fun fight(rule: InitiativeRule) = Fight("x", listOf(Participant(EntityRef("1", null), "Goblin", "Monster", null, 2, 3, rule)), "Falle")
        startFight(fight(rule))
        assertTrue(Overlay.isActive)
        assertEquals("Falle", GroupManager.notepad)
        assertEquals(rule, GroupManager.groups.single().rule.value)
        assertTrue(GroupManager.fighters.all { it.initiative.value == 0 && it.initiativeBonus == 3 })
        Overlay.closeOverlay()
        startFight(fight(InitiativeRule(modifier = 5)))
        assertFalse(Overlay.isActive)
    }

    @Test
    fun savesKeepRulesAndBonusAndOlderSavesStillLoad() {
        val folder = File(System.getProperty("user.home"), "DnD-Fight-Manager-KMP").also { it.mkdirs() }
        File(folder, "rules.txt").writeText("""
            Goblins;;1.0,0.0,0.0,1.0;;id;;MANUAL,20,NORMAL,5,true
            {{
            id;;Goblin;;Info;;12;;e,;;3
            }}
            Alt;;1.0,0.0,0.0,1.0;;id
            {{
            id;;Ork;;Info;;7
            }}
            Notepad:
            = x
        """.trimIndent())
        val (goblins, old) = Data.load("rules")
        assertEquals(InitiativeRule(modifier = 5, alwaysFirst = true), goblins.rule.value)
        assertEquals(3, goblins.fighters.value.single().initiativeBonus)
        assertEquals("e,;;3", goblins.fighters.value.single().toString().substringAfter(";;12;;"))
        assertEquals(InitiativeRule(), old.rule.value)
        assertEquals(7, old.fighters.value.single().initiative.value)
    }
}
