package de.luca.dnd_fight_manager_kmp

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import de.luca.dnd_exchange.CombatStats
import de.luca.dnd_exchange.FightEventKind
import de.luca.dnd_fight_manager_kmp.Overlay.closeOverlay
import de.luca.dnd_fight_manager_kmp.hotkeys.KeyBinds
import de.luca.dnd_fight_manager_kmp.hotkeys.KeyBinds.menuFocusRequester
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Lasts until the end of the turn of its fighter in round [lastRound], or until it is removed if that is null.
 * The remaining time is calculated from the current turn, so going back a turn also brings it back.
 */
data class Condition(val name: String, val lastRound: Int?)

/** How many of its own turns the fighter still has to end. Null if there is no limit, 0 if it has just ended. */
fun Condition.remaining(isTurnOver: Boolean, round: Int = GroupManager.currentRound): Int? =
    lastRound?.let { it - round + if(isTurnOver) 0 else 1 }

fun conditionFor(name: String, turns: Int?, isTurnOver: Boolean, round: Int = GroupManager.currentRound) =
    Condition(name, turns?.let { it + round - if(isTurnOver) 0 else 1 })

/** Temporary hit points are lost first. */
fun CombatStats.damage(amount: Int): CombatStats {
    val current = hp ?: return this
    val absorbed = minOf(tempHp, amount)
    return copy(hp = (current - (amount - absorbed)).coerceAtLeast(0), tempHp = tempHp - absorbed)
}

fun CombatStats.heal(amount: Int): CombatStats {
    val current = hp ?: return this
    return copy(hp = (current + amount).coerceAtMost(maxOf(maxHp ?: Int.MAX_VALUE, current)))
}

internal fun hpChange(old: CombatStats, new: CombatStats): Int {
    val oldHp = old.hp ?: return 0
    val newHp = new.hp ?: return 0
    return (newHp + new.tempHp) - (oldHp + old.tempHp)
}

private val CONDITIONS = listOf(
    "Betäubt", "Bewusstlos", "Bezaubert", "Blind", "Erschöpft", "Festgesetzt", "Gelähmt", "Gepackt", "Kampfunfähig",
    "Konzentration", "Liegend", "Taub", "Unsichtbar", "Verängstigt", "Vergiftet", "Versteinert"
)

/** Lives as long as the main window. */
val LocalAppScope = staticCompositionLocalOf<CoroutineScope> { error("No scope") }

private val HURT = Color(0xFFB26A00)
private val DOWN = Color(0xFFB00020)
private val FLASH_RED = Color(0xFFFF8A80)
private val FLASH_GREEN = Color(0xFFA5D6A7)

