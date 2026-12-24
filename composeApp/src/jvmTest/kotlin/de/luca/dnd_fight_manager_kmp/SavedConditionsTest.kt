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
}
