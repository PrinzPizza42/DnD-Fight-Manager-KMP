package de.luca.dnd_fight_manager_kmp

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import de.luca.dnd_exchange.FightEventKind
import de.luca.dnd_fight_manager_kmp.hotkeys.KeyBinds.menuFocusRequester
import kotlinx.coroutines.delay
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

class NoticeButton(val label: String, val onClick: () -> Unit, val closes: Boolean = true)

@OptIn(ExperimentalUuidApi::class)
class Notice(
    val text: String,
    val isError: Boolean,
    val action: Int?,
    val isSticky: Boolean = false,
    val button: NoticeButton? = null,
    val isForTurn: Boolean = false
) {
    val id = Uuid.random()
}

object Notices {
    private val _all = mutableStateListOf<Notice>()
    val all: List<Notice> = _all

    fun show(
        text: String,
        isError: Boolean = false,
        action: Int? = null,
        isSticky: Boolean = false,
        button: NoticeButton? = null,
        isForTurn: Boolean = false
    ) {
        // Messages that stay until they are closed must not be pushed out by those that vanish anyway
        while (_all.size >= 3) _all.remove(_all.firstOrNull { !it.isSticky && !it.isError } ?: _all.first())
        _all.add(Notice(text, isError, action, isSticky, button, isForTurn))
    }

    fun close(notice: Notice) {
        _all.remove(notice)
    }

    fun clear() {
        _all.clear()
    }
}

fun undoWithNotice() {
    val undoneAction = FightLog.undoable?.action
    val undone = FightLog.undo()
    if (undone.isEmpty()) {
        Notices.show("Es gibt nichts rückgängig zu machen")
        return
    }
    if (undoneAction != null) {
        Notices.all.filter { it.action == undoneAction }.forEach(Notices::close)
    }
    Notices.show("Rückgängig gemacht: ${undone.describeAction()}")
}

fun showFallen(fallen: List<Fighter>) {
    if (fallen.isEmpty()) return
    val text = if (fallen.size == 1) {
        "${fallen.single().name.value} ist bei 0 TP"
    } else {
        "${fallen.joinToString(", ") { it.name.value }} sind bei 0 TP"
    }
    Notices.show(text, action = FightLog.undoable?.action)
}

internal fun concentrationDc(damage: Int): Int = maxOf(10, damage / 2)

internal fun isConcentrating(fighter: Fighter): Boolean {
    val index = GroupManager.fighters.indexOfFirst { it === fighter }
    val isTurnOver = index >= 0 && index < GroupManager.currentIndex
    return fighter.conditions.value.any { condition ->
        val remaining = condition.remaining(isTurnOver)
        (remaining == null || remaining > 0) && condition.name.startsWith("Konzentration", ignoreCase = true)
    }
}

fun showConcentrationCheck(fighter: Fighter, damage: Int) {
    if (damage > 0 && (fighter.stats.value.hp ?: 0) > 0 && isConcentrating(fighter)) {
        Notices.show("${fighter.name.value}: Konzentrationswurf (SG ${concentrationDc(damage)})")
    }
}

private val EVENT_LINE = Regex("""^runde\s+(\d+)\s*:\s*(.+)$""", RegexOption.IGNORE_CASE)

internal fun eventIn(line: String): Pair<Int, String>? {
    val match = EVENT_LINE.matchEntire(line) ?: return null
    val round = match.groupValues[1].toIntOrNull() ?: return null
    if (round < 2) return null
    val text = match.groupValues[2].trim()
    if (text.isEmpty()) return null
    return round to text
}

internal fun eventsOf(notes: String, round: Int): List<String> {
    if (round <= 1) return emptyList()
    return notes.lines().mapNotNull { line ->
        val (eventRound, text) = eventIn(line) ?: return@mapNotNull null
        if (eventRound == round) "Runde $round: $text" else null
    }
}

fun showRoundEvents(round: Int) {
    val events = eventsOf(GroupManager.notepad, round)
    if (events.isNotEmpty()) {
        events.forEach(FightLog::roundEvent)
        val button = if (WaitingList.count > 0) NoticeButton("Warteliste", onClick = ::showWaitingListOverlay, closes = false) else null
        Notices.show(events.joinToString("\n"), isSticky = true, button = button)
    }
}