/** Hit points, armor class and conditions below the name of a fighter. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun combatLine(fighter: Fighter, isTurnOver: Boolean) {
    val stats = fighter.stats.value
    val hp = stats.hp
    var previous by remember { mutableStateOf(stats) }
    val flash = remember { Animatable(0f) }
    var flashColor by remember { mutableStateOf(Color.White) }

    LaunchedEffect(stats) {
        val diff = hpChange(previous, stats)
        previous = stats
        if(diff != 0) {
            flashColor = if(diff < 0) FLASH_RED else FLASH_GREEN
            flash.snapTo(1f)
            delay(150)
            flash.animateTo(0f, tween(800))
        } else if(flash.value > 0f) {
            flash.animateTo(0f, tween(300))
        }
    }

    Row(
        Modifier.fillMaxWidth().padding(start = 5.dp, end = 5.dp, top = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        val label = listOfNotNull(
            hp?.let { "TP $it" + stats.maxHp?.let { max -> "/$max" }.orEmpty() + if(stats.tempHp > 0) " +${stats.tempHp}" else "" },
            stats.armorClass?.let { "RK $it" }
        ).joinToString("  ").ifEmpty { "+ TP / RK" }
        smallButton(
            label,
            color = when {
                flash.value > 0f -> Color.Black
                hp == 0 -> DOWN
                hp != null && stats.maxHp != null && hp * 2 <= stats.maxHp!! -> HURT
                else -> Color.Black
            },
            background = lerp(Color.White, flashColor, flash.value)
        ) { showStatsOverlay(fighter) }

        if(fighter.entity != null) {
            // Not tied to this row, which disappears when scrolling
            val scope = LocalAppScope.current
            smallButton(if(dungeonMasterLink.isStarting) "Öffnet…" else "Infos") { scope.launch { dungeonMasterLink.open(fighter) } }
        }

        if(hp != null) {
            var amount by remember { mutableStateOf("") }
            var chosen by remember(GroupManager.currentIndex, GroupManager.currentRound, FightLog.currentFighter) { mutableStateOf<Source?>(null) }
            val source = (chosen ?: Source(FightLog.currentFighter)).fighter
            val amountFocus = remember { FocusRequester() }
            fun use(kind: FightEventKind, change: (CombatStats, Int) -> CombatStats) {
                val number = amount.toIntOrNull()
                if(number == null) {
                    // Shows where the number belongs
                    amountFocus.requestFocus()
                    return
                }
                val oldHp = fighter.stats.value.hp
                val updated = change(fighter.stats.value, number)
                FightLog.changeStats(fighter, kind, number, updated, source)
                if(oldHp != null && oldHp > 0 && updated.hp == 0) showFallen(listOf(fighter))
                amount = ""
                chosen = null
                menuFocusRequester.requestFocus()
            }
            amountField(amount, { amount = it }, amountFocus, onEnter = { use(FightEventKind.DAMAGE, CombatStats::damage) })
            smallButton("Schaden") { use(FightEventKind.DAMAGE, CombatStats::damage) }
            smallButton("Heilen") { use(FightEventKind.HEALING, CombatStats::heal) }
            if(amount.isNotEmpty()) sourceButton(source) { chosen = Source(it) }
        }

        FlowRow(
            Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            fighter.conditions.value.forEach { condition ->
                val remaining = condition.remaining(isTurnOver)
                // Shown as over for one round, so nobody misses it
                if(remaining == null || remaining >= 0) conditionChip(condition.name, remaining) {
                    FightLog.removeCondition(fighter, condition)
                }
            }
            smallButton("+ Zustand") { showConditionOverlay(fighter) }
        }
    }
}

@Composable
private fun conditionChip(name: String, remaining: Int?, onRemove: () -> Unit) {
    val isOver = remaining == 0
    Row(
        Modifier
            .height(28.dp)
            .background(if(isOver) Color.Gray else Color(0xFF5E4B8B), RoundedCornerShape(5.dp))
            .padding(start = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val time = if(isOver) " vorbei" else remaining?.let { " $it" }.orEmpty()
        Text(name + time, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
        Box(Modifier.size(28.dp).clickable(onClick = onRemove), contentAlignment = Alignment.Center) {
            Icon(Icons.Default.Close, contentDescription = "$name entfernen", tint = Color.White, modifier = Modifier.size(16.dp))
        }
    }
}

private class Source(val fighter: Fighter?)

@Composable
internal fun sourceButton(source: Fighter?, onChange: (Fighter?) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    val label = if(source != null) "von ${source.name.value}" else "von niemandem"
    Box {
        smallButton(label, Modifier.widthIn(max = 140.dp)) { expanded = true }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            containerColor = Color.White
        ) {
            GroupManager.fighters.forEach { other ->
                DropdownMenuItem(
                    text = { Text(other.name.value, color = Color.Black) },
                    onClick = { onChange(other); expanded = false }
                )
            }
            DropdownMenuItem(
                text = { Text("Niemand", color = Color.Black) },
                onClick = { onChange(null); expanded = false }
            )
        }
    }
}

@Composable
internal fun smallButton(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = Color.Black,
    background: Color = Color.White,
    onClick: () -> Unit
) {
    OutlinedButton(
        onClick,
        modifier.height(28.dp),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = background,
            contentColor = color
        ),
        contentPadding = PaddingValues(horizontal = 10.dp)
    ) { Text(text, maxLines = 1, overflow = TextOverflow.Ellipsis) }
}

@Composable
internal fun amountField(
    value: String,
    onValueChange: (String) -> Unit,
    focusRequester: FocusRequester,
    onEnter: () -> Unit,
    onEscape: () -> Unit = { menuFocusRequester.requestFocus() }
) {
    BasicTextField(
        value = value,
        onValueChange = { text -> onValueChange(text.filter { it.isDigit() }.take(4)) },
        singleLine = true,
        modifier = Modifier
            .size(50.dp, 28.dp)
            .focusRequester(focusRequester)
            .background(Color.White, RoundedCornerShape(5.dp))
            .border(1.dp, Color.Gray, RoundedCornerShape(5.dp))
            .onPreviewKeyEvent { event ->
                when(event.key) {
                    Key.Enter, Key.NumPadEnter -> { if(event.type == KeyEventType.KeyDown) onEnter(); true }
                    Key.Escape -> { if(event.type == KeyEventType.KeyDown) onEscape(); true }
                    else -> false
                }
            },
        decorationBox = { input -> Box(Modifier.padding(horizontal = 6.dp), contentAlignment = Alignment.CenterStart) {
            if(value.isEmpty()) Text("Zahl", color = Color.Gray, maxLines = 1)
            input()
        } }
    )
}

@Composable
internal fun combatOverlay(title: String, width: Dp = 520.dp, content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier
            .width(width)
            .background(Color.White, RoundedCornerShape(10.dp))
            .padding(20.dp)
            .focusRequester(menuFocusRequester)
            .focusable()
            .onKeyEvent { event -> KeyBinds.onKeyPress(event) },
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            IconButton(
                onClick = { closeOverlay() },
                content = { Icon(imageVector = Icons.Default.Close, contentDescription = "Schließen") }
            )
        }
        content()
    }
    LaunchedEffect(Unit) { menuFocusRequester.requestFocus() }
    LaunchedEffect(KeyBinds.closeMenu.value) { if(KeyBinds.closeMenu.value) closeOverlay() }
}

private fun showStatsOverlay(fighter: Fighter) = Overlay.showOverlay({
    val old = fighter.stats.value
    var maxHp by remember { mutableStateOf(TextFieldValue(old.maxHp?.toString().orEmpty())) }
    var hp by remember { mutableStateOf(TextFieldValue(old.hp?.toString().orEmpty())) }
    var tempHp by remember { mutableStateOf(TextFieldValue(old.tempHp.takeIf { it > 0 }?.toString().orEmpty())) }
    var armorClass by remember { mutableStateOf(TextFieldValue(old.armorClass?.toString().orEmpty())) }
    var skipWhenDown by remember { mutableStateOf(fighter.skipWhenDown.value) }

    fun apply() {
        val max = maxHp.text.toIntOrNull()
        FightLog.changeStats(fighter, FightEventKind.HP_SET, null, CombatStats(armorClass.text.toIntOrNull(), max, hp.text.toIntOrNull() ?: max, tempHp.text.toIntOrNull() ?: 0))
        fighter.skipWhenDown.value = skipWhenDown
        closeOverlay()
    }

    combatOverlay("Werte von ${fighter.name.value}") {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            optionalNumberField(maxHp, { maxHp = it }, "TP max.", Modifier.weight(1f), ::apply)
            optionalNumberField(hp, { hp = it }, "TP jetzt", Modifier.weight(1f), ::apply)
            optionalNumberField(tempHp, { tempHp = it }, "Temporär", Modifier.weight(1f), ::apply)
            optionalNumberField(armorClass, { armorClass = it }, "RK", Modifier.weight(1f), ::apply)
        }
        Row(Modifier.clickable { skipWhenDown = !skipWhenDown }, verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = skipWhenDown, onCheckedChange = { skipWhenDown = it })
            Text("Bei 0 TP besiegt: Zug überspringen")
        }
        Button(onClick = { apply() }, modifier = Modifier.align(Alignment.CenterHorizontally), content = { Text("Übernehmen") })
    }
})

@OptIn(ExperimentalLayoutApi::class)
private fun showConditionOverlay(fighter: Fighter) = Overlay.showOverlay({
    var turns by remember { mutableStateOf(TextFieldValue("")) }
    var ownName by remember { mutableStateOf(TextFieldValue("")) }
    var chosen by remember(GroupManager.currentIndex, GroupManager.currentRound, FightLog.currentFighter) { mutableStateOf<Source?>(null) }
    val source = (chosen ?: Source(FightLog.currentFighter)).fighter

    fun add(name: String) {
        val cleanName = name.trim()
        if(cleanName.isEmpty()) return
        val isTurnOver = GroupManager.fighters.indexOfFirst { it === fighter } < GroupManager.currentIndex
        val duration = turns.text.toIntOrNull()?.takeIf { it > 0 }
        val condition = conditionFor(cleanName, duration, isTurnOver)
        FightLog.addCondition(fighter, condition, duration, source)
        closeOverlay()
    }

    combatOverlay("Zustand für ${fighter.name.value}") {
        optionalNumberField(turns, { turns = it }, "Dauer in eigenen Zügen (leer = unbegrenzt)", Modifier.fillMaxWidth()) {}
        sourceButton(source) { chosen = Source(it) }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            CONDITIONS.forEach { name -> smallButton(name) { add(name) } }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            textField(ownName, { ownName = it }, "Eigener Zustand", Modifier.weight(1f), { add(ownName.text) })
            Button(onClick = { add(ownName.text) }, enabled = ownName.text.isNotBlank(), content = { Text("Hinzufügen") })
        }
    }
})

@Composable
private fun optionalNumberField(value: TextFieldValue, onChange: (TextFieldValue) -> Unit, label: String, modifier: Modifier, onEnter: () -> Unit) {
    textField(value, { if(it.text.length <= 4 && it.text.all(Char::isDigit)) onChange(it) }, label, modifier, onEnter, focusAllOnSelect = true)
}
