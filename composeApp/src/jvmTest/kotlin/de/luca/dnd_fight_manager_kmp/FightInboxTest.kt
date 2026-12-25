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

    @Test
    fun reinforcementsContinueNumbersAndKeepRunningFightState() {
        val goblinRef = EntityRef("g", "/p")
        val miraRef = EntityRef("p", "/p")
        startFight(
            Fight(
                "Kampf",
                listOf(
                    Participant(miraRef, "Mira", "PC", "#FF0000", team = 0),
                    Participant(goblinRef, "Goblin", "Monster", "#00FF00", count = 2, team = 1)
                ),
                notes = "Wichtig",
                projectPath = "/p",
                teams = listOf(Team("Helden", "#FF0000"), Team("Gegner", "#00FF00"))
            )
        )
        GroupManager.currentRound = 2
        GroupManager.currentIndex = 1 // Goblin 1 has the turn

        val added = addReinforcements(
            Fight(
                "Verstärkung",
                listOf(Participant(goblinRef, "Goblin", "Monster", "#00FF00", count = 2))
            )
        )
        assertEquals(listOf("Goblin 3", "Goblin 4"), added.map { it.name.value })
        assertEquals(listOf("Mira", "Goblin 1", "Goblin 2", "Goblin 3", "Goblin 4"), names)
        assertEquals("Gegner", added[0].group.value.name.value)
        assertEquals(1, GroupManager.currentIndex)
        assertEquals(2, GroupManager.currentRound)
        assertEquals("Wichtig", GroupManager.notepad)
        assertEquals(listOf(FightEventKind.JOINED, FightEventKind.JOINED), FightLog.entries.map { it.event.kind })
    }

    @Test
    fun reinforcementNumberingHandlesDeletionsSingleAndFirstFighter() {
        val goblinRef = EntityRef("g", null)
        val wolfRef = EntityRef("w", null)
        val orkRef = EntityRef("o", null)
        startFight(
            Fight(
                "Kampf",
                listOf(
                    Participant(goblinRef, "Goblin", "Monster", null, count = 3),
                    Participant(wolfRef, "Wolf", "Monster", null, count = 1)
                )
            )
        )
        val goblin2 = GroupManager.fighters.first { it.name.value == "Goblin 2" }
        goblin2.group.value.deleteFighter(goblin2)

        val moreGoblins = addReinforcements(Fight("x", listOf(Participant(goblinRef, "Goblin", "Monster", null, count = 1))))
        assertEquals(listOf("Goblin 4"), moreGoblins.map { it.name.value })

        val secondWolf = addReinforcements(Fight("x", listOf(Participant(wolfRef, "Wolf", "Monster", null, count = 1))))
        assertEquals(listOf("Wolf 2"), secondWolf.map { it.name.value })
        assertTrue("Wolf" in names)

        val firstOrk = addReinforcements(Fight("x", listOf(Participant(orkRef, "Ork", "Monster", null, count = 1))))
        assertEquals(listOf("Ork"), firstOrk.map { it.name.value })
    }

    @Test
    fun reinforcementGroupsMatchExistingOrCreateWithColorAndGroupPlayers() {
        val guardRef = EntityRef("g1", null)
        val scoutRef = EntityRef("g2", null)
        val pc1Ref = EntityRef("pc1", null)
        val pc2Ref = EntityRef("pc2", null)

        val firstGuard = addReinforcements(
            Fight("x", listOf(Participant(guardRef, "Wache", "NPC", null, team = 0)), teams = listOf(Team("Wachen", "#123456")))
        ).single()
        assertEquals("Wachen", firstGuard.group.value.name.value)
        assertEquals(Color(0xFF123456), firstGuard.group.value.color.value)

        val secondGuard = addReinforcements(
            Fight("x", listOf(Participant(scoutRef, "Späher", "NPC", null, team = 0)), teams = listOf(Team("Wachen", "#654321")))
        ).single()
        assertSame(firstGuard.group.value, secondGuard.group.value)

        val mira = addReinforcements(Fight("x", listOf(Participant(pc1Ref, "Mira", "PC", "#FF0000")))).single()
        assertEquals("Spieler", mira.group.value.name.value)
        val liufre = addReinforcements(Fight("x", listOf(Participant(pc2Ref, "Liufre", "PC", "#00FF00")))).single()
        assertSame(mira.group.value, liufre.group.value)
    }

    @Test
    fun receivingSameReinforcementFileTwiceAddsOnlyOnce() {
        val rf = Fight("x", listOf(Participant(EntityRef("o", null), "Ork", "Monster", null)))
        exchange.sendReinforcements(rf)
        val received = exchange.waitingReinforcements().single()

        inbox.receiveReinforcements(received)
        inbox.receiveReinforcements(received)

        assertEquals(listOf("Ork"), names)
        assertEquals(listOf("Dazugekommen: Ork"), Notices.all.map { it.text })
        assertTrue(exchange.waitingReinforcements().isEmpty())
    }

    @Test
    fun waitingTeamsGoToWaitingListAndKeepNumberingOrder() {
        val goblin = EntityRef("g", "/p")
        val captain = EntityRef("c", "/p")

        fun checkOrder(waitingFirst: Boolean) {
            clear()
            val teams = if (waitingFirst) {
                listOf(Team("Wachen", "#3B82F6", isWaiting = true), Team("Bande", "#EF4444"))
            } else {
                listOf(Team("Bande", "#EF4444"), Team("Wachen", "#3B82F6", isWaiting = true))
            }
            val bandeIndex = if (waitingFirst) 1 else 0
            val wachenIndex = if (waitingFirst) 0 else 1
            val participants = if (waitingFirst) {
                listOf(
                    Participant(goblin, "Goblin", "Monster", null, count = 2, team = wachenIndex, stats = CombatStats(15, 7)),
                    Participant(captain, "Hauptmann", "NPC", null, count = 1, team = wachenIndex, stats = CombatStats(17, 40)),
                    Participant(goblin, "Goblin", "Monster", null, count = 2, team = bandeIndex, stats = CombatStats(15, 7))
                )
            } else {
                listOf(
                    Participant(goblin, "Goblin", "Monster", null, count = 2, team = bandeIndex, stats = CombatStats(15, 7)),
                    Participant(goblin, "Goblin", "Monster", null, count = 2, team = wachenIndex, stats = CombatStats(15, 7)),
                    Participant(captain, "Hauptmann", "NPC", null, count = 1, team = wachenIndex, stats = CombatStats(17, 40))
                )
            }
            startFight(Fight("Überfall", participants, teams = teams))

            assertEquals(listOf("Goblin 1", "Goblin 2"), names)
            assertEquals(listOf("Bande"), GroupManager.groups.map { it.name.value })
            val waitingGroup = WaitingList.groups.single()
            assertEquals("Wachen", waitingGroup.name)
            assertEquals(Color(0xFF3B82F6), waitingGroup.color)
            assertEquals(listOf("Goblin 3", "Goblin 4", "Hauptmann"), waitingGroup.fighters.map { it.name.value })
            assertEquals(CombatStats(15, 7, 7), waitingGroup.fighters[0].stats.value)
            assertEquals(goblin, waitingGroup.fighters[0].entity)
            assertEquals("Monster", waitingGroup.fighters[0].entityType)
            assertEquals(CombatStats(17, 40, 40), waitingGroup.fighters[2].stats.value)
            assertEquals(captain, waitingGroup.fighters[2].entity)
            assertEquals("NPC", waitingGroup.fighters[2].entityType)
        }

        checkOrder(waitingFirst = false)
        checkOrder(waitingFirst = true)

        val extra = addReinforcements(Fight("x", listOf(Participant(goblin, "Goblin", "Monster", null, count = 1))))
        assertEquals(listOf("Goblin 5"), extra.map { it.name.value })
        assertEquals("Bande", extra.single().group.value.name.value)
    }

    @Test
    fun fightWithOnlyWaitingTeamsProtectsAgainstReplacement() {
        val waitingOnly = Fight(
            "Hinterhalt",
            listOf(Participant(EntityRef("g", null), "Goblin", "Monster", null, count = 2, team = 0)),
            teams = listOf(Team("Wachen", "#3B82F6", isWaiting = true))
        )
        exchange.send(waitingOnly)
        inbox.receive(exchange.newestFight()!!)
        assertFalse(Overlay.isActive)
        assertTrue(GroupManager.fighters.isEmpty())
        assertTrue(GroupManager.groups.isEmpty())
        assertEquals(2, WaitingList.count)

        send()
        assertTrue(Overlay.isActive)
        assertEquals(2, WaitingList.count)
    }
}
