package de.luca.dnd_fight_manager_kmp

import androidx.compose.runtime.mutableStateOf
import de.luca.dnd_exchange.*
import kotlin.test.*
import kotlin.uuid.ExperimentalUuidApi

class EndFightTest {
    @BeforeTest
    @AfterTest
    fun clear() {
        GroupManager.deleteEverything()
        GroupManager.fighters.clear()
        GroupManager.notepad = ""
        GroupManager.currentIndex = 0
        GroupManager.currentRound = 1
        Overlay.closeOverlay()
        FightLog.clear()
        Notices.clear()
    }

    private fun participant(id: String, name: String, type: String, count: Int = 1, stats: CombatStats = CombatStats(maxHp = 20), path: String? = "/p") =
        Participant(EntityRef(id, path), name, type, null, count, stats = stats)

    private fun start(vararg participants: Participant, path: String? = "/p") = startFight(Fight("x", participants.toList(), "Notiz", path))

    private fun fighter(name: String) = GroupManager.fighters.first { it.name.value == name }

    @Test
    fun onlySingleCreaturesKeepTheirWounds() {
        start(participant("1", "Mira", "PC"), participant("2", "Boss", "Monster"), participant("3", "Goblin", "Monster", 2), participant("4", "Wache", "NPC"))
        GroupManager.freeGroup.value.addFighter(Fighter(mutableStateOf("Von Hand")))
        assertEquals(listOf("Boss", "Wache"), fightersWithOutcome().map { it.name.value })
        val boss = fighter("Boss")
        boss.group.value.addFighter(boss.copy())
        assertEquals(listOf("Wache"), fightersWithOutcome().map { it.name.value })
    }

    @Test
    fun theResultContainsWhatWasChosen() {
        start(participant("1", "Mira", "PC"), participant("2", "Boss", "Monster"), participant("3", "Ork", "Monster"), participant("4", "Wache", "NPC"))
        GroupManager.currentRound = 4
        listOf("Boss" to 5, "Ork" to 20).forEach { (name, damage) -> fighter(name).stats.value = fighter(name).stats.value.damage(damage) }
        val result = fightResult(" ", true, true, mapOf(fighter("Boss") to false, fighter("Ork") to true, fighter("Wache") to false))
        assertEquals(listOf(15 to false, null to true, null to false), result.outcomes.map { it.hp to it.isDead })
        assertEquals(listOf("Kampf", 4, "/p", "Notiz"), listOf(result.name, result.rounds, result.projectPath, result.notes))
        assertEquals(listOf(true, false, false, false), result.fighters.map { it.isPlayer })
        assertEquals(0, result.fighters[2].hp)
        val without = fightResult("x", false, false, emptyMap())
        assertEquals(listOf(null, "", emptyList<EntityOutcome>()), listOf(without.projectPath, without.notes, without.outcomes))
    }

    @Test
    fun someoneCapturedAtZeroStaysAtZero() {
        start(participant("4", "Wache", "NPC", stats = CombatStats(maxHp = 5, hp = 0)))
        assertEquals(EntityOutcome(EntityRef("4", "/p"), "Wache", 0, false), fightResult("x", false, false, mapOf(fighter("Wache") to false)).outcomes.single())
    }

    @Test
    fun theCampaignIsKnownWithoutProjectEntitiesAndAfterLoading() {
        start(participant("9", "Wache", "NPC", path = null))
        assertEquals("/p", campaignPath())
        clear()
        assertNull(campaignPath())
        val line = Fighter(mutableStateOf("Mira"), entity = EntityRef("1", "/a, b"), entityType = "PC").toString()
        val loaded = Data.getFighterFromLine(line)
        GroupManager.freeGroup.value.addFighter(loaded)
        assertEquals("/a, b" to true, campaignPath() to loaded.isPlayer)
        // Saved before the type was
        val older = Data.getFighterFromLine("x;;Boss;;;;1;;7,%2Fp;;0")
        assertEquals(EntityRef("7", "/p") to null, older.entity to older.entityType)
    }

