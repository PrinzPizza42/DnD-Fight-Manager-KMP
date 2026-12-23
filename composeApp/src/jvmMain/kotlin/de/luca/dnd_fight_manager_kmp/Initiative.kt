package de.luca.dnd_fight_manager_kmp

import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import de.luca.dnd_exchange.InitiativeMode
import de.luca.dnd_exchange.InitiativeRule
import de.luca.dnd_exchange.RollKind
import de.luca.dnd_fight_manager_kmp.Overlay.closeOverlay
import de.luca.dnd_fight_manager_kmp.hotkeys.KeyBinds
import de.luca.dnd_fight_manager_kmp.hotkeys.KeyBinds.menuFocusRequester
import kotlin.random.Random
import kotlin.uuid.ExperimentalUuidApi

fun signed(number: Int) = if(number >= 0) "+$number" else "$number"

/** Groups that always act first, then the highest value including the bonus of the group. */
fun sortByInitiative() {
    GroupManager.fighters.sortWith(
        compareByDescending<Fighter> { it.group.value.rule.value.alwaysFirst }
            .thenByDescending { it.initiative.value + it.group.value.rule.value.modifier }
    )
}

private fun RollKind.roll(random: Random): Int {
    fun d20() = random.nextInt(1, 21)
    return when(this) {
        RollKind.NORMAL -> d20()
        RollKind.ADVANTAGE -> maxOf(d20(), d20())
        RollKind.DISADVANTAGE -> minOf(d20(), d20())
    }
}

/** Sets the values of all fighters in [group]. The bonus of the group is not included, it is shown separately. */
fun setInitiative(group: Group, rule: InitiativeRule, random: Random = Random) {
    val fighters = group.fighters.value
    when(rule.mode) {
        InitiativeMode.MANUAL -> {}
        InitiativeMode.FIXED -> fighters.forEach { it.initiative.value = rule.fixedValue }
        InitiativeMode.ROLL_EACH -> fighters.forEach { it.initiative.value = rule.roll.roll(random) + it.initiativeBonus }
        InitiativeMode.ROLL_ONCE -> {
            val roll = rule.roll.roll(random)
            fighters.forEach { it.initiative.value = roll + it.initiativeBonus }
        }
    }
}

/** Applies the rules and sorts. Whoever has the turn keeps it, unless the fight has not started yet. */
fun applyInitiative(rules: Map<Group, InitiativeRule>, random: Random = Random) {
    val hasStarted = GroupManager.currentRound > 1 || GroupManager.currentIndex > 0
    val current = GroupManager.fighters.getOrNull(GroupManager.currentIndex)
    rules.forEach { (group, rule) ->
        setInitiative(group, rule, random)
        // Back to manual, so opening the menu again for reinforcements does not roll again for everyone
        group.rule.value = rule.copy(mode = InitiativeMode.MANUAL)
    }
    sortByInitiative()
    if(hasStarted && current != null) GroupManager.currentIndex = GroupManager.fighters.indexOfFirst { it === current }
}

fun showInitiativeOverlay() = Overlay.showOverlay({ initiativeOverlay() })

@OptIn(ExperimentalUuidApi::class)
@Composable
private fun initiativeOverlay() {
    val groups = remember { (GroupManager.groups + GroupManager.freeGroup.value).filter { it.fighters.value.isNotEmpty() } }
    val rules = remember { mutableStateMapOf(*groups.map { it.uuid.value to it.rule.value }.toTypedArray()) }
    var ambushBonus by remember { mutableStateOf(Data.loadAmbushBonus()) }

    fun apply() {
        Data.saveAmbushBonus(ambushBonus)
        applyInitiative(groups.associateWith { rules.getValue(it.uuid.value) })
        closeOverlay()
    }

    Box(
        Modifier
            .size(660.dp, 560.dp)
            .background(Color.White, RoundedCornerShape(10.dp))
            .padding(20.dp)
            .focusRequester(menuFocusRequester)
            .focusable()
            .onKeyEvent { event -> KeyBinds.onKeyPress(event) }
    ) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Initiative")
                Box(Modifier.weight(1f))
                Text("Bonus bei Überfall", Modifier.padding(horizontal = 5.dp))
                numberField(ambushBonus) { ambushBonus = it }
                IconButton(
                    onClick = { closeOverlay() },
                    content = { Icon(imageVector = Icons.Default.Close, contentDescription = "Schließen") }
                )
            }

            if(groups.isEmpty()) {
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Text("Keine Kämpfer gefunden", color = Color.Gray)
                }
            }
            else {
                LazyColumn(
                    Modifier
                        .weight(1f)
                        .padding(vertical = 10.dp)
                        .background(Color(0xFFEEEEEE), RoundedCornerShape(5.dp))
                ) {
                    items(groups, key = { it.uuid.value.toString() }) { group ->
                        groupRule(group, rules.getValue(group.uuid.value), ambushBonus) { rules[group.uuid.value] = it }
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                    val isRolling = rules.values.any { it.mode == InitiativeMode.ROLL_EACH || it.mode == InitiativeMode.ROLL_ONCE }
                    Button(onClick = { apply() }, content = { Text(if(isRolling) "Würfeln und sortieren" else "Übernehmen und sortieren") })
                }
            }
        }
    }
    LaunchedEffect(Unit) { menuFocusRequester.requestFocus() }
    LaunchedEffect(KeyBinds.closeMenu.value) { if(KeyBinds.closeMenu.value) closeOverlay() }
}

