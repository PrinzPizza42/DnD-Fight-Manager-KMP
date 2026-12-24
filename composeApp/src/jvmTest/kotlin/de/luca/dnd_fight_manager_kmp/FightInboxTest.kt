package de.luca.dnd_fight_manager_kmp

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.Color
import de.luca.dnd_exchange.*
import java.io.File
import java.nio.file.Files
import kotlin.test.*

class FightInboxTest {
    private val root: File = Files.createTempDirectory("inbox").toFile()
    private val exchange = ExchangeFolder(root)
    private val inbox = FightInbox(exchange)

    private val fight = Fight(
        "Wald/Brücke",
        listOf(
            Participant(EntityRef("m", "/tmp/a;;b,c"), "Goblin", "Monster", "#00FF00", 3),
            Participant(EntityRef("p", null), "Mira", "PC", "#FF0000"),
            Participant(EntityRef("q", null), "Liufre", "PC", null)
        )
    )

    @BeforeTest
    fun clear() {
        GroupManager.deleteEverything()
        GroupManager.fighters.clear() // Data.load leaves some that belong to no known group
        GroupManager.notepad = ""
        Overlay.closeOverlay()
        FightLog.clear()
        Notices.clear()
    }

    @AfterTest
    fun tearDown() {
        clear()
        root.deleteRecursively()
    }

    private fun send() {
        exchange.send(fight)
        inbox.receive(exchange.newestFight()!!)
    }

    private val names get() = GroupManager.fighters.map { it.name.value }

    @Test
    fun anEmptyAppTakesTheFightOverAtOnce() {
        GroupManager.currentRound = 4
        send()
        assertFalse(Overlay.isActive)
        assertEquals(listOf("Mira", "Liufre", "Goblin 1", "Goblin 2", "Goblin 3"), names)
        assertEquals(listOf("Spieler" to Color.Red, "Goblin" to Color.Green), GroupManager.groups.map { it.name.value to it.color.value })
        assertTrue(GroupManager.fighters.all { it.group.value in GroupManager.groups })
        assertEquals(1, GroupManager.currentRound)
        assertEquals("Wald_Brücke", GroupManager.currentListName.value)
        assertNull(exchange.newestFight())
    }

    @Test
    fun aRunningFightIsOnlyReplacedAfterAsking() {
        GroupManager.freeGroup.value.addFighter(Fighter(mutableStateOf("Ork")))
        GroupManager.notepad = "wichtig"
        send()
        assertTrue(Overlay.isActive)
        assertEquals(listOf("Ork"), names)
        assertEquals("wichtig", GroupManager.notepad)
        assertNotNull(exchange.newestFight())
    }

    @Test
    fun notesAloneAreAlsoProtected() {
        GroupManager.notepad = "wichtig"
        send()
        assertTrue(Overlay.isActive)
        assertEquals("wichtig", GroupManager.notepad)
    }

    @Test
    fun aDamagedFileIsReportedAndRemoved() {
        File(root, "fights").mkdirs()
        File(root, "fights/1.properties").writeText("formatVersion=1")
        inbox.receive(exchange.newestFight()!!)
        assertTrue(Overlay.isActive)
        assertNull(exchange.newestFight())
    }

    @Test
    fun theEntityIsSavedAndOldLinesStayReadable() {
        startFight(fight)
        for (fighter in GroupManager.fighters) {
            assertEquals(fighter.entity, Data.getFighterFromLine(fighter.toString()).entity)
            assertEquals(fighter.entity, fighter.copy().entity)
        }
        val old = Data.getFighterFromLine("some-id;;Ork;;Info;;12")
        assertEquals(listOf("Ork", "Info", 12, null), listOf(old.name.value, old.extraInfo.value, old.initiative.value, old.entity))
        assertEquals(3, Fighter().toString().split(";;").size - 1)
    }

    @Test
    fun aSavedFightLoadsWithItsEntities() {
        startFight(fight)
        val folder = File(System.getProperty("user.home"), "DnD-Fight-Manager-KMP").also { it.mkdirs() }
        val lines = GroupManager.groups.flatMap { group ->
            listOf("${group.name.value};;1.0,0.0,0.0,1.0;;id", "{{") + group.fighters.value.map { it.toString() } + "}}"
        }
        File(folder, "test.txt").writeText(lines.joinToString("\n"))
        val expected = GroupManager.fighters.map { it.name.value to it.entity }
        GroupManager.deleteEverything()
        assertEquals(expected, Data.load("test").flatMap { it.fighters.value }.map { it.name.value to it.entity })
    }

    @Test
    fun teamsBecomeGroupsInOrderWithTheirColorsAndMembers() {
        startFight(
            Fight(
                "Überfall",
                listOf(
                    Participant(EntityRef("p", null), "Mira", "PC", "#FF0000", team = 0),
                    Participant(EntityRef("n", null), "Guard", "NPC", "#00FF00", team = 0),
                    Participant(EntityRef("m", null), "Goblin", "Monster", "#0000FF", count = 3, team = 1)
                ),
                teams = listOf(Team("Helden", "#3B82F6"), Team("Bande", "#EF4444"), Team("Leer", "#111111"))
            )
        )
        assertEquals(
            listOf("Helden" to Color(0xFF3B82F6), "Bande" to Color(0xFFEF4444)),
            GroupManager.groups.map { it.name.value to it.color.value }
        )
        assertEquals(
            listOf(listOf("Mira", "Guard"), listOf("Goblin 1", "Goblin 2", "Goblin 3")),
            GroupManager.groups.map { group -> group.fighters.value.map { it.name.value } }
        )
    }

    @Test
    fun numbersRunAcrossTeamsForTheSameEntity() {
        val goblin = EntityRef("g", null)
        startFight(
            Fight(
                "Goblinstreit",
                listOf(
                    Participant(goblin, "Goblin", "Monster", null, count = 3, team = 0),
                    Participant(goblin, "Goblin", "Monster", null, count = 2, team = 1)
                ),
                teams = listOf(Team("Nord", "#3B82F6"), Team("Süd", "#EF4444"))
            )
        )
        assertEquals(listOf("Goblin 1", "Goblin 2", "Goblin 3", "Goblin 4", "Goblin 5"), names)
        assertEquals(
            listOf(listOf("Goblin 1", "Goblin 2", "Goblin 3"), listOf("Goblin 4", "Goblin 5")),
            GroupManager.groups.map { group -> group.fighters.value.map { it.name.value } }
        )
    }

    @Test
    fun teamsAndParticipantsWithoutATeamEachGetAGroup() {
        startFight(
            Fight(
                "Gemischt",
                listOf(
                    Participant(EntityRef("p", null), "Mira", "PC", "#FF0000", team = 0),
                    Participant(EntityRef("m", null), "Wolf", "Monster", "#00FF00")
                ),
                teams = listOf(Team("   ", "#3B82F6"))
            )
        )
        assertEquals(
            listOf("?" to Color(0xFF3B82F6), "Wolf" to Color.Green),
            GroupManager.groups.map { it.name.value to it.color.value }
        )
        assertEquals(
            listOf(listOf("Mira"), listOf("Wolf")),
            GroupManager.groups.map { group -> group.fighters.value.map { it.name.value } }
        )
    }
}
