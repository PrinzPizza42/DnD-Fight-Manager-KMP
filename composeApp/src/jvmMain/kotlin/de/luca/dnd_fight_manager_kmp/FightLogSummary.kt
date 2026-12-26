package de.luca.dnd_fight_manager_kmp

import de.luca.dnd_exchange.FightEvent
import de.luca.dnd_exchange.FightEventKind

internal data class FighterSummaryStats(
    val name: String,
    val damageDealt: Int = 0,
    val hitsDealt: Int = 0,
    val maxHitDealt: Int = 0,
    val defeated: Int = 0,
    val damageTaken: Int = 0,
    val healingGiven: Int = 0,
    val healingReceived: Int = 0,
    val tempHpReceived: Int = 0,
    val deathSaveSuccesses: Int = 0,
    val deathSaveFailures: Int = 0,
    val stabilized: Boolean = false,
    val diedBySaves: Boolean = false,
    val fellInRounds: List<Int> = emptyList(),
    val revivedInRounds: List<Int> = emptyList(),
    val conditionsReceived: List<String> = emptyList()
)

internal data class FightSummary(
    val rounds: Int,
    val totalDamage: Int,
    val totalHealing: Int,
    val biggestHit: Pair<String, Int>?,
    val fighters: List<FighterSummaryStats>
)

private class MutableFighterStats(val name: String) {
    var damageDealt = 0
    var hitsDealt = 0
    var maxHitDealt = 0
    var defeated = 0
    var damageTaken = 0
    var healingGiven = 0
    var healingReceived = 0
    var tempHpReceived = 0
    var deathSaveSuccesses = 0
    var deathSaveFailures = 0
    var stabilized = false
    var diedBySaves = false
    val fellInRounds = mutableListOf<Int>()
    val revivedInRounds = mutableListOf<Int>()
    val conditionsReceived = linkedSetOf<String>()

    fun toImmutable() = FighterSummaryStats(
        name = name,
        damageDealt = damageDealt,
        hitsDealt = hitsDealt,
        maxHitDealt = maxHitDealt,
        defeated = defeated,
        damageTaken = damageTaken,
        healingGiven = healingGiven,
        healingReceived = healingReceived,
        tempHpReceived = tempHpReceived,
        deathSaveSuccesses = deathSaveSuccesses,
        deathSaveFailures = deathSaveFailures,
        stabilized = stabilized,
        diedBySaves = diedBySaves,
        fellInRounds = fellInRounds.toList(),
        revivedInRounds = revivedInRounds.toList(),
        conditionsReceived = conditionsReceived.toList()
    )
}

internal fun buildFightSummary(
    events: List<FightEvent>,
    rounds: Int,
    fighterOrder: List<String> = emptyList()
): FightSummary {
    val stats = linkedMapOf<String, MutableFighterStats>()
    val isDown = mutableMapOf<String, Boolean>()
    var totalDamage = 0
    var totalHealing = 0
    var biggestHit: Pair<String, Int>? = null

    fun of(name: String) = stats.getOrPut(name) { MutableFighterStats(name) }

    for (event in events) {
        val target = event.fighter
        val source = event.source?.takeIf { it != target }
        val amount = event.amount ?: 0

        when (event.kind) {
            FightEventKind.DAMAGE -> {
                if (target != null) {
                    if (amount > 0) {
                        totalDamage += amount
                        of(target).damageTaken += amount
                        if (source != null) {
                            val attacker = of(source)
                            attacker.damageDealt += amount
                            attacker.hitsDealt += 1
                            if (amount > attacker.maxHitDealt) attacker.maxHitDealt = amount
                            if (biggestHit == null || amount > biggestHit.second) {
                                biggestHit = source to amount
                            }
                        }
                    }
                    if (event.hp == 0) {
                        if (isDown[target] != true) {
                            isDown[target] = true
                            of(target).fellInRounds += event.round
                            if (source != null) of(source).defeated += 1
                        }
                    } else if ((event.hp ?: 0) > 0) {
                        isDown[target] = false
                    }
                }
            }
            FightEventKind.HEALING -> {
                if (target != null) {
                    if (amount > 0) {
                        totalHealing += amount
                        of(target).healingReceived += amount
                        if (source != null) of(source).healingGiven += amount
                    }
                    if ((event.hp ?: 0) > 0) isDown[target] = false
                }
            }
            FightEventKind.REVIVED -> {
                if (target != null) {
                    if (amount > 0) {
                        totalHealing += amount
                        of(target).healingReceived += amount
                        if (source != null) of(source).healingGiven += amount
                    }
                    isDown[target] = false
                    of(target).revivedInRounds += event.round
                }
            }
            FightEventKind.HP_SET -> {
                if (target != null) {
                    if (event.hp == 0) {
                        if (isDown[target] != true) {
                            isDown[target] = true
                            of(target).fellInRounds += event.round
                        }
                    } else if ((event.hp ?: 0) > 0) {
                        isDown[target] = false
                    }
                }
            }
            FightEventKind.TEMP_HP -> {
                if (target != null && amount > 0) {
                    of(target).tempHpReceived += amount
                }
            }
            FightEventKind.DEATH_SAVE -> {
                if (target != null) {
                    val s = of(target)
                    if (event.text == "success") {
                        s.deathSaveSuccesses += 1
                        if (amount >= 3) s.stabilized = true
                    } else {
                        s.deathSaveFailures += 1
                        if (amount >= 3) s.diedBySaves = true
                    }
                }
            }
            FightEventKind.CONDITION_ADDED -> {
                val cond = event.text?.takeIf { it.isNotBlank() }
                if (target != null && cond != null) {
                    of(target).conditionsReceived += cond
                }
            }
            FightEventKind.STAT_CHANGED,
            FightEventKind.COUNTER_CHANGED,
            FightEventKind.CONDITION_REMOVED,
            FightEventKind.JOINED,
            FightEventKind.LEFT,
            FightEventKind.NOTE -> Unit
        }
    }

    val orderedNames = buildList {
        val seen = mutableSetOf<String>()
        for (name in fighterOrder) {
            if (name in stats && seen.add(name)) add(name)
        }
        for (name in stats.keys) {
            if (seen.add(name)) add(name)
        }
    }

    return FightSummary(
        rounds = rounds,
        totalDamage = totalDamage,
        totalHealing = totalHealing,
        biggestHit = biggestHit,
        fighters = orderedNames.map { stats.getValue(it).toImmutable() }
    )
}