    @Test
    @OptIn(ExperimentalUuidApi::class)
    fun theResultContainsTheGroups() {
        val bande = Group(name = mutableStateOf("Bande"))
        val helden = Group(name = mutableStateOf("Helden"))
        val blank = Group(name = mutableStateOf(" "))
        GroupManager.addAll(listOf(bande, helden, blank))
        val wache = Fighter(mutableStateOf("Wache"))
        bande.addFighter(Fighter(mutableStateOf("Goblin")))
        bande.addFighter(wache)
        GroupManager.freeGroup.value.addFighter(Fighter(mutableStateOf("Frei")))
        blank.addFighter(Fighter(mutableStateOf("Leer")))
        GroupManager.transferFighter(bande, helden, wache)

        val teams = fightResult("x", true, false, emptyMap()).fighters.associate { it.name to it.team }
        assertEquals(mapOf("Goblin" to "Bande", "Wache" to "Helden", "Frei" to null, "Leer" to null), teams)
    }

    @Test
    fun theResultContainsTheEventsWithoutPlayerHp() {
        start(participant("1", "Mira", "PC"), participant("2", "Ork", "Monster"))
        val mira = fighter("Mira")
        val ork = fighter("Ork")
        FightLog.changeStats(mira, FightEventKind.DAMAGE, 7, mira.stats.value.damage(7), ork)
        FightLog.changeStats(mira, FightEventKind.DAMAGE, 13, mira.stats.value.damage(13), ork)
        FightLog.changeStats(ork, FightEventKind.DAMAGE, 5, ork.stats.value.damage(5), mira)

        val with = fightResult("x", true, false, emptyMap(), withEvents = true, isShort = true)
        assertTrue(with.isShortLog)
        assertEquals(
            listOf(
                FightEvent(1, FightEventKind.DAMAGE, "Mira", "Ork", 7, hp = null, maxHp = null),
                FightEvent(1, FightEventKind.DAMAGE, "Mira", "Ork", 13, hp = 0, maxHp = null),
                FightEvent(1, FightEventKind.DAMAGE, "Ork", "Mira", 5, hp = 15, maxHp = 20)
            ),
            with.events
        )

        val withoutEvents = fightResult("x", true, false, emptyMap(), withEvents = false, isShort = true)
        assertEquals(emptyList(), withoutEvents.events)
        assertFalse(withoutEvents.isShortLog)

        val withoutLog = fightResult("x", false, false, emptyMap(), withEvents = true, isShort = true)
        assertEquals(emptyList(), withoutLog.events)
        assertFalse(withoutLog.isShortLog)
    }

    @Test
    fun roundsIncludesRestoredRoundOffset() {
        start(participant("1", "Mira", "PC"))
        FightLog.restore(6, emptyList())
        GroupManager.currentRound = 2
        assertEquals(7, fightResult("x", true, false, emptyMap()).rounds)
    }

    @Test
    fun waitingFightersAreExcludedFromFightResultAndOutcomes() {
        startFight(
            Fight(
                "Überfall",
                listOf(
                    Participant(EntityRef("1", "/p"), "Mira", "PC", null, team = 0, stats = CombatStats(maxHp = 20)),
                    Participant(EntityRef("2", "/p"), "Wache", "NPC", null, team = 1, stats = CombatStats(maxHp = 15))
                ),
                projectPath = "/p",
                teams = listOf(Team("Helden", "#FF0000"), Team("Reserve", "#0000FF", isWaiting = true))
            )
        )
        assertEquals(1, WaitingList.count)
        assertTrue(fightersWithOutcome().isEmpty())
        val result = fightResult("Überfall", true, false, emptyMap())
        assertEquals(listOf("Mira"), result.fighters.map { it.name })
        assertTrue(result.outcomes.isEmpty())
    }

    @Test
    fun playerRevivedHidesHpAndMaxHpInFightResult() {
        start(participant("1", "Mira", "PC", stats = CombatStats(maxHp = 20, hp = 0)), participant("2", "Cleric", "PC"))
        val mira = fighter("Mira")
        val cleric = fighter("Cleric")
        FightLog.changeStats(mira, FightEventKind.HEALING, 5, mira.stats.value.heal(5), cleric)

        val result = fightResult("x", true, false, emptyMap(), withEvents = true)
        assertEquals(
            listOf(FightEvent(1, FightEventKind.REVIVED, "Mira", "Cleric", amount = 5, hp = null, maxHp = null)),
            result.events
        )
    }
}
