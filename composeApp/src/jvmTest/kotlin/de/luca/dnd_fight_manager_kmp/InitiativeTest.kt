package de.luca.dnd_fight_manager_kmp

import de.luca.dnd_exchange.*
import java.io.File
import kotlin.test.*

/** Initiative is only typed in. Files from the time when it could be rolled still have to work. */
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

    @Test
    fun aFightWithRulesOpensNoWindowAndRollsNothing() {
        val rule = InitiativeRule(InitiativeMode.ROLL_EACH, modifier = 5)
        startFight(Fight("x", listOf(Participant(EntityRef("1", null), "Goblin", "Monster", null, 2, 3, rule)), "Falle"))
        assertFalse(Overlay.isActive)
        assertEquals("Falle", GroupManager.notepad)
        assertEquals(listOf(0, 0), GroupManager.fighters.map { it.initiative.value })
    }

    @Test
    fun savesWithRulesAndBonusStillLoad() {
        val folder = File(System.getProperty("user.home"), "DnD-Fight-Manager-KMP").also { it.mkdirs() }
        File(folder, "rules.txt").writeText("""
            Goblins;;1.0,0.0,0.0,1.0;;id;;MANUAL,20,NORMAL,5,true
            {{
            id;;Goblin;;Info;;12;;e,;;3;;15,7,4,0,true
            }}
            Alt;;1.0,0.0,0.0,1.0;;id
            {{
            id;;Ork;;Info;;7
            }}
            Notepad:
            = x
        """.trimIndent())
        val (goblins, old) = Data.load("rules")
        val goblin = goblins.fighters.value.single()
        assertEquals(12, goblin.initiative.value)
        assertEquals(EntityRef("e", null), goblin.entity)
        assertEquals(goblin.stats.value, Data.getFighterFromLine(goblin.toString()).stats.value)
        assertNotEquals(CombatStats(), goblin.stats.value)
        assertEquals("e,;;0", goblin.toString().split(";;").subList(4, 6).joinToString(";;"))
        assertEquals(7, old.fighters.value.single().initiative.value)
        assertEquals("x", GroupManager.notepad)
    }
}