@Composable
private fun groupRule(group: Group, rule: InitiativeRule, ambushBonus: Int, onChange: (InitiativeRule) -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(5.dp)
            .background(Color.LightGray, RoundedCornerShape(10.dp))
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            Box(Modifier.size(20.dp).background(group.color.value, RoundedCornerShape(5.dp)))
            Text(
                "${if(group === GroupManager.freeGroup.value) "Ohne Gruppe" else group.name.value} (${group.fighters.value.size})",
                Modifier.weight(1f).padding(horizontal = 5.dp),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            val isAmbush = ambushBonus != 0 && rule.modifier == ambushBonus
            choice("Überfall", isAmbush) { onChange(rule.copy(modifier = if(isAmbush) 0 else ambushBonus)) }
            choice("Immer zuerst", rule.alwaysFirst) { onChange(rule.copy(alwaysFirst = !rule.alwaysFirst)) }
            Text("Bonus")
            numberField(rule.modifier) { onChange(rule.copy(modifier = it)) }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            choice("Selbst eintragen", rule.mode == InitiativeMode.MANUAL) { onChange(rule.copy(mode = InitiativeMode.MANUAL)) }
            choice("Einzeln würfeln", rule.mode == InitiativeMode.ROLL_EACH) { onChange(rule.copy(mode = InitiativeMode.ROLL_EACH)) }
            choice("Einmal für alle", rule.mode == InitiativeMode.ROLL_ONCE) { onChange(rule.copy(mode = InitiativeMode.ROLL_ONCE)) }
            choice("Fester Wert", rule.mode == InitiativeMode.FIXED) { onChange(rule.copy(mode = InitiativeMode.FIXED)) }
            if(rule.mode == InitiativeMode.FIXED) numberField(rule.fixedValue) { onChange(rule.copy(fixedValue = it)) }
        }
        if(rule.mode == InitiativeMode.ROLL_EACH || rule.mode == InitiativeMode.ROLL_ONCE) {
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                choice("Normal", rule.roll == RollKind.NORMAL) { onChange(rule.copy(roll = RollKind.NORMAL)) }
                choice("Vorteil", rule.roll == RollKind.ADVANTAGE) { onChange(rule.copy(roll = RollKind.ADVANTAGE)) }
                choice("Nachteil", rule.roll == RollKind.DISADVANTAGE) { onChange(rule.copy(roll = RollKind.DISADVANTAGE)) }
            }
        }
    }
}

/** A button that is filled while it is chosen. */
@Composable
private fun choice(text: String, isSelected: Boolean, onClick: () -> Unit) {
    val modifier = Modifier.height(32.dp)
    val padding = PaddingValues(horizontal = 12.dp)
    if(isSelected) Button(onClick, modifier, contentPadding = padding) { Text(text, maxLines = 1) }
    else OutlinedButton(
        onClick,
        modifier,
        colors = ButtonDefaults.outlinedButtonColors(containerColor = Color.White, contentColor = Color.Black),
        contentPadding = padding
    ) { Text(text, maxLines = 1) }
}

/** Unlike textFieldInt it takes negative numbers. An empty field counts as 0. */
@Composable
private fun numberField(value: Int, onChange: (Int) -> Unit) {
    var state by remember { mutableStateOf(TextFieldValue(value.toString())) }
    LaunchedEffect(value) { if((state.text.toIntOrNull() ?: 0) != value) state = TextFieldValue(value.toString()) }
    textField(
        state,
        { new ->
            if(new.text.matches(Regex("[+-]?\\d{0,3}"))) {
                state = new
                onChange(new.text.toIntOrNull() ?: 0)
            }
        },
        modifier = Modifier.width(70.dp),
        focusAllOnSelect = true
    )
}
