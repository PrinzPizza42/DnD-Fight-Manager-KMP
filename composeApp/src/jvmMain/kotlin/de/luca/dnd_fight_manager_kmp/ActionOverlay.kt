package de.luca.dnd_fight_manager_kmp

import androidx.compose.foundation.ScrollbarStyle
import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import de.luca.dnd_exchange.CombatStats
import de.luca.dnd_exchange.FightEventKind
import kotlinx.coroutines.launch
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

enum class ActionMode(val label: String) { DAMAGE("Schaden"), HEAL("Heilen"), TEMP_HP("Temp. TP"), CONDITION("Zustand") }

enum class Share(val label: String) {
    FULL("voll"), HALF("halb"), DOUBLE("doppelt");

    fun of(amount: Int): Int = when (this) {
        FULL -> amount
        HALF -> amount / 2
        DOUBLE -> amount * 2
    }

    val next: Share
        get() = when (this) {
            FULL -> HALF
            HALF -> DOUBLE
            DOUBLE -> FULL
        }
}

/** All in one step for undo. Healing ignores the shares. Skips fighters without HP or no longer in the fight. */
fun applyAmount(mode: ActionMode, source: Fighter?, amount: Int, targets: List<Pair<Fighter, Share>>, cause: String? = null) {
    if (mode == ActionMode.CONDITION) return
    val sizeBefore = FightLog.entries.size
    val fallen = mutableListOf<Fighter>()
    FightLog.asOneAction {
        targets.forEach { (fighter, share) ->
            if (GroupManager.fighters.none { it === fighter }) return@forEach
            val stats = fighter.stats.value
            val oldHp = stats.hp ?: return@forEach
            val value = if (mode == ActionMode.DAMAGE) share.of(amount) else amount
            val updated = if (mode == ActionMode.DAMAGE) stats.damage(value) else stats.heal(value)
            val kind = if (mode == ActionMode.DAMAGE) FightEventKind.DAMAGE else FightEventKind.HEALING
            FightLog.changeStats(fighter, kind, value, updated, source, cause = cause)
            if (mode == ActionMode.DAMAGE && value > 0) showConcentrationCheck(fighter, value)
            if (mode == ActionMode.DAMAGE && oldHp > 0 && updated.hp == 0) fallen += fighter
        }
    }
    if (FightLog.entries.size > sizeBefore) {
        val events = FightLog.undoableEvents
        val action = FightLog.undoable?.action
        if (events.size >= 2) {
            val base = events.describeAction()
            val text = if (fallen.isNotEmpty()) {
                "$base. Bei 0 TP: ${fallen.joinToString(", ") { it.name.value }}"
            } else base
            Notices.show(text, action = action)
        } else if (fallen.isNotEmpty()) {
            showFallen(fallen)
        }
    }
}

private enum class EffectKind(val label: String) {
    NONE("Je Zug: nichts"),
    DAMAGE("Je Zug: Schaden"),
    HEAL("Je Zug: Heilung");

    val next: EffectKind
        get() = when (this) {
            NONE -> DAMAGE
            DAMAGE -> HEAL
            HEAL -> NONE
        }
}

fun applyCondition(name: String, turns: Int?, source: Fighter?, targets: List<Fighter>, effect: ConditionEffect? = null) {
    val cleanName = name.trim()
    if (cleanName.isEmpty()) return
    val sizeBefore = FightLog.entries.size
    FightLog.asOneAction {
        targets.forEach { fighter ->
            val index = GroupManager.fighters.indexOfFirst { it === fighter }
            if (index < 0) return@forEach
            val isTurnOver = index < GroupManager.currentIndex
            val condition = conditionFor(cleanName, turns, isTurnOver, effect = effect)
            FightLog.addCondition(fighter, condition, turns, source)
        }
    }
    if (FightLog.entries.size > sizeBefore) {
        val events = FightLog.undoableEvents
        if (events.size >= 2) {
            Notices.show(events.describeAction(), action = FightLog.undoable?.action)
        }
    }
}

fun removeConditionFromAll(name: String, targets: List<Fighter>) {
    val sizeBefore = FightLog.entries.size
    FightLog.asOneAction {
        targets.forEach { fighter ->
            if (GroupManager.fighters.none { it === fighter }) return@forEach
            fighter.conditions.value.filter { it.name == name }.forEach { condition ->
                FightLog.removeCondition(fighter, condition)
            }
        }
    }
    if (FightLog.entries.size > sizeBefore) {
        val events = FightLog.undoableEvents
        if (events.size >= 2) {
            Notices.show(events.describeAction(), action = FightLog.undoable?.action)
        }
    }
}

