package de.luca.dnd_fight_manager_kmp

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import de.luca.dnd_exchange.CombatStats
import de.luca.dnd_exchange.FightEvent
import de.luca.dnd_exchange.FightEventKind
import kotlin.uuid.ExperimentalUuidApi

/** [target] and [source] are null after loading, then the names in [event] count. */
class LogEntry(
    private val saved: FightEvent,
    val target: Fighter?,
    val source: Fighter?,
    val isPlayer: Boolean,
    val undo: (() -> Unit)?,
    /** Entries of one click have the same number and are undone together. */
    val action: Int = 0,
    val isHidden: Boolean = false
) {
    val event: FightEvent
        get() = saved.copy(
            fighter = target?.name?.value ?: saved.fighter,
            source = source?.name?.value ?: saved.source
        )
}

object FightLog {
    private val _entries = mutableStateListOf<LogEntry>()
    val entries: List<LogEntry> get() = _entries.filterNot { it.isHidden }

    private var roundOffset by mutableStateOf(0)
    private var nextAction = 1
    private var currentAction: Int? = null
    val round: Int get() = GroupManager.currentRound + roundOffset
    val currentFighter: Fighter? get() = GroupManager.fighters.getOrNull(GroupManager.currentIndex)
    val hasStarted: Boolean get() = round > 1 || GroupManager.currentIndex > 0 || entries.isNotEmpty()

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

