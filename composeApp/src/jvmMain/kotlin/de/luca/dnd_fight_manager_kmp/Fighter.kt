package de.luca.dnd_fight_manager_kmp

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.DropdownMenuItem
import androidx.compose.material.ExperimentalMaterialApi
import androidx.compose.material.ExposedDropdownMenuBox
import androidx.compose.material.ExposedDropdownMenuDefaults
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Text
import androidx.compose.material.TextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import de.luca.dnd_exchange.CombatStats
import de.luca.dnd_exchange.EntityRef
import de.luca.dnd_fight_manager_kmp.Data.SEPARATOR
import java.net.URLDecoder
import java.net.URLEncoder
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

data class DeathSaves(val successes: Int = 0, val failures: Int = 0)

data class Fighter(
    var name: MutableState<String> = mutableStateOf("Name"),
    var extraInfo: MutableState<String> = mutableStateOf("Info"),
    var initiative: MutableState<Int> = mutableStateOf(1),
    var group: MutableState<Group> = mutableStateOf(GroupManager.freeGroup.value),
    /** Set if the fighter comes from the Dungeon Master Manager. */
    val entity: EntityRef? = null,
    val stats: MutableState<CombatStats> = mutableStateOf(CombatStats()),
    val conditions: MutableState<List<Condition>> = mutableStateOf(emptyList()),
    /** False for players, because they still make death saving throws. */
    val skipWhenDown: MutableState<Boolean> = mutableStateOf(false),
    /** Such as "PC", "NPC" or "Monster". Null for fighters that were created here. */
    val entityType: String? = null,
    val counters: MutableState<List<Counter>> = mutableStateOf(emptyList()),
    val deathSaves: MutableState<DeathSaves> = mutableStateOf(DeathSaves())
) {
    val isPlayer: Boolean get() = entityType == "PC"
    val isDefeated: Boolean get() = skipWhenDown.value && stats.value.hp == 0

    /** So going back and forward does not apply effects twice. */
    var beginEffectsRound = 0
    var endEffectsRound = 0

    @OptIn(ExperimentalUuidApi::class)
    val id = Uuid.random()

    @OptIn(ExperimentalComposeUiApi::class, ExperimentalMaterialApi::class, ExperimentalUuidApi::class)
    @Composable
    fun paintListElement(index: Int, isCurrent: Boolean) {
        MaterialTheme {
            var isHovered by remember { mutableStateOf(false) }
            val shadow by animateDpAsState(if(isHovered && !isCurrent) 15.dp else 0.dp, tween(200))
            val backGroundColor = if(isCurrent) lerp(Color.Transparent, Color.hsl(256f, 0.34f, 0.48f), 0.7f) else if(isDefeated) Color.Gray else Color.LightGray
            val animatedBackGroundColor by animateColorAsState(
                targetValue = backGroundColor,
                tween(200)
            )
            val borderStroke = if (isCurrent) BorderStroke(2.dp, lerp(start = Color.Transparent, stop = Color.Magenta, 0.8f)) else null

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(5.dp)
                    .then(if(borderStroke != null) Modifier.border(borderStroke, RoundedCornerShape(10.dp)) else Modifier)
                    .shadow(shadow, shape = RoundedCornerShape(10.dp))
                    .background(animatedBackGroundColor, RoundedCornerShape(10.dp))
                    .padding(5.dp)
                    .onPointerEvent(PointerEventType.Enter) { isHovered = true }
                    .onPointerEvent(PointerEventType.Exit) { isHovered = false }
            ) {
                Row(horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                    Row(
                        Modifier
                            .fillMaxHeight()
                            .background(group.value.color.value, RoundedCornerShape(5.dp))
                    ) {
                        val expanded = remember { mutableStateOf(false) }

                        Column(
                            horizontalAlignment = Alignment.Start
                        ) {
                            ExposedDropdownMenuBox(
                                expanded = expanded.value,
                                onExpandedChange = {
                                    expanded.value = !expanded.value
                                }
                            ) {
                                TextField(
                                    modifier = Modifier.width(55.dp),
                                    readOnly = true,
                                    value = "${group.value.name.value[0]}${if(group.value.name.value.length >= 2) group.value.name.value[1] else ""}",
                                    onValueChange = {},
                                    colors = ExposedDropdownMenuDefaults.textFieldColors()
                                )
                                ExposedDropdownMenu(
                                    modifier = Modifier.width(200.dp),
                                    expanded = expanded.value,
                                    onDismissRequest = {
                                        expanded.value = false
                                    }
                                ) {
                                    dropdownMenuGroupElement(GroupManager.freeGroup.value, expanded)

                                    GroupManager.groups.forEach { selectionOption ->
                                        if(selectionOption.uuid.value != group.value.uuid.value) {
                                            dropdownMenuGroupElement(selectionOption, expanded)
                                        }
                                    }
                                }
                            }
                        }
                    }
                    Text("${index + 1}", modifier = Modifier.width(35.dp), textAlign = TextAlign.Center)
                    IconButton(
                        onClick = { showActionOverlay(this@Fighter) },
                        content = { Icon(imageVector = Icons.Default.GpsFixed, contentDescription = "Aktion") }
                    )
                    var nameState by remember { mutableStateOf(TextFieldValue(name.value)) }
                    textField(nameState, { newName -> nameState = newName; name.value = newName.text }, modifier = Modifier.width(200.dp), focusAllOnSelect = true)
                    var infoState by remember { mutableStateOf(TextFieldValue(extraInfo.value)) }
                    textField(infoState, { newInfo -> infoState = newInfo; extraInfo.value = newInfo.text }, modifier = Modifier.weight(1f), focusAllOnSelect = true)
                    var initiativeState by remember { mutableStateOf(TextFieldValue(initiative.value.toString())) }
                    textFieldInt(initiativeState, { newInit -> initiativeState = newInit; initiative.value = newInit.text.toInt() }, modifier = Modifier.width(60.dp), focusAllOnSelect = true)
                    IconButton(
                        onClick = {
                            FightLog.delete(this@Fighter)
                            Notices.show("${name.value} entfernt", action = FightLog.undoable?.action)
                        },
                        content = { Icon(
                            imageVector = Icons.Default.Delete,
                            contentDescription = "Entfernen"
                        ) },
                        modifier = Modifier.padding(8.dp)
                    )
                }
                combatLine(this@Fighter, isTurnOver = index < GroupManager.currentIndex)
            }
        }
    }

    @Composable
    fun dropdownMenuGroupElement(group: Group, expanded: MutableState<Boolean>) {
        DropdownMenuItem(
            onClick = {
                GroupManager.transferFighter(this@Fighter.group.value, group, this@Fighter)
                expanded.value = false
            }
        ) {
            Row {
                Box(
                    Modifier
                        .fillMaxHeight()
                        .width(15.dp)
                        .background(group.color.value, RoundedCornerShape(4.dp))
                        .padding(vertical = 20.dp)
                )
                Text(modifier = Modifier.padding(5.dp), text = group.name.value)
            }
        }
    }

    /** A fresh creature of the same kind: unhurt and without conditions. */
    fun copy(): Fighter {
        return Fighter(
            mutableStateOf(name.value),
            mutableStateOf(extraInfo.value),
            mutableStateOf(initiative.value),
            mutableStateOf(group.value),
            entity,
            mutableStateOf(stats.value.let { it.copy(hp = it.maxHp ?: it.hp, tempHp = 0) }),
            skipWhenDown = mutableStateOf(skipWhenDown.value),
            entityType = entityType,
            counters = mutableStateOf(counters.value.map { it.copy(value = it.max ?: 0) })
        )
    }

    @OptIn(ExperimentalUuidApi::class)
    override fun toString(): String {
        val name = name.value.replace(SEPARATOR, " ")
        val info = extraInfo.value.replace(SEPARATOR, " ")
        val init = initiative.value.toString()
        val id = id.toString()

        val parts = mutableListOf(id, name, info, init)

        // Only written if used, so lines without them look like in earlier versions
        val combat = combatToText()
        // The 0 was an initiative bonus. It stays, so the values after it keep their place.
        if(entity != null || combat != null) parts += listOf(entity?.toText(entityType).orEmpty(), "0")
        if(combat != null) parts += combat

        return parts.joinToString(SEPARATOR)
    }

    private fun combatToText(): List<String>? {
        val stats = stats.value
        val isTurnOver = GroupManager.fighters.indexOfFirst { it === this } < GroupManager.currentIndex
        // Loading starts again in round 1, so the remaining turns are saved
        val conditions = conditions.value.mapNotNull { condition ->
            val remaining = condition.remaining(isTurnOver)
            if(remaining != null && remaining <= 0) null
            else {
                val effect = condition.effect?.let { ":${effectToText(it)}" }.orEmpty()
                "${URLEncoder.encode(condition.name, Charsets.UTF_8)}:${remaining ?: ""}$effect"
            }
        }
        val hasDeathSaves = deathSaves.value.successes > 0 || deathSaves.value.failures > 0
        if(stats == CombatStats() && conditions.isEmpty() && !skipWhenDown.value && counters.value.isEmpty() && !hasDeathSaves) return null
        val values = listOf(stats.armorClass ?: "", stats.maxHp ?: "", stats.hp ?: "", stats.tempHp, skipWhenDown.value)
        val result = mutableListOf(values.joinToString(","), conditions.joinToString(","))
        if(counters.value.isNotEmpty() || hasDeathSaves) result += countersToText(counters.value)
        if(hasDeathSaves) result += "${deathSaves.value.successes},${deathSaves.value.failures}"
        return result
    }
}