@OptIn(ExperimentalUuidApi::class, ExperimentalLayoutApi::class)
fun showActionOverlay(source: Fighter?, mode: ActionMode = ActionMode.DAMAGE, targets: List<Fighter> = emptyList(), cause: String? = null) = Overlay.showOverlay({
    var activeMode by remember { mutableStateOf(mode) }
    var currentSource by remember { mutableStateOf(source) }
    val selected = remember {
        mutableStateMapOf<Uuid, Share>().apply {
            targets.forEach { put(it.id, Share.FULL) }
        }
    }
    var amount by remember { mutableStateOf("") }
    var turns by remember { mutableStateOf(TextFieldValue("")) }
    var effectKind by remember { mutableStateOf(EffectKind.NONE) }
    var effectAmount by remember { mutableStateOf("") }
    var effectAtEnd by remember { mutableStateOf(false) }
    var ownName by remember { mutableStateOf(TextFieldValue("")) }
    var editingSaved by remember { mutableStateOf(false) }
    var showTargetError by remember { mutableStateOf(false) }
    val amountFocus = remember { FocusRequester() }
    val effectAmountFocus = remember { FocusRequester() }
    val ownNameFocus = remember { FocusRequester() }
    val scope = LocalAppScope.current

    val fighters = GroupManager.fighters.toList()
    val groups = fighters.map { it.group.value }.distinctBy { it.uuid.value }
    val activeTargets = fighters.filter { it.id in selected && (activeMode == ActionMode.CONDITION || it.stats.value.hp != null) }

    fun refocusAmount() {
        if (activeMode != ActionMode.CONDITION) amountFocus.requestFocus()
    }

    fun toggleGroup(candidates: List<Fighter>) {
        val selectable = candidates.filter { fighter ->
            !fighter.isDefeated &&
                (activeMode == ActionMode.CONDITION || fighter.stats.value.hp != null) &&
                (activeMode != ActionMode.DAMAGE || fighter !== currentSource)
        }
        if (selectable.isNotEmpty() && selectable.all { it.id in selected }) {
            selectable.forEach { selected.remove(it.id) }
        } else {
            selectable.forEach { selected.putIfAbsent(it.id, Share.FULL) }
            if (selectable.isNotEmpty()) showTargetError = false
        }
        refocusAmount()
    }

    fun submitAmount(mode: ActionMode = activeMode) {
        if (activeTargets.isEmpty()) {
            showTargetError = true
            return
        }
        val number = sumOf(amount)
        if (number == null) {
            amountFocus.requestFocus()
            return
        }
        if (mode == ActionMode.TEMP_HP) {
            val sizeBefore = FightLog.entries.size
            FightLog.giveTempHp(activeTargets, number, currentSource)
            if (FightLog.entries.size > sizeBefore) {
                val events = FightLog.undoableEvents
                if (events.size >= 2) {
                    Notices.show(events.describeAction(), action = FightLog.undoable?.action)
                }
            }
        } else {
            applyAmount(mode, currentSource, number, activeTargets.map { it to (selected[it.id] ?: Share.FULL) }, cause = cause)
        }
        Overlay.closeOverlay()
    }

    fun chosenEffect(): ConditionEffect? = when (effectKind) {
        EffectKind.NONE -> null
        EffectKind.DAMAGE -> ConditionEffect(false, sumOf(effectAmount)?.takeIf { it > 0 }, effectAtEnd)
        EffectKind.HEAL -> ConditionEffect(true, sumOf(effectAmount)?.takeIf { it > 0 }, effectAtEnd)
    }

    fun submitCondition(name: String, defaultTurns: Int? = null, defaultEffect: ConditionEffect? = null) {
        if (activeTargets.isEmpty()) {
            showTargetError = true
            return
        }
        val clean = name.trim()
        if (clean.isEmpty()) {
            ownNameFocus.requestFocus()
            return
        }
        val duration = turns.text.toIntOrNull()?.takeIf { it > 0 } ?: defaultTurns
        val effect = chosenEffect() ?: defaultEffect
        applyCondition(clean, duration, currentSource, activeTargets, effect)
        Overlay.closeOverlay()
    }

    combatOverlay("Aktion", width = 740.dp) {
        LaunchedEffect(activeMode) {
            if (activeMode != ActionMode.CONDITION) {
                withFrameNanos {}
                amountFocus.requestFocus()
            }
        }

        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            ActionMode.entries.forEach { m ->
                if (activeMode == m) {
                    Button(
                        onClick = { activeMode = m },
                        modifier = Modifier.height(28.dp),
                        colors = ButtonDefaults.buttonColors(contentColor = Color.White),
                        contentPadding = PaddingValues(horizontal = 10.dp)
                    ) { Text(m.label, maxLines = 1) }
                } else {
                    smallButton(m.label) { activeMode = m }
                }
            }
            Box(Modifier.weight(1f))
            sourceButton(currentSource) { currentSource = it }
        }

        Row(
            Modifier.weight(1f, fill = false).fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Left column: targets
            Column(
                Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (showTargetError && activeTargets.isEmpty()) {
                    Text("Wähle mindestens ein Ziel", color = Color(0xFFB00020))
                } else {
                    Text("Ziele (${activeTargets.size})", color = Color.Black)
                }

                FlowRow(
                    Modifier.fillMaxWidth().heightIn(max = 66.dp).verticalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    smallButton("Alle") { toggleGroup(fighters) }
                    groups.forEach { group ->
                        smallButton(group.name.value) {
                            toggleGroup(fighters.filter { it.group.value.uuid.value == group.uuid.value })
                        }
                    }
                }

                val listState = rememberLazyListState()
                Box(Modifier.weight(1f, fill = false).fillMaxWidth()) {
                    LazyColumn(
                        Modifier.fillMaxWidth().padding(end = 10.dp),
                        state = listState
                    ) {
                        items(fighters, key = { it.id }) { fighter ->
                            val stats = fighter.stats.value
                            val hp = stats.hp
                            val canSelect = activeMode == ActionMode.CONDITION || hp != null
                            val isChecked = canSelect && fighter.id in selected
                            val textColor = if (!canSelect || fighter.isDefeated) Color.Gray else Color.Black

                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .height(36.dp)
                                    .clickable(enabled = canSelect) {
                                        if (isChecked) {
                                            selected.remove(fighter.id)
                                        } else {
                                            selected[fighter.id] = Share.FULL
                                            showTargetError = false
                                        }
                                        refocusAmount()
                                    }
                                    .padding(horizontal = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Checkbox(
                                    checked = isChecked,
                                    onCheckedChange = null,
                                    enabled = canSelect
                                )
                                Box(
                                    Modifier
                                        .size(12.dp)
                                        .background(fighter.group.value.color.value, RoundedCornerShape(2.dp))
                                )
                                Text(
                                    fighter.name.value,
                                    color = textColor,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                val hpLabel = if (hp != null) {
                                    "TP $hp" + stats.maxHp?.let { "/$it" }.orEmpty()
                                } else {
                                    "keine TP"
                                }
                                Text(hpLabel, color = textColor, maxLines = 1)
                                if (activeMode == ActionMode.DAMAGE && isChecked) {
                                    val share = selected[fighter.id] ?: Share.FULL
                                    smallButton(share.label) {
                                        selected[fighter.id] = share.next
                                        refocusAmount()
                                    }
                                }
                            }
                        }
                    }
                    VerticalScrollbar(
                        modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight(),
                        adapter = rememberScrollbarAdapter(scrollState = listState),
                        style = ScrollbarStyle(
                            minimalHeight = 16.dp,
                            thickness = 8.dp,
                            shape = RoundedCornerShape(4.dp),
                            hoverDurationMillis = 300,
                            unhoverColor = Color.Gray,
                            hoverColor = Color.DarkGray
                        )
                    )
                }
            }

            // Right column: action controls
            Column(
                Modifier.width(320.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (activeMode != ActionMode.CONDITION) {
                    val parsed = sumOf(amount)
                    val suffix = if ("+" in amount && parsed != null) " ($parsed)" else ""
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        amountField(
                            value = amount,
                            onValueChange = { amount = it },
                            focusRequester = amountFocus,
                            onEnter = { submitAmount() },
                            onShiftEnter = {
                                submitAmount(if (activeMode == ActionMode.DAMAGE || activeMode == ActionMode.HEAL) ActionMode.HEAL else activeMode)
                            },
                            onEscape = Overlay::closeOverlay,
                            width = 130.dp
                        )
                        Button(
                            onClick = { submitAmount() },
                            colors = ButtonDefaults.buttonColors(contentColor = Color.White)
                        ) {
                            val label = when (activeMode) {
                                ActionMode.DAMAGE -> "Schaden zufügen"
                                ActionMode.HEAL -> "TP heilen"
                                ActionMode.TEMP_HP -> "Temporäre TP geben"
                                ActionMode.CONDITION -> ""
                            }
                            Text(label + suffix)
                        }
                    }
                } else {
                    optionalNumberField(
                        turns,
                        { turns = it },
                        "Dauer in eigenen Zügen (leer = unbegrenzt)",
                        Modifier.fillMaxWidth()
                    ) {}

                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        smallButton(effectKind.label) { effectKind = effectKind.next }
                        if (effectKind != EffectKind.NONE) {
                            amountField(
                                value = effectAmount,
                                onValueChange = { effectAmount = it },
                                focusRequester = effectAmountFocus,
                                onEnter = { if (ownName.text.isNotBlank()) submitCondition(ownName.text) },
                                onEscape = Overlay::closeOverlay,
                                width = 60.dp
                            )
                            smallButton(if (effectAtEnd) "Zugende" else "Zugbeginn") { effectAtEnd = !effectAtEnd }
                        }
                    }

                    val condScroll = rememberScrollState()
                    val saved = SavedConditions.all.orEmpty()
                    if (saved.isEmpty() && editingSaved) editingSaved = false
                    val targetConditions = activeTargets.flatMap { fighter ->
                        val index = fighters.indexOfFirst { it === fighter }
                        val isTurnOver = index >= 0 && index < GroupManager.currentIndex
                        fighter.conditions.value.filter { c ->
                            val rem = c.remaining(isTurnOver)
                            rem == null || rem >= 0
                        }.map { it.name }
                    }.distinct()

                    Box(Modifier.weight(1f, fill = false).fillMaxWidth()) {
                        Column(
                            Modifier.fillMaxWidth().verticalScroll(condScroll).padding(end = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (saved.isNotEmpty()) {
                                Row(
                                    Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("Gespeichert", fontWeight = FontWeight.Bold, color = Color.Black, modifier = Modifier.weight(1f))
                                    smallButton(if (editingSaved) "Fertig" else "Bearbeiten") {
                                        editingSaved = !editingSaved
                                    }
                                }
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    verticalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    saved.forEach { item ->
                                        val base = listOfNotNull(
                                            item.name,
                                            item.turns?.toString(),
                                            item.effect?.let(::effectLabel)
                                        ).joinToString(" ")
                                        val label = if (editingSaved) "$base ✕" else base
                                        smallButton(label) {
                                            if (editingSaved) {
                                                scope.launch { SavedConditions.remove(item) }
                                            } else {
                                                submitCondition(item.name, defaultTurns = item.turns, defaultEffect = item.effect)
                                            }
                                        }
                                    }
                                }
                            }

                            if (targetConditions.isNotEmpty()) {
                                Text("Bei den Zielen", fontWeight = FontWeight.Bold, color = Color.Black)
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    verticalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    targetConditions.forEach { name ->
                                        smallButton("$name ✕") {
                                            removeConditionFromAll(name, activeTargets)
                                            Overlay.closeOverlay()
                                        }
                                    }
                                }
                            }

                            Text("Alle Zustände", fontWeight = FontWeight.Bold, color = Color.Black)
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                verticalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                CONDITIONS.forEach { name ->
                                    smallButton(name) { submitCondition(name) }
                                }
                            }
                        }
                        VerticalScrollbar(
                            modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight(),
                            adapter = rememberScrollbarAdapter(scrollState = condScroll),
                            style = ScrollbarStyle(
                                minimalHeight = 16.dp,
                                thickness = 8.dp,
                                shape = RoundedCornerShape(4.dp),
                                hoverDurationMillis = 300,
                                unhoverColor = Color.Gray,
                                hoverColor = Color.DarkGray
                            )
                        )
                    }

                    textField(
                        ownName,
                        { if (it.text.length <= 40) ownName = it },
                        "Eigener Zustand",
                        Modifier.fillMaxWidth().focusRequester(ownNameFocus),
                        { submitCondition(ownName.text) }
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { submitCondition(ownName.text) },
                            colors = ButtonDefaults.buttonColors(contentColor = Color.White)
                        ) { Text("Hinzufügen") }
                        smallButton("Speichern") {
                            val clean = ownName.text.trim()
                            if (clean.isEmpty()) {
                                ownNameFocus.requestFocus()
                            } else {
                                val duration = turns.text.toIntOrNull()?.takeIf { it > 0 }
                                scope.launch { SavedConditions.add(SavedCondition(clean, duration, chosenEffect())) }
                            }
                        }
                    }
                }
            }
        }
    }
})
