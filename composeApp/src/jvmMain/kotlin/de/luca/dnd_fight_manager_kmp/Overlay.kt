package de.luca.dnd_fight_manager_kmp

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.automirrored.filled.KeyboardReturn
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import de.luca.dnd_fight_manager_kmp.hotkeys.KeyBinds
import de.luca.dnd_fight_manager_kmp.hotkeys.KeyBinds.menuFocusRequester
import kotlin.uuid.ExperimentalUuidApi

object Overlay {
    val activeOverlay = mutableStateOf<(@Composable () -> Unit)?>(null)
    val isActive: Boolean get() = activeOverlay.value != null

    fun showOverlay(content: @Composable () -> Unit) {
        activeOverlay.value = content
    }

    fun closeOverlay() { activeOverlay.value = null }

    @OptIn(ExperimentalUuidApi::class)
    fun showAddGroupOverlay() {
        showOverlay({
            Box(
                Modifier
                    .size(500.dp)
                    .background(Color.White, RoundedCornerShape(10.dp))
                    .padding(20.dp)
                    .focusRequester(menuFocusRequester)
                    .focusable()
                    .onKeyEvent { event -> KeyBinds.onKeyPress(event) }
            ) {
                Column {
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Neue Gruppe hinzufügen")
                        Box(Modifier.weight(1f))
                        IconButton(
                            onClick = { closeOverlay() },
                            content = {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Schließen"
                                )
                            }
                        )
                    }

                    var nameState by remember { mutableStateOf(TextFieldValue("")) }
                    val color = remember { mutableStateOf(Color.random()) }
                    val showPopup = remember { mutableStateOf(false) }

                    textField(nameState, { newName -> nameState = newName },"Name", Modifier.fillMaxWidth(),
                        {
                            GroupManager.add(Group(name = mutableStateOf(nameState.text), color = color))
                            closeOverlay()
                        }
                    )

                    colorElement(color, showPopup)
                    Box(Modifier.weight(1f))
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Button(
                            onClick = {
                                GroupManager.add(Group(name = mutableStateOf(nameState.text), color = color))
                                closeOverlay()
                            },
                            content = {
                                Text("Hinzufügen")
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.KeyboardReturn,
                                    contentDescription = "Enter"
                                )
                            },
                            modifier = Modifier.padding(5.dp)
                        )
                    }
                }
            }
            LaunchedEffect(Unit) { menuFocusRequester.requestFocus() }
            LaunchedEffect(KeyBinds.closeMenu.value) { if(KeyBinds.closeMenu.value) closeOverlay() }
        })
    }

    @OptIn(ExperimentalComposeUiApi::class)
    fun showAllGroupsOverlay() {
        showOverlay({
            MaterialTheme {
                Box(
                    Modifier
                        .size(500.dp)
                        .background(Color.White, RoundedCornerShape(10.dp))
                        .padding(20.dp)
                        .focusRequester(menuFocusRequester)
                        .focusable()
                        .onKeyEvent { event -> KeyBinds.onKeyPress(event) }
                ) {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Alle Gruppen")
                            Box(Modifier.weight(1f))
                            IconButton(
                                onClick = { closeOverlay() },
                                content = {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "Schließen"
                                    )
                                }
                            )
                        }
                        if(GroupManager.groups.isEmpty()) {
                            Box(
                                Modifier
                                    .weight(1f)
                                    .fillMaxWidth(),
                                contentAlignment = Alignment.Center
                            ) {
                                Text("Keine Gruppen gefunden", color = Color.Gray)
                            }
                        }
                        else {
                            LazyColumn(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(vertical = 10.dp)
                                    .background(Color(0xFFEEEEEE), RoundedCornerShape(5.dp))
                            ) {
                                items(GroupManager.groups) { group ->
                                    var isHovered by remember { mutableStateOf(false) }
                                    val shadow by animateDpAsState(if(isHovered) 5.dp else 0.dp, tween(200))

                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(70.dp)
                                            .padding(5.dp)
                                            .shadow(shadow, shape = RoundedCornerShape(10.dp))
                                            .background(Color.LightGray, RoundedCornerShape(10.dp))
                                            .padding(5.dp)
                                            .onPointerEvent(PointerEventType.Enter) { isHovered = true }
                                            .onPointerEvent(PointerEventType.Exit) { isHovered = false },
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            Modifier
                                                .padding(horizontal = 10.dp)
                                                .size(20.dp)
                                                .background(group.color.value, RoundedCornerShape(5.dp))
                                        )
                                        Text(group.name.value, modifier = Modifier.weight(1f))
                                        Text("(${group.fighters.value.size})")

                                        val showEditGroupPopup = remember { mutableStateOf(false) }
                                        IconButton(
                                            onClick = { showEditGroupPopup.value = true },
                                            content = { Icon(
                                                imageVector = Icons.Default.Edit,
                                                contentDescription = "Editieren"
                                            ) },
                                            modifier = Modifier.padding(5.dp)
                                        )
                                        if(showEditGroupPopup.value) editGroupPopup(showEditGroupPopup, group)

                                        val showDeletePopup = remember { mutableStateOf(false) }
                                        IconButton(
                                            onClick = {
                                                if(!group.fighters.value.isEmpty()) showDeletePopup.value = true
                                                else {
                                                    GroupManager.deleteGroupWithAllFighters(group)
                                                }
                                            },
                                            content = {
                                                Icon(
                                                    imageVector = Icons.Default.Delete,
                                                    contentDescription = "Löschen"
                                                )
                                            },
                                            modifier = Modifier.padding(5.dp)
                                        )

                                        if(showDeletePopup.value) deleteGroupPopup(showDeletePopup, group)
                                    }
                                }
                            }
                        }
                    }
                }
                LaunchedEffect(Unit) { menuFocusRequester.requestFocus() }
                LaunchedEffect(KeyBinds.closeMenu.value) { if(KeyBinds.closeMenu.value) closeOverlay() }
            }
        })
    }

    @Composable
    fun editGroupPopup(showEditGroupPopup: MutableState<Boolean>, group: Group) {
        Popup(
            onDismissRequest = { showEditGroupPopup.value = false },
            alignment = Alignment.Center,
            properties = PopupProperties(focusable = true)
        ) {
            Column(
                Modifier
                    .shadow(5.dp, shape = RoundedCornerShape(10.dp))
                    .width(350.dp)
                    .background(Color.White, RoundedCornerShape(10.dp))
                    .padding(5.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(group.name.value, modifier = Modifier.padding(5.dp))
                    Box(Modifier.weight(1f))
                    IconButton(
                        onClick = { showEditGroupPopup.value = false },
                        content = {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Schließen"
                            )
                        },
                        modifier = Modifier.padding(5.dp)
                    )
                }

                Row {
                    var nameState by remember { mutableStateOf(TextFieldValue(group.name.value)) }
                    textField(nameState, { newName -> nameState = newName }, "Name", Modifier.width(280.dp), { group.name.value = nameState.text })
                    IconButton(
                        onClick = { group.name.value = nameState.text },
                        content = {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = "Übernehmen"
                            )
                        },
                        modifier = Modifier.padding(8.dp)
                    )
                }

                colorElement(group.color)
            }
        }
    }

    @Composable
    fun deleteGroupPopup(showDeletePopup: MutableState<Boolean>, group: Group) {
        Popup(
            onDismissRequest = { showDeletePopup.value = false }
        ) {
            Column(
                Modifier
                    .shadow(10.dp)
                    .background(Color.White, RoundedCornerShape(10.dp))
                    .padding(5.dp)
            ) {
                Text("Auch alle Mitglieder der Gruppe entfernen?")
                Text("(Wenn nicht sind sie einfach keiner Gruppe mehr zugeordnet)")
                Row {
                    Button(
                        onClick = {
                            val count = group.fighters.value.size
                            FightLog.asOneAction {
                                group.fighters.value.forEach(FightLog::delete)
                            }
                            GroupManager.deleteGroupWithAllFighters(group)
                            Notices.show("${group.name.value} entfernt: $count Kämpfer", action = FightLog.undoable?.action)
                            showDeletePopup.value = false
                        },
                        content = { Text("Ja") },
                        modifier = Modifier.padding(5.dp)
                    )
                    Button(
                        onClick = {
                            GroupManager.deleteGroupWithoutFighters(group)
                            showDeletePopup.value = false
                        },
                        content = { Text("Nein") },
                        modifier = Modifier.padding(5.dp)
                    )
                }
            }
        }
    }

    fun showDeleteEverythingOverlay() {
        showOverlay({
            Box(
                Modifier
                    .size(400.dp, 200.dp)
                    .background(Color.White, RoundedCornerShape(10.dp))
                    .padding(20.dp)
                    .focusRequester(menuFocusRequester)
                    .focusable()
                    .onKeyEvent { event ->
                        if (event.type == KeyEventType.KeyDown &&
                            (event.key == Key.Enter || event.key == Key.NumPadEnter)) {
                            GroupManager.deleteEverything()
                            FightLog.clear()
                            closeOverlay()
                            true
                        } else {
                            KeyBinds.onKeyPress(event)
                        }
                    }
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Wirklich alles löschen?")
                    Text("(Kämpfer, Gruppen und Warteliste)", modifier = Modifier.padding(bottom = 20.dp))
                    Row {
                        Button(
                            onClick = {
                                GroupManager.deleteEverything()
                                FightLog.clear()
                                closeOverlay()
                            },
                            modifier = Modifier.padding(5.dp),
                            content = {
                                Text("Ja")
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.KeyboardReturn,
                                    contentDescription = "Enter"
                                )
                            }
                        )
                        Button(
                            onClick = { closeOverlay() },
                            modifier = Modifier.padding(5.dp)
                        ) {
                            Text("Abbrechen (Esc)")
                        }
                    }
                }
            }
            LaunchedEffect(Unit) { menuFocusRequester.requestFocus() }
            LaunchedEffect(KeyBinds.closeMenu.value) { if(KeyBinds.closeMenu.value) closeOverlay() }
        })
    }

    fun showReplaceFightOverlay(fightName: String, onReplace: () -> Unit, onCancel: () -> Unit) {
        // Enter does nothing here, because this can appear while typing
        showQuestionOverlay("Neuer Kampf aus dem Dungeon Master Manager: $fightName", "Der aktuelle Kampf und die Notizen werden ersetzt", onCancel) {
            Button(
                onClick = {
                    closeOverlay()
                    onReplace()
                },
                modifier = Modifier.padding(5.dp),
                content = { Text("Ersetzen") }
            )
            Button(
                onClick = {
                    closeOverlay()
                    onCancel()
                },
                modifier = Modifier.padding(5.dp),
                content = { Text("Abbrechen (Esc)") }
            )
        }
    }

    fun showMessageOverlay(title: String, text: String) {
        showQuestionOverlay(title, text, {}) {
            Button(
                onClick = { closeOverlay() },
                modifier = Modifier.padding(5.dp),
                content = { Text("Schließen (Esc)") }
            )
        }
    }

    fun showRecoveryOverlay(name: String, round: Int, onRestore: () -> Unit, onDiscard: () -> Unit) {
        showQuestionOverlay("Der letzte Kampf ist noch da", "$name, Runde $round", {}) {
            Button(
                onClick = {
                    closeOverlay()
                    onRestore()
                },
                modifier = Modifier.padding(5.dp),
                content = { Text("Wiederherstellen") }
            )
            Button(
                onClick = {
                    closeOverlay()
                    onDiscard()
                },
                modifier = Modifier.padding(5.dp),
                content = { Text("Verwerfen") }
            )
            Button(
                onClick = { closeOverlay() },
                modifier = Modifier.padding(5.dp),
                content = { Text("Später (Esc)") }
            )
        }
    }

    fun showContinueFightOverlay(title: String, text: String, onContinue: () -> Unit, onFromStart: () -> Unit) {
        showQuestionOverlay(title, text, {}) {
            Button(
                onClick = {
                    closeOverlay()
                    onContinue()
                },
                modifier = Modifier.padding(5.dp),
                content = { Text("Fortsetzen") }
            )
            Button(
                onClick = {
                    closeOverlay()
                    onFromStart()
                },
                modifier = Modifier.padding(5.dp),
                content = { Text("Von vorn") }
            )
            Button(
                onClick = { closeOverlay() },
                modifier = Modifier.padding(5.dp),
                content = { Text("Abbrechen (Esc)") }
            )
        }
    }

    private fun showQuestionOverlay(title: String, text: String, onEscape: () -> Unit, buttons: @Composable () -> Unit) {
        showOverlay({
            Box(
                Modifier
                    .size(500.dp, 200.dp)
                    .background(Color.White, RoundedCornerShape(10.dp))
                    .padding(20.dp)
                    .focusRequester(menuFocusRequester)
                    .focusable()
                    .onKeyEvent { event -> KeyBinds.onKeyPress(event) }
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(title, maxLines = 3, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
                    Text(text, modifier = Modifier.padding(vertical = 15.dp), textAlign = TextAlign.Center)
                    Row { buttons() }
                }
            }
            LaunchedEffect(Unit) { menuFocusRequester.requestFocus() }
            LaunchedEffect(KeyBinds.closeMenu.value) {
                if(KeyBinds.closeMenu.value) {
                    closeOverlay()
                    onEscape()
                }
            }
        })
    }

    fun showHotkeysOverlay() {
        showOverlay({
            Box(
                Modifier
                    .size(500.dp, 600.dp)
                    .background(Color.White, RoundedCornerShape(10.dp))
                    .padding(20.dp)
                    .focusRequester(menuFocusRequester)
                    .focusable()
                    .onKeyEvent { event -> KeyBinds.onKeyPress(event) }
            ) {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Hotkeys", style = MaterialTheme.typography.headlineMedium)
                        Box(Modifier.weight(1f))
                        IconButton(onClick = { closeOverlay() }) {
                            Icon(Icons.Default.Close, "Schließen")
                        }
                    }

                    val hotkeys = listOf(
                        "Alt + H" to "Diese Hilfe öffnen",
                        "Alt + G" to "Gruppenliste öffnen",
                        "Alt + Shift + G" to "Neue Gruppe hinzufügen",
                        "Alt + F" to "Neuen Kämpfer hinzufügen",
                        "Alt + O" to "Kämpfer nach Initiative sortieren",
                        "Alt + E" to "Infos zum aktuellen Kämpfer (Dungeon Master Manager)",
                        "Alt + K" to "Kampf beenden, Ergebnis an den Dungeon Master Manager",
                        "Alt + D" to "Kämpfer aus DMM hinzufügen",
                        "Alt + W" to "Warteliste öffnen",
                        "Alt + I" to "Infos folgen dem Zug",
                        "Alt + R" to "Verlauf und Rundennotiz",
                        "Alt + Z" to "Letzte Änderung rückgängig machen",
                        "Alt + A" to "Schaden oder Zustand für mehrere",
                        "Alt + S" to "Speichern Menü",
                        "Alt + L" to "Laden Menü",
                        "Alt + N" to "Notizen öffnen",
                        "Alt + T" to "Templates verwalten",
                        "Alt + C" to "Aktuellen Kämpfer kopieren",
                        "Alt + Backspace / Delete" to "Aktuellen Kämpfer löschen",
                        "Alt + Shift + Backspace / Delete" to "ALLES löschen (Bestätigung)",
                        "Pfeil Links / Oben" to "Vorheriger Kämpfer",
                        "Pfeil Rechts / Unten" to "Nächster Kämpfer",
                        "Enter / Shift + Enter im Feld \"Zahl\"" to "Schaden / Heilen",
                        "Esc" to "Menü / Popup schließen"
                    )

                    LazyColumn(
                        Modifier
                            .weight(1f)
                            .padding(top = 10.dp)
                    ) {
                        items(hotkeys) { (key, description) ->
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(description, Modifier.weight(1f))
                                Text(
                                    key,
                                    color = Color.DarkGray,
                                    modifier = Modifier
                                        .background(Color.LightGray, RoundedCornerShape(4.dp))
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                }
            }
            LaunchedEffect(Unit) { menuFocusRequester.requestFocus() }
            LaunchedEffect(KeyBinds.closeMenu.value) { if(KeyBinds.closeMenu.value) closeOverlay() }
        })
    }
}