fun deathSavesFromText(text: String?): DeathSaves {
    val parts = text.orEmpty().split(",")
    val successes = parts.getOrNull(0)?.toIntOrNull()?.coerceIn(0, 3) ?: 0
    val failures = parts.getOrNull(1)?.toIntOrNull()?.coerceIn(0, 3) ?: 0
    return DeathSaves(successes, failures)
}

// Encoded, so names of folders cannot contain a separator
private fun EntityRef.toText(type: String?) = listOfNotNull(entityId, projectPath.orEmpty(), type).joinToString(",") { URLEncoder.encode(it, Charsets.UTF_8) }

fun entityRefFromText(text: String): EntityRef? {
    val parts = text.split(",").map { URLDecoder.decode(it, Charsets.UTF_8) }
    return if (parts.size >= 2) EntityRef(parts[0], parts[1].ifEmpty { null }) else null
}

fun entityTypeFromText(text: String): String? = text.split(",").getOrNull(2)?.let { URLDecoder.decode(it, Charsets.UTF_8) }?.ifEmpty { null }

fun statsFromText(text: String?): CombatStats {
    val parts = text.orEmpty().split(",").map { it.toIntOrNull() }
    return CombatStats(parts.getOrNull(0), parts.getOrNull(1), parts.getOrNull(2), parts.getOrNull(3) ?: 0)
}

fun conditionsFromText(text: String?): List<Condition> = text.orEmpty().split(",").filter { ":" in it }.map {
    val parts = it.split(":", limit = 3)
    conditionFor(
        URLDecoder.decode(parts[0], Charsets.UTF_8),
        parts.getOrNull(1)?.toIntOrNull(),
        isTurnOver = false,
        round = 1,
        effect = effectFromText(parts.getOrNull(2))
    )
}