private fun applyEffects(fighter: Fighter, atEnd: Boolean) {
    if (fighter.isDefeated) return
    val round = GroupManager.currentRound
    if (atEnd) {
        if (round <= fighter.endEffectsRound) return
        fighter.endEffectsRound = round
    } else {
        if (round <= fighter.beginEffectsRound) return
        fighter.beginEffectsRound = round
    }
    val matching = fighter.conditions.value.mapNotNull { condition ->
        val effect = condition.effect ?: return@mapNotNull null
        if (effect.atEnd != atEnd) return@mapNotNull null
        val rem = condition.remaining(isTurnOver = false)
        if (rem != null && rem <= 0) return@mapNotNull null
        condition to effect
    }
    if (matching.isEmpty()) return

    val hasHp = fighter.stats.value.hp != null
    val (numbered, manual) = matching.partition { (_, effect) -> hasHp && effect.amount != null }

    if (numbered.isNotEmpty()) {
        val hpBefore = fighter.stats.value.hp
        val applied = mutableListOf<String>()
        FightLog.asOneAction {
            for ((condition, effect) in numbered) {
                val amount = effect.amount ?: continue
                val stats = fighter.stats.value
                val currentHp = stats.hp ?: continue
                if (effect.isHealing) {
                    val updated = stats.heal(amount)
                    if (updated == stats) continue
                    FightLog.changeStats(fighter, FightEventKind.HEALING, amount, updated, cause = condition.name)
                    applied += "$amount geheilt (${condition.name})"
                } else {
                    if (currentHp == 0) continue
                    val updated = stats.damage(amount)
                    FightLog.changeStats(fighter, FightEventKind.DAMAGE, amount, updated, cause = condition.name)
                    showConcentrationCheck(fighter, amount)
                    applied += "$amount Schaden (${condition.name})"
                }
            }
        }
        if (applied.isNotEmpty()) {
            val fell = hpBefore != null && hpBefore > 0 && fighter.stats.value.hp == 0
            val suffix = if (fell) " Bei 0 TP." else ""
            Notices.show("${fighter.name.value}: ${applied.joinToString(", ")}$suffix", action = FightLog.undoable?.action)
        }
    }

    if (manual.isNotEmpty()) {
        val parts = manual.map { (condition, effect) ->
            val kindText = when {
                effect.amount != null && effect.isHealing -> "${effect.amount} Heilung"
                effect.amount != null -> "${effect.amount} Schaden"
                effect.isHealing -> "Heilung würfeln"
                else -> "Schaden würfeln"
            }
            "$kindText (${condition.name})"
        }
        val mode = if (manual.all { it.second.isHealing }) ActionMode.HEAL else ActionMode.DAMAGE
        val cause = manual.singleOrNull()?.first?.name
        Notices.show(
            "${fighter.name.value}: ${parts.joinToString(", ")}",
            button = NoticeButton("Eintragen", { showActionOverlay(null, mode, listOf(fighter), cause = cause) }),
            isForTurn = true
        )
    }
}

fun advanceTurn() {
    Notices.all.filter { it.isForTurn }.forEach(Notices::close)
    val roundBefore = GroupManager.currentRound
    val activeBefore = GroupManager.fighters.mapIndexedNotNull { index, fighter ->
        if (fighter.isDefeated) return@mapIndexedNotNull null
        val isTurnOver = index < GroupManager.currentIndex
        val active = fighter.conditions.value.filter { (it.remaining(isTurnOver) ?: -1) > 0 }
        if (active.isEmpty()) null else fighter to active
    }
    FightLog.currentFighter?.let { applyEffects(it, atEnd = true) }
    GroupManager.nextTurn()
    FightLog.currentFighter?.let { current ->
        if (current.counters.value.any { it.refills && it.max != null && it.value < it.max }) {
            current.counters.value = current.counters.value.map { c ->
                if (c.refills && c.max != null) c.copy(value = c.max) else c
            }
        }
        applyEffects(current, atEnd = false)
    }
    val ended = activeBefore.flatMap { (fighter, conditions) ->
        if (fighter.isDefeated) return@flatMap emptyList()
        val index = GroupManager.fighters.indexOfFirst { it === fighter }
        if (index < 0) return@flatMap emptyList()
        val isTurnOver = index < GroupManager.currentIndex
        conditions.filter { it.remaining(isTurnOver) == 0 }.map {
            FightLog.conditionExpired(fighter, it)
            "${it.name} ist vorbei: ${fighter.name.value}"
        }
    }
    if (ended.isNotEmpty()) Notices.show(ended.joinToString(", "))
    if (GroupManager.currentRound > roundBefore) showRoundEvents(GroupManager.currentRound)
}

@OptIn(ExperimentalUuidApi::class)
@Composable
fun noticeHost() {
    val atTop = Overlay.isActive
    Box(
        Modifier
            .fillMaxSize()
            .padding(
                top = if (atTop) 5.dp else 0.dp,
                bottom = if (atTop) 0.dp else 70.dp,
                start = 10.dp,
                end = 10.dp
            ),
        contentAlignment = if (atTop) Alignment.TopCenter else Alignment.BottomCenter
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Notices.all.forEach { notice ->
                key(notice.id) {
                    val stays = notice.isError || notice.isSticky || notice.isForTurn
                    LaunchedEffect(Unit) {
                        if (!stays) {
                            delay(6000)
                            Notices.close(notice)
                        }
                    }
                    Row(
                        Modifier
                            .widthIn(max = 480.dp)
                            .shadow(4.dp, RoundedCornerShape(8.dp))
                            .background(if (notice.isError) Color(0xFFB00020) else Color(0xFF323232), RoundedCornerShape(8.dp))
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            notice.text,
                            color = Color.White,
                            maxLines = if (notice.isSticky || notice.isForTurn) 10 else 3,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (notice.action != null && FightLog.undoable?.action == notice.action) {
                            TextButton(
                                onClick = {
                                    undoWithNotice()
                                    if (!Overlay.isActive) menuFocusRequester.requestFocus()
                                },
                                colors = ButtonDefaults.textButtonColors(contentColor = Color.White),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                            ) { Text("Rückgängig") }
                        }
                        val button = notice.button
                        if (button != null && !Overlay.isActive) {
                            TextButton(
                                onClick = {
                                    if (button.closes) Notices.close(notice)
                                    button.onClick()
                                    if (!Overlay.isActive) menuFocusRequester.requestFocus()
                                },
                                colors = ButtonDefaults.textButtonColors(contentColor = Color.White),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                            ) { Text(button.label) }
                        }
                        if (stays) {
                            TextButton(
                                onClick = {
                                    Notices.close(notice)
                                    if (!Overlay.isActive) menuFocusRequester.requestFocus()
                                },
                                colors = ButtonDefaults.textButtonColors(contentColor = Color.White),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                            ) { Text("Schließen") }
                        }
                    }
                }
            }
        }
    }
}
