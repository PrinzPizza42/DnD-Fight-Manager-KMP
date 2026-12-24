package de.luca.dnd_fight_manager_kmp

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import de.luca.dnd_exchange.CombatStats
import de.luca.dnd_exchange.FightEvent
import de.luca.dnd_exchange.FightEventKind

/** [target] and [source] are null after loading, then the names in [event] count. */
class LogEntry(
    private val saved: FightEvent,
    val target: Fighter?,
    val source: Fighter?,
    val isPlayer: Boolean,
    val undo: (() -> Unit)?,
    /** Entries of one click have the same number and are undone together. */
    val action: Int = 0
) {
    val event: FightEvent
        get() = saved.copy(
            fighter = target?.name?.value ?: saved.fighter,
            source = source?.name?.value ?: saved.source
        )
}

object FightLog {
    private val _entries = mutableStateListOf<LogEntry>()
    val entries: List<LogEntry> = _entries

    private var roundOffset by mutableStateOf(0)
    private var nextAction = 1
    private var currentAction: Int? = null
    val round: Int get() = GroupManager.currentRound + roundOffset
    val currentFighter: Fighter? get() = GroupManager.fighters.getOrNull(GroupManager.currentIndex)
    val hasStarted: Boolean get() = round > 1 || GroupManager.currentIndex > 0 || _entries.isNotEmpty()

    private fun actionNumber(): Int = currentAction ?: nextAction++

    fun asOneAction(block: () -> Unit) {
        if (currentAction != null) {
            block()
            return
        }
        currentAction = nextAction++
        try {
            block()
        } finally {
            currentAction = null
        }
    }

    private fun isPresent(fighter: Fighter) = GroupManager.fighters.any { it === fighter }

    fun changeStats(fighter: Fighter, kind: FightEventKind, amount: Int?, new: CombatStats, source: Fighter? = null) {
        val old = fighter.stats.value
        fighter.stats.value = new
        if (amount == 0 || old.hp == null || new.hp == null) return
        if (kind == FightEventKind.HP_SET && old.hp == new.hp) return

        // Compare by identity because Fighter is a data class and two creatures can have equal fields
        val actualSource = source?.takeUnless { it === fighter }
        _entries.add(
            LogEntry(
                saved = FightEvent(round, kind, fighter.name.value, actualSource?.name?.value, amount, new.hp, new.maxHp),
                target = fighter,
                source = actualSource,
                isPlayer = fighter.isPlayer,
                undo = {
                    if (isPresent(fighter)) {
                        val current = fighter.stats.value
                        fighter.stats.value = current.copy(
                            hp = old.hp,
                            tempHp = old.tempHp,
                            maxHp = if (kind == FightEventKind.HP_SET) old.maxHp else current.maxHp
                        )
                    }
                },
                action = actionNumber()
            )
        )
    }

    fun addCondition(fighter: Fighter, condition: Condition, turns: Int?, source: Fighter? = null) {
        val replaced = fighter.conditions.value.firstOrNull { it.name == condition.name }
        fighter.conditions.value = fighter.conditions.value.filterNot { it.name == condition.name } + condition
        val actualSource = source?.takeUnless { it === fighter }
        _entries.add(
            LogEntry(
                saved = FightEvent(round, FightEventKind.CONDITION_ADDED, fighter.name.value, actualSource?.name?.value, amount = turns, text = condition.name),
                target = fighter,
                source = actualSource,
                isPlayer = fighter.isPlayer,
                undo = {
                    if (isPresent(fighter)) {
                        fighter.conditions.value = fighter.conditions.value.filterNot { it.name == condition.name } + listOfNotNull(replaced)
                    }
                },
                action = actionNumber()
            )
        )
    }

    fun removeCondition(fighter: Fighter, condition: Condition) {
        fighter.conditions.value -= condition
        _entries.add(
            LogEntry(
                saved = FightEvent(round, FightEventKind.CONDITION_REMOVED, fighter.name.value, text = condition.name),
                target = fighter,
                source = null,
                isPlayer = fighter.isPlayer,
                undo = {
                    if (isPresent(fighter) && fighter.conditions.value.none { it.name == condition.name }) {
                        fighter.conditions.value += condition
                    }
                },
                action = actionNumber()
            )
        )
    }

    fun note(text: String) {
        val clean = text.trim().take(200)
        if (clean.isEmpty()) return
        _entries.add(
            LogEntry(
                saved = FightEvent(round, FightEventKind.NOTE, fighter = null, text = clean),
                target = null,
                source = null,
                isPlayer = false,
                undo = {},
                action = actionNumber()
            )
        )
    }

    fun joined(fighter: Fighter) {
        if (!hasStarted) return
        _entries.add(
            LogEntry(
                saved = FightEvent(round, FightEventKind.JOINED, fighter.name.value),
                target = fighter,
                source = null,
                isPlayer = fighter.isPlayer,
                undo = null
            )
        )
    }

    fun left(fighter: Fighter) {
        if (!hasStarted) return
        val joinedIndex = _entries.indexOfFirst { it.target === fighter && it.event.kind == FightEventKind.JOINED }
        // Removing someone who just joined without any other entry leaves no trace
        if (joinedIndex >= 0 && _entries.withIndex().none { (i, it) -> i != joinedIndex && (it.target === fighter || it.source === fighter) }) {
            _entries.removeAt(joinedIndex)
            return
        }
        if (fighter.stats.value.hp == 0) return
        _entries.add(
            LogEntry(
                saved = FightEvent(round, FightEventKind.LEFT, fighter.name.value),
                target = fighter,
                source = null,
                isPlayer = fighter.isPlayer,
                undo = null
            )
        )
    }

    val undoable: LogEntry? get() = _entries.lastOrNull { it.undo != null }

    val undoableEvents: List<FightEvent>
        get() {
            val last = undoable ?: return emptyList()
            return _entries.filter { it.undo != null && it.action == last.action }.map { it.event }
        }

    fun undo(): List<FightEvent> {
        val last = undoable ?: return emptyList()
        val indices = _entries.indices.filter { _entries[it].undo != null && _entries[it].action == last.action }
        val events = indices.map { _entries[it].event }
        for (i in indices.asReversed()) {
            _entries.removeAt(i).undo?.invoke()
        }
        return events
    }

    fun clear() {
        _entries.clear()
        roundOffset = 0
    }

    fun restore(savedRound: Int, entries: List<LogEntry>) {
        _entries.clear()
        _entries.addAll(entries)
        roundOffset = (savedRound - 1).coerceAtLeast(0)
    }
}