internal fun FightSummary.highlightLine(): String {
    val parts = buildList {
        add("Runde $rounds (${rounds * 6} Sek.)")
        if (totalDamage > 0) add("$totalDamage Schaden gesamt")
        if (totalHealing > 0) add("$totalHealing Heilung")
        if (biggestHit != null) add("Höchster Treffer: ${biggestHit.second} (${biggestHit.first})")
    }
    return parts.joinToString(" · ")
}

internal fun FighterSummaryStats.describeLine(): String {
    val parts = buildList {
        if (damageDealt > 0) {
            val hitText = if (hitsDealt == 1) "1 Treffer" else "$hitsDealt Treffer"
            val detail = if (hitsDealt > 1) "$hitText, max. $maxHitDealt" else hitText
            add("$damageDealt Schaden ausgeteilt ($detail)")
        }
        if (defeated > 0) add("$defeated besiegt")
        if (healingGiven > 0) add("$healingGiven Heilung gewirkt")
        if (damageTaken > 0) add("$damageTaken Schaden erlitten")
        if (healingReceived > 0) add("$healingReceived geheilt")
        if (tempHpReceived > 0) add("$tempHpReceived Temp. TP")
        if (deathSaveSuccesses > 0 || deathSaveFailures > 0) {
            val status = when {
                diedBySaves -> ", tot"
                stabilized -> ", stabil"
                else -> ""
            }
            add("Rettungswürfe: ${deathSaveSuccesses}✓ ${deathSaveFailures}✗$status")
        }
        if (fellInRounds.isNotEmpty()) add("gefallen in Runde ${fellInRounds.joinToString(", ")}")
        if (revivedInRounds.isNotEmpty()) add("wiederbelebt in Runde ${revivedInRounds.joinToString(", ")}")
        if (conditionsReceived.isNotEmpty()) add("Zustände: ${conditionsReceived.joinToString(", ")}")
    }
    return "$name: ${parts.joinToString(" · ")}"
}

internal fun formatLogForClipboard(
    entries: List<LogEntry>,
    rounds: Int,
    fighterOrder: List<String> = emptyList()
): String {
    if (entries.isEmpty()) return "Noch nichts passiert"
    val events = entries.map { it.event }
    val summary = buildFightSummary(events, rounds, fighterOrder)
    return buildString {
        appendLine("## Zusammenfassung")
        appendLine(summary.highlightLine())
        if (summary.fighters.isNotEmpty()) {
            appendLine()
            summary.fighters.forEach { appendLine("- ${it.describeLine()}") }
        }
        appendLine()
        appendLine("## Verlauf")
        events.groupBy { it.round }.toSortedMap().forEach { (round, roundEvents) ->
            appendLine()
            appendLine("### Runde $round")
            roundEvents.forEach { appendLine("- ${it.describe()}") }
        }
    }.trimEnd()
}
