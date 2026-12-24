package de.luca.dnd_fight_manager_kmp

import de.luca.dnd_exchange.*
import java.io.File
import java.io.StringReader
import java.util.Properties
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
        FightLog.clear()
        Notices.clear()
    }

    @Test
    fun aFightWithRulesOpensNoWindowAndRollsNothing() {
        val text = """
            formatVersion=1
            name=x
            notes=Falle
            participants=1
            participant.0.entityId=1
            participant.0.name=Goblin
            participant.0.type=Monster
            participant.0.count=2
            participant.0.initiativeBonus=3
            participant.0.initiative=ROLL_EACH,20,NORMAL,5,false
        """.trimIndent()
        val fight = Properties().apply { load(StringReader(text)) }.toFight()
        startFight(fight)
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