    fun changeStats(fighter: Fighter, kind: FightEventKind, amount: Int?, new: CombatStats, source: Fighter? = null, cause: String? = null) {
        val old = fighter.stats.value
        val oldSaves = fighter.deathSaves.value
        fighter.stats.value = new
        if (new.hp != 0 && oldSaves != DeathSaves()) fighter.deathSaves.value = DeathSaves()
        if (amount == 0 || old.hp == null || new.hp == null) return
        if (kind == FightEventKind.HP_SET && old.hp == new.hp) return

        // Compare by identity because Fighter is a data class and two creatures can have equal fields
        val actualSource = source?.takeUnless { it === fighter }
        val isRevive = old.hp == 0 && new.hp > 0 && (kind == FightEventKind.HEALING || kind == FightEventKind.HP_SET)
        val effectiveKind = if (isRevive) FightEventKind.REVIVED else kind
        val absorbed = if (kind == FightEventKind.DAMAGE && amount != null && amount > 0) {
            minOf(old.tempHp, amount).takeIf { it > 0 }
        } else null
        val hpDamage = if (kind == FightEventKind.DAMAGE && amount != null && amount > 0) {
            amount - (absorbed ?: 0)
        } else 0
        val overkill = if (kind == FightEventKind.DAMAGE && old.hp > 0 && new.hp == 0 && hpDamage > old.hp) {
            hpDamage - old.hp
        } else null
        _entries.add(
            LogEntry(
                saved = FightEvent(round, effectiveKind, fighter.name.value, actualSource?.name?.value, amount, new.hp, new.maxHp, text = cause, absorbed = absorbed, overkill = overkill),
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
                        fighter.deathSaves.value = oldSaves
                    }
                },
                action = actionNumber()
            )
        )
    }

    fun setDeathSaves(fighter: Fighter, next: DeathSaves) {
        val old = fighter.deathSaves.value
        if (old == next) return
        fighter.deathSaves.value = next
        val (text, newCount) = when {
            next.successes > old.successes -> "success" to next.successes
            next.failures > old.failures -> "failure" to next.failures
            else -> return
        }
        _entries.add(
            LogEntry(
                saved = FightEvent(round, FightEventKind.DEATH_SAVE, fighter.name.value, amount = newCount, text = text),
                target = fighter,
                source = null,
                isPlayer = fighter.isPlayer,
                undo = {
                    if (isPresent(fighter)) {
                        fighter.deathSaves.value = old
                    }
                },
                action = actionNumber()
            )
        )
    }

    fun giveTempHp(targets: List<Fighter>, amount: Int, source: Fighter? = null) {
        if (amount <= 0) return
        asOneAction {
            for (fighter in targets) {
                if (!isPresent(fighter)) continue
                val stats = fighter.stats.value
                if (stats.hp == null || amount <= stats.tempHp) continue
                val oldTempHp = stats.tempHp
                fighter.stats.value = stats.copy(tempHp = amount)
                val actualSource = source?.takeUnless { it === fighter }
                _entries.add(
                    LogEntry(
                        saved = FightEvent(round, FightEventKind.TEMP_HP, fighter.name.value, actualSource?.name?.value, amount = amount),
                        target = fighter,
                        source = actualSource,
                        isPlayer = fighter.isPlayer,
                        undo = {
                            if (isPresent(fighter)) {
                                fighter.stats.value = fighter.stats.value.copy(tempHp = oldTempHp)
                            }
                        },
                        action = actionNumber()
                    )
                )
            }
        }
    }

    fun editStats(fighter: Fighter, new: CombatStats) {
        val old = fighter.stats.value
        asOneAction {
            changeStats(fighter, FightEventKind.HP_SET, null, new)
            if (old.armorClass != new.armorClass) {
                _entries.add(
                    LogEntry(
                        saved = FightEvent(round, FightEventKind.STAT_CHANGED, fighter.name.value, amount = new.armorClass, hp = old.armorClass, text = "ac"),
                        target = fighter,
                        source = null,
                        isPlayer = fighter.isPlayer,
                        undo = {
                            if (isPresent(fighter)) {
                                fighter.stats.value = fighter.stats.value.copy(armorClass = old.armorClass)
                            }
                        },
                        action = actionNumber()
                    )
                )
            }
            if (old.maxHp != new.maxHp) {
                _entries.add(
                    LogEntry(
                        saved = FightEvent(round, FightEventKind.STAT_CHANGED, fighter.name.value, amount = new.maxHp, hp = old.maxHp, text = "max_hp"),
                        target = fighter,
                        source = null,
                        isPlayer = fighter.isPlayer,
                        undo = {
                            if (isPresent(fighter)) {
                                fighter.stats.value = fighter.stats.value.copy(maxHp = old.maxHp)
                            }
                        },
                        action = actionNumber()
                    )
                )
            }
            if (old.tempHp != new.tempHp) {
                _entries.add(
                    LogEntry(
                        saved = FightEvent(round, FightEventKind.TEMP_HP, fighter.name.value, amount = new.tempHp),
                        target = fighter,
                        source = null,
                        isPlayer = fighter.isPlayer,
                        undo = {
                            if (isPresent(fighter)) {
                                fighter.stats.value = fighter.stats.value.copy(tempHp = old.tempHp)
                            }
                        },
                        action = actionNumber()
                    )
                )
            }
        }
    }

    fun changeCounter(fighter: Fighter, index: Int, updated: Counter) {
        val list = fighter.counters.value
        val old = list.getOrNull(index) ?: return
        if (old == updated) return
        fighter.counters.value = list.toMutableList().apply { set(index, updated) }
        _entries.add(
            LogEntry(
                saved = FightEvent(round, FightEventKind.COUNTER_CHANGED, fighter.name.value, amount = updated.value, maxHp = updated.max, text = updated.name),
                target = fighter,
                source = null,
                isPlayer = fighter.isPlayer,
                undo = {
                    if (isPresent(fighter)) {
                        val current = fighter.counters.value
                        if (index in current.indices && current[index].name == old.name) {
                            fighter.counters.value = current.toMutableList().apply { set(index, old) }
                        }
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

    fun conditionExpired(fighter: Fighter, condition: Condition) {
        val currentRound = round
        val duplicate = _entries.any {
            !it.isHidden &&
                it.event.round == currentRound &&
                it.event.kind == FightEventKind.CONDITION_REMOVED &&
                it.event.amount == 1 &&
                it.target === fighter &&
                it.event.text == condition.name
        }
        if (duplicate) return
        _entries.add(
            LogEntry(
                saved = FightEvent(currentRound, FightEventKind.CONDITION_REMOVED, fighter.name.value, amount = 1, text = condition.name),
                target = fighter,
                source = null,
                isPlayer = fighter.isPlayer,
                undo = null
            )
        )
    }

    fun roundEvent(text: String) {
        val clean = text.trim().take(200)
        if (clean.isEmpty()) return
        val currentRound = round
        val duplicate = _entries.any {
            !it.isHidden &&
                it.event.round == currentRound &&
                it.event.kind == FightEventKind.NOTE &&
                it.event.fighter == null &&
                it.event.text == clean
        }
        if (duplicate) return
        _entries.add(
            LogEntry(
                saved = FightEvent(currentRound, FightEventKind.NOTE, fighter = null, text = clean),
                target = null,
                source = null,
                isPlayer = false,
                undo = null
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

    @OptIn(ExperimentalUuidApi::class)
    fun delete(fighter: Fighter, onUndo: () -> Unit = {}) {
        val group = fighter.group.value
        val indexInGroup = group.fighters.value.indexOfFirst { it === fighter }
        val indexInFight = GroupManager.fighters.indexOfFirst { it === fighter }
        val groupIndex = GroupManager.groups.indexOfFirst { it.uuid.value == group.uuid.value }
        val oldIndex = GroupManager.currentIndex
        val oldRound = GroupManager.currentRound
        val hadTurn = indexInFight >= 0 && indexInFight == oldIndex

        val wasStarted = hasStarted
        val wasAtZero = fighter.stats.value.hp == 0
        val joinedIndex = if (wasStarted) {
            _entries.indexOfFirst { !it.isHidden && it.target === fighter && it.event.kind == FightEventKind.JOINED }
        } else -1
        // Removing someone who just joined without any other entry leaves no trace
        val isJustJoined = joinedIndex >= 0 && _entries.withIndex().none { (i, it) ->
            i != joinedIndex && !it.isHidden && (it.target === fighter || it.source === fighter)
        }
        val removedJoined = if (isJustJoined) _entries.removeAt(joinedIndex) else null
        val isHidden = !wasStarted || wasAtZero || isJustJoined

        group.deleteFighter(fighter)
        if (GroupManager.fighters.isNotEmpty() && GroupManager.currentIndex >= GroupManager.fighters.size) {
            GroupManager.currentIndex = 0
            GroupManager.currentRound++
        }
        val indexAfter = GroupManager.currentIndex
        val roundAfter = GroupManager.currentRound

        _entries.add(
            LogEntry(
                saved = FightEvent(round, FightEventKind.LEFT, fighter.name.value),
                target = fighter,
                source = null,
                isPlayer = fighter.isPlayer,
                undo = {
                    if (!isPresent(fighter)) {
                        onUndo()
                        val giveTurnBack = hadTurn && GroupManager.currentIndex == indexAfter && GroupManager.currentRound == roundAfter
                        if (group.uuid.value != GroupManager.freeGroup.value.uuid.value &&
                            GroupManager.groups.none { it.uuid.value == group.uuid.value }
                        ) {
                            GroupManager.restoreGroup(group, if (groupIndex >= 0) groupIndex else GroupManager.groups.size)
                        }
                        group.restoreFighter(fighter, indexInGroup.coerceAtLeast(0), indexInFight.coerceAtLeast(0))
                        if (giveTurnBack) {
                            GroupManager.currentIndex = oldIndex
                            GroupManager.currentRound = oldRound
                        }
                        if (removedJoined != null) {
                            _entries.add(joinedIndex.coerceIn(0, _entries.size), removedJoined)
                        }
                    }
                },
                action = actionNumber(),
                isHidden = isHidden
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
        // By entry, not by index: undoing a deletion can put a JOINED entry back in between
        val undone = _entries.filter { it.undo != null && it.action == last.action }
        val events = undone.map { it.event }
        for (entry in undone.asReversed()) {
            _entries.remove(entry)
            entry.undo?.invoke()
        }
        return events
    }

    fun clear() {
        _entries.clear()
        roundOffset = 0
    }

    fun restore(savedRound: Int, entries: List<LogEntry>, currentRound: Int = 1) {
        _entries.clear()
        _entries.addAll(entries)
        roundOffset = (savedRound - currentRound).coerceAtLeast(0)
    }

    internal fun rebaseConditions(fighter: Fighter, isTurnOver: Boolean, round: Int) {
        fighter.conditions.value = fighter.conditions.value.map {
            conditionFor(it.name, it.lastRound, isTurnOver, round, it.effect)
        }
    }
}
