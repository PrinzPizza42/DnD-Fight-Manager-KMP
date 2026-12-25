package de.luca.dnd_fight_manager_kmp

import kotlinx.coroutines.runBlocking
import java.nio.file.Files
import kotlin.test.*

class SavedConditionsTest {
    @BeforeTest
    @AfterTest
    fun clear() {
        Notices.clear()
        Files.deleteIfExists(SavedConditions.file)
        runBlocking { SavedConditions.load() }
    }

    @Test
    fun savedConditionsPersistSpecialCharactersDeduplicateAndSkipDamagedLines() = runBlocking {
        SavedConditions.add(SavedCondition("Von; Hexe,: 50%", null))
        SavedConditions.add(SavedCondition("Vergiftet", 3))
        SavedConditions.add(SavedCondition("Vergiftet", 3))
        SavedConditions.add(SavedCondition("Vergiftet", 10))

        assertEquals(
            listOf(
                SavedCondition("Von; Hexe,: 50%", null),
                SavedCondition("Vergiftet", 3),
                SavedCondition("Vergiftet", 10)
            ),
            SavedConditions.all
        )

        SavedConditions.load()
        assertEquals(
            listOf(
                SavedCondition("Von; Hexe,: 50%", null),
                SavedCondition("Vergiftet", 3),
                SavedCondition("Vergiftet", 10)
            ),
            SavedConditions.all
        )

        Files.writeString(
            SavedConditions.file,
            "Gesegnet:10\nkaputt ohne doppelpunkt\nVerflucht:abc\nTaub:\n",
            Charsets.UTF_8
        )
        SavedConditions.load()
        assertEquals(
            listOf(SavedCondition("Gesegnet", 10), SavedCondition("Taub", null)),
            SavedConditions.all
        )
    }

    @Test
    fun savedConditionsPersistEffectsAndStayCompatibleWithOldFiles() = runBlocking {
        val d5 = ConditionEffect(isHealing = false, amount = 5, atEnd = false)
        val d5e = ConditionEffect(isHealing = false, amount = 5, atEnd = true)
        val h = ConditionEffect(isHealing = true, amount = null, atEnd = false)
        val he = ConditionEffect(isHealing = true, amount = null, atEnd = true)

        SavedConditions.add(SavedCondition("Brennend", 3, d5))
        SavedConditions.add(SavedCondition("Brennend", 3, d5e))
        SavedConditions.add(SavedCondition("Von; Hexe,:", null, h))
        SavedConditions.add(SavedCondition("Von; Hexe,:", null, he))
        SavedConditions.add(SavedCondition("Taub", null))

        val expected = listOf(
            SavedCondition("Brennend", 3, d5),
            SavedCondition("Brennend", 3, d5e),
            SavedCondition("Von; Hexe,:", null, h),
            SavedCondition("Von; Hexe,:", null, he),
            SavedCondition("Taub", null)
        )
        assertEquals(expected, SavedConditions.all)
        assertTrue(Files.readAllLines(SavedConditions.file, Charsets.UTF_8).contains("Taub:"))

        SavedConditions.load()
        assertEquals(expected, SavedConditions.all)

        Files.writeString(
            SavedConditions.file,
            "Blind:2\nTaub:\nBlind:2:X9\nBrennend:3:D5E\n",
            Charsets.UTF_8
        )
        SavedConditions.load()
        assertEquals(
            listOf(
                SavedCondition("Blind", 2, null),
                SavedCondition("Taub", null, null),
                SavedCondition("Blind", 2, null),
                SavedCondition("Brennend", 3, d5e)
            ),
            SavedConditions.all
        )
    }
}
