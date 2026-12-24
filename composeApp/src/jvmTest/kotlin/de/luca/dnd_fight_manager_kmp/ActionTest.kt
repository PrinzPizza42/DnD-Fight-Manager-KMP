package de.luca.dnd_fight_manager_kmp

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import de.luca.dnd_exchange.CombatStats
import kotlinx.coroutines.delay
import kotlin.test.*

class ActionTest {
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

    private fun fighter(name: String, hp: Int? = 20, maxHp: Int? = hp, group: Group = GroupManager.freeGroup.value, skip: Boolean = true) =
        Fighter(
            mutableStateOf(name),
            stats = mutableStateOf(CombatStats(maxHp = maxHp, hp = hp)),
            group = mutableStateOf(group),
            skipWhenDown = mutableStateOf(skip)
        ).also(group::addFighter)

    @Test
    fun hpButtonFlashesRedOnDamageAndNotOnInitialLoad() {
        fighter("Ork", hp = 20, maxHp = 20)
        UiDriver.run(content = { App(mutableStateOf("x")) }) {
            click("Zahl")
            type("5")
            press(Key.Enter)
            waitForText("TP 15/20")

            val bounds = boundsOf("TP 15/20")
            val sample = Offset(bounds.left - 4f, bounds.center.y)
            val during = colorAt(sample)
            val red = (during shr 16) and 0xFF
            val green = (during shr 8) and 0xFF
            assertTrue(red > green, "Expected reddish pixel, got 0x${during.toString(16)}")

            delay(1500)
            frames()
            assertEquals(0xFFFFFFFF.toInt(), colorAt(sample))
        }

        clear()
        fighter("Verwundet", hp = 10, maxHp = 20)
        UiDriver.run(content = { App(mutableStateOf("x")) }) {
            waitForText("TP 10/20")
            val bounds = boundsOf("TP 10/20")
            val sample = Offset(bounds.left - 4f, bounds.center.y)
            assertEquals(0xFFFFFFFF.toInt(), colorAt(sample))
        }
    }
}
