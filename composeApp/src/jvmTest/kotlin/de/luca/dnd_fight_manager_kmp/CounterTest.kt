package de.luca.dnd_fight_manager_kmp

import androidx.compose.runtime.mutableStateOf
import de.luca.dnd_exchange.CombatStats
import kotlin.test.*

class CounterTest {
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
    fun countersPersistInSaveAndTemplatesAndOldLinesStillLoad() {
        val plain = Fighter(mutableStateOf("Ohne"), stats = mutableStateOf(CombatStats(15, 20, 12)))
        assertEquals(8, plain.toString().split(Data.SEPARATOR).size)

        val old = Data.getFighterFromLine("id;;Alt;;Info;;10;;;;0;;15,20,12,0,true;;Blind:2")
        assertTrue(old.counters.value.isEmpty())

        val boss = Fighter(
            mutableStateOf("Boss"),
            stats = mutableStateOf(CombatStats(18, 100, 100)),
            counters = mutableStateOf(
                listOf(
                    Counter("Leg;;, : 50%", value = 2, max = 3, refills = true),
                    Counter("Treffer", value = 4, max = null, refills = false)
                )
            )
        ).also(GroupManager.freeGroup.value::addFighter)

        assertTrue(Data.save("counters-test"))
        val loaded = Data.load("counters-test").flatMap { it.fighters.value }.single()
        assertEquals(boss.counters.value, loaded.counters.value)

        // Templates keep counters
        Data.saveTemplates(listOf(boss))
        val fromTemplate = Data.loadTemplates().single()
        assertEquals(boss.counters.value, fromTemplate.counters.value)

        // Copies start fresh
        val copy = boss.copy()
        assertEquals(
            listOf(Counter("Leg;;, : 50%", 3, 3, true), Counter("Treffer", 0, null, false)),
            copy.counters.value
        )
    }

    @Test
    fun advanceTurnRefillsOnlyCurrentFighterAndPreviousTurnRefillsNothing() {
        val a = Fighter(
            mutableStateOf("A"),
            counters = mutableStateOf(listOf(Counter("Aktionen", 1, 3, refills = true)))
        ).also(GroupManager.freeGroup.value::addFighter)
        val b = Fighter(
            mutableStateOf("B"),
            counters = mutableStateOf(
                listOf(
                    Counter("Leg.", 0, 3, refills = true),
                    Counter("Zauber", 1, 4, refills = false)
                )
            )
        ).also(GroupManager.freeGroup.value::addFighter)

        advanceTurn() // B's turn begins
        assertEquals(1, a.counters.value.single().value)
        assertEquals(listOf(3, 1), b.counters.value.map { it.value })

        a.counters.value = listOf(Counter("Aktionen", 0, 3, refills = true))
        GroupManager.previousTurn() // Going back to A does not refill
        assertEquals(0, a.counters.value.single().value)
    }

    @Test
    fun uiCreatesCounterDecrementsItAndRendersCrowdedFighterLine() {
        val boss = Fighter(
            mutableStateOf("Drache"),
            stats = mutableStateOf(CombatStats(18, 120, 85)),
            conditions = mutableStateOf(listOf(Condition("Blind", 3), Condition("Vergiftet", 2))),
            counters = mutableStateOf(listOf(Counter("Leg. Aktionen", 2, 3, true)))
        ).also(GroupManager.freeGroup.value::addFighter)

        UiDriver.run(width = 784, height = 563, content = { App(mutableStateOf("x")) }) {
            click("TP 85/120  RK 18")
            clickLast("+ Zähler")
            clickLast("Name")
            type("Treffer")
            clickLast("Übernehmen")
            waitForText("Treffer 0")

            // Click − on Leg. Aktionen 2/3 -> 1/3
            click("−", index = 0)
            waitForText("Leg. Aktionen 1/3")
            assertEquals(1, boss.counters.value[0].value)

            screenshot("fighter-line-counters")
        }
    }

    @Test
    fun changeCounterLogsEventAndUndoes() {
        val alrik = Fighter(
            mutableStateOf("Alrik"),
            counters = mutableStateOf(listOf(Counter("Zauberplatz", 3, 3, refills = false), Counter("Ki", 4, null, refills = false)))
        ).also(GroupManager.freeGroup.value::addFighter)

        FightLog.changeCounter(alrik, 0, Counter("Zauberplatz", 2, 3, refills = false))
        assertEquals(2, alrik.counters.value[0].value)
        assertEquals("Alrik: Zauberplatz 2/3", FightLog.entries.single().event.describe())

        FightLog.changeCounter(alrik, 1, Counter("Ki", 3, null, refills = false))
        assertEquals("Alrik: Ki 3", FightLog.entries.last().event.describe())

        FightLog.undo()
        assertEquals(4, alrik.counters.value[1].value)
        FightLog.undo()
        assertEquals(3, alrik.counters.value[0].value)
        assertTrue(FightLog.entries.isEmpty())
    }
}
