package de.luca.dnd_fight_manager_kmp

import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.ScrollbarStyle
import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.gestures.rememberScrollableState
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.onClick
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.DropdownMenuItem
import androidx.compose.material.ExperimentalMaterialApi
import androidx.compose.material.ExposedDropdownMenuBox
import androidx.compose.material.OutlinedTextField
import androidx.compose.material.icons.automirrored.filled.ArrowLeft
import androidx.compose.material.icons.automirrored.filled.ArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import de.luca.dnd_fight_manager_kmp.Data.paintLoadOverlay
import kotlin.uuid.ExperimentalUuidApi
import de.luca.dnd_fight_manager_kmp.Data.paintSaveOverlay
import de.luca.dnd_fight_manager_kmp.GroupManager.currentIndex
import de.luca.dnd_fight_manager_kmp.GroupManager.currentListName
import de.luca.dnd_fight_manager_kmp.GroupManager.currentRound
import de.luca.dnd_fight_manager_kmp.hotkeys.KeyBinds
import de.luca.dnd_fight_manager_kmp.hotkeys.KeyBinds.menuFocusRequester
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalUuidApi::class, ExperimentalSharedTransitionApi::class, ExperimentalFoundationApi::class)
@Composable
fun App(title: MutableState<String>, recovery: Recovery? = null) {
    val scope = rememberCoroutineScope()
    MaterialTheme { CompositionLocalProvider(LocalAppScope provides scope) {
        LaunchedEffect(currentListName.value) {
            title.value = "DnD-Fight-Manager-KMP - ${currentListName.value}"
        }

        Box(
            Modifier
                .focusRequester(menuFocusRequester)
                .focusable()
                .onKeyEvent { event -> KeyBinds.onKeyPress(event) }
                .onClick { menuFocusRequester.requestFocus() }
        ) {
            Box(Modifier.background(Color.Gray).fillMaxSize())
            Column(Modifier.fillMaxSize()) {
                topBar()

                fightersList(Modifier.weight(1f))
                LaunchedEffect(KeyBinds.showEntity.value) {
                    if(KeyBinds.showEntity.value) GroupManager.fighters.getOrNull(currentIndex)?.let { scope.launch { dungeonMasterLink.open(it) } }
                }
                LaunchedEffect(FightLog.currentFighter?.id, dungeonMasterLink.isFollowing) {
                    if(dungeonMasterLink.isFollowing) {
                        delay(300)
                        dungeonMasterLink.follow(FightLog.currentFighter)
                    }
                }

                bottomBar()
            }

        }
        LaunchedEffect(Overlay.isActive) { menuFocusRequester.requestFocus() }
        LaunchedEffect(Unit) { SavedConditions.load() }
        LaunchedEffect(Unit) {
            recovery?.offer()
            launch { recovery?.run() }
            FightInbox().run()
        }

        Overlay.activeOverlay.value?.let { overlayContent ->
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.5f))
                        .onClick {}
                )
                overlayContent()
            }
        }
        noticeHost()
    } }
}

@Composable
fun topBar() {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color.Gray),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Group management
        Row(Modifier
            .padding(horizontal = 5.dp)
            .background(Color.DarkGray, RoundedCornerShape(10.dp))
        ) {
            Button(
                onClick = { Overlay.showAddGroupOverlay() },
                content = { Text("+ Gruppe") },
                modifier = Modifier.padding(5.dp)
            )
            LaunchedEffect(KeyBinds.addGroupMenu.value) {
                if(KeyBinds.addGroupMenu.value) {
                    Overlay.showAddGroupOverlay()
                }
            }
            Button(
                onClick = { Overlay.showAllGroupsOverlay() },
                content = { Text("Gruppen") },
                modifier = Modifier.padding(5.dp)
            )
            LaunchedEffect(KeyBinds.groupMenu.value) {
                if(KeyBinds.groupMenu.value) {
                    Overlay.showAllGroupsOverlay()
                }
            }
        }

        // Fighter management
        Row(Modifier
            .padding(horizontal = 5.dp)
            .background(Color.DarkGray, RoundedCornerShape(10.dp))
        ) {
            Button(
                onClick = {
                    val fighter = Fighter(mutableStateOf("Fighter-${GroupManager.fighters.size}"))
                    GroupManager.freeGroup.value.addFighter(fighter)
                    FightLog.joined(fighter)
                },
                content = { Text("+ Kämpfer") },
                modifier = Modifier.padding(5.dp)
            )
            LaunchedEffect(KeyBinds.addFighter.value) {
                if(KeyBinds.addFighter.value) {
                    val fighter = Fighter(mutableStateOf("Fighter-${GroupManager.fighters.size}"))
                    GroupManager.freeGroup.value.addFighter(fighter)
                    FightLog.joined(fighter)
                }
            }
            Button(
                onClick = { GroupManager.sortByInitiative() },
                content = { Text("Sortieren") },
                modifier = Modifier.padding(5.dp)
            )
            LaunchedEffect(KeyBinds.orderFightersList.value) { if(KeyBinds.orderFightersList.value) GroupManager.sortByInitiative() }
        }

        // Data management
        Row(Modifier
            .padding(horizontal = 5.dp)
            .background(Color.DarkGray, RoundedCornerShape(10.dp))
        ) {
            Button(
                onClick = { Overlay.showOverlay({ paintSaveOverlay({ Overlay.closeOverlay() }, currentListName) }) },
                content = { Text("Speichern") },
                modifier = Modifier.padding(5.dp)
            )
            LaunchedEffect(KeyBinds.saveMenu.value) { if(KeyBinds.saveMenu.value) Overlay.showOverlay({ paintSaveOverlay({ Overlay.closeOverlay() }, currentListName) }) }
            Button(
                onClick = { Overlay.showOverlay({ paintLoadOverlay({ Overlay.closeOverlay() }, currentListName) }) },
                content = { Text("Laden") },
                modifier = Modifier.padding(5.dp)
            )
            LaunchedEffect(KeyBinds.loadMenu.value) { if(KeyBinds.loadMenu.value) Overlay.showOverlay({ paintLoadOverlay({ Overlay.closeOverlay() }, currentListName) }) }
        }
    }
}

@OptIn(ExperimentalUuidApi::class)
@Composable
fun fightersList(modifier: Modifier) {
    Box(modifier) {
        Box {
            val listState = rememberLazyListState()

            LaunchedEffect(currentIndex) {
                listState.animateScrollToItem(currentIndex)
            }

            LazyColumn(
                Modifier
                    .fillMaxSize()
                    .background(Color.White, RoundedCornerShape(15.dp))
                    .padding(0.dp, 10.dp, 0.dp, 10.dp),
                state = listState
            ) {
                itemsIndexed(
                    items = GroupManager.fighters,
                    key = { _, fighter: Fighter -> fighter.id }
                ) { index: Int, fighter: Fighter ->
                    Box(Modifier.animateItem()) {
                        GroupManager.fighters[index].paintListElement(index, isCurrent = (index == currentIndex))
                    }
                }
            }
            VerticalScrollbar(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .fillMaxHeight(),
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
}

@Composable
fun bottomBar() {
    Row(Modifier.fillMaxWidth()) {
        Row(
            Modifier.weight(3f).padding(5.dp),
            horizontalArrangement = Arrangement.Start,
            verticalAlignment = Alignment.CenterVertically
        ) {
            extraMenusPopup()
        }

        Row(
            Modifier.weight(5f),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            currentFighterManagement()
        }

        Row(
            Modifier.weight(3f),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically
        ) {
            currentRoundManagement()
        }
    }
}

@OptIn(ExperimentalMaterialApi::class)
@Composable
fun extraMenusPopup() {
    val expanded = remember { mutableStateOf(false) }
    val showCopyFighterPopup = remember { mutableStateOf(false) }
    val showNotepadPopup = remember { mutableStateOf(false) }
    val showTemplatesPopup = remember { mutableStateOf(false) }

    LaunchedEffect(KeyBinds.helpMenu.value) {
        if (KeyBinds.helpMenu.value) {
            Overlay.showHotkeysOverlay()
        }
    }

    if(showCopyFighterPopup.value) copyFighterPopUp(showCopyFighterPopup)
    LaunchedEffect(KeyBinds.copyCurrentFighter.value) {
        if(KeyBinds.copyCurrentFighter.value) {
            GroupManager.fighters.getOrNull(currentIndex)?.let { currentFighter ->
                val copy = currentFighter.copy()
                currentFighter.group.value.addFighter(copy)
                FightLog.joined(copy)
            }
        }
    }
    if(showNotepadPopup.value) notepadPopUp(showNotepadPopup)
    LaunchedEffect(KeyBinds.notepad.value) { if(KeyBinds.notepad.value) showNotepadPopup.value = true }
    if(showTemplatesPopup.value) templatesPopUp(showTemplatesPopup)
    val scope = LocalAppScope.current
    LaunchedEffect(KeyBinds.endFight.value) { if(KeyBinds.endFight.value) showEndFightOverlay(scope) }
    LaunchedEffect(KeyBinds.fightLog.value) { if(KeyBinds.fightLog.value) showFightLogOverlay() }
    LaunchedEffect(KeyBinds.undo.value) { if(KeyBinds.undo.value) undoWithNotice() }
    LaunchedEffect(KeyBinds.action.value) {
        if(KeyBinds.action.value && !Overlay.isActive && GroupManager.fighters.isNotEmpty()) {
            showActionOverlay(FightLog.currentFighter)
        }
    }
    LaunchedEffect(KeyBinds.requestFighters.value) {
        if(KeyBinds.requestFighters.value && !Overlay.isActive) {
            scope.launch { dungeonMasterLink.requestFighters() }
        }
    }
    LaunchedEffect(KeyBinds.waitingList.value) {
        if(KeyBinds.waitingList.value && !Overlay.isActive) {
            showWaitingListOverlay()
        }
    }
    LaunchedEffect(KeyBinds.followInfos.value) {
        if(KeyBinds.followInfos.value && !Overlay.isActive) {
            scope.launch { dungeonMasterLink.toggleFollowing() }
        }
    }
    LaunchedEffect(KeyBinds.templates.value) { if(KeyBinds.templates.value) showTemplatesPopup.value = true }
    LaunchedEffect(KeyBinds.deleteCurrentFighter.value) {
        if(KeyBinds.deleteCurrentFighter.value) {
            GroupManager.fighters.getOrNull(currentIndex)?.let { fighter ->
                FightLog.delete(fighter)
                Notices.show("${fighter.name.value} entfernt", action = FightLog.undoable?.action)
            }
        }
    }

    ExposedDropdownMenuBox(
        expanded = expanded.value,
        onExpandedChange = {
            expanded.value = !expanded.value
        }
    ) {
        Button(content = {Text("Extra Funktionen")}, onClick = {})
        ExposedDropdownMenu(
            modifier = Modifier.width(250.dp),
            expanded = expanded.value,
            onDismissRequest = {
                expanded.value = false
            }
        ) {
            // Fit all entries in the default window without scrolling
            val itemModifier = Modifier.height(40.dp)
            // Help
            DropdownMenuItem(
                modifier = itemModifier,
                onClick = {
                    Overlay.showHotkeysOverlay()
                    expanded.value = false
                }
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier
                            .fillMaxHeight()
                            .width(15.dp)
                            .background(Color.White, RoundedCornerShape(4.dp))
                    )
                    Text(modifier = Modifier.padding(5.dp), text = "Hotkeys")
                }
            }
            // Fight log
            DropdownMenuItem(
                modifier = itemModifier,
                onClick = {
                    showFightLogOverlay()
                    expanded.value = false
                }
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier
                            .fillMaxHeight()
                            .width(15.dp)
                            .background(Color.White, RoundedCornerShape(4.dp))
                    )
                    Text(modifier = Modifier.padding(5.dp), text = "Verlauf und Rundennotiz")
                }
            }
            // End fight
            DropdownMenuItem(
                modifier = itemModifier,
                onClick = {
                    showEndFightOverlay(scope)
                    expanded.value = false
                }
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier
                            .fillMaxHeight()
                            .width(15.dp)
                            .background(Color.White, RoundedCornerShape(4.dp))
                    )
                    Text(modifier = Modifier.padding(5.dp), text = "Kampf beenden")
                }
            }
            // Add fighters from Dungeon Master Manager
            DropdownMenuItem(
                modifier = itemModifier,
                onClick = {
                    expanded.value = false
                    scope.launch { dungeonMasterLink.requestFighters() }
                }
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier
                            .fillMaxHeight()
                            .width(15.dp)
                            .background(Color.White, RoundedCornerShape(4.dp))
                    )
                    Text(modifier = Modifier.padding(5.dp), text = "Kämpfer aus DMM hinzufügen")
                }
            }
            // Waiting list
            DropdownMenuItem(
                modifier = itemModifier,
                onClick = {
                    expanded.value = false
                    showWaitingListOverlay()
                }
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier
                            .fillMaxHeight()
                            .width(15.dp)
                            .background(Color.White, RoundedCornerShape(4.dp))
                    )
                    val label = if (WaitingList.count > 0) "Warteliste (${WaitingList.count})" else "Warteliste"
                    Text(modifier = Modifier.padding(5.dp), text = label)
                }
            }
            // Infos follow the turn
            DropdownMenuItem(
                modifier = itemModifier,
                onClick = {
                    expanded.value = false
                    scope.launch { dungeonMasterLink.toggleFollowing() }
                }
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier
                            .fillMaxHeight()
                            .width(15.dp)
                            .background(Color.White, RoundedCornerShape(4.dp))
                    )
                    Text(
                        modifier = Modifier.padding(5.dp),
                        text = if (dungeonMasterLink.isFollowing) "Infos folgen dem Zug ✓" else "Infos folgen dem Zug"
                    )
                }
            }
            // Copy Fighter
            DropdownMenuItem(
                modifier = itemModifier,
                onClick = {
                    showCopyFighterPopup.value = true
                    expanded.value = false
                }
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier
                            .fillMaxHeight()
                            .width(15.dp)
                            .background(Color.White, RoundedCornerShape(4.dp))
                    )
                    Text(modifier = Modifier.padding(5.dp), text = "Kämpfer kopieren")
                }
            }
            // Notepad
            DropdownMenuItem(
                modifier = itemModifier,
                onClick = {
                    showNotepadPopup.value = true
                    expanded.value = false
                }
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier
                            .fillMaxHeight()
                            .width(15.dp)
                            .background(Color.White, RoundedCornerShape(4.dp))
                    )
                    Text(modifier = Modifier.padding(5.dp), text = "Notizen öffnen")
                }
            }
            // Templates
            DropdownMenuItem(
                modifier = itemModifier,
                onClick = {
                    showTemplatesPopup.value = true
                    expanded.value = false
                }
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier
                            .fillMaxHeight()
                            .width(15.dp)
                            .background(Color.White, RoundedCornerShape(4.dp))
                    )
                    Text(modifier = Modifier.padding(5.dp), text = "Templates verwalten")
                }
            }
            // Clear all
            DropdownMenuItem(
                modifier = itemModifier,
                onClick = {
                    expanded.value = false
                    Overlay.showDeleteEverythingOverlay()
                }
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier
                            .fillMaxHeight()
                            .width(15.dp)
                            .background(Color.White, RoundedCornerShape(4.dp))
                    )
                    Text(modifier = Modifier.padding(5.dp), text = "Kämpfer- und Gruppenliste leeren")
                }
            }
        }
    }
}

@Composable
fun copyFighterPopUp(showFighterPopup: MutableState<Boolean>) {
    Popup(
        onDismissRequest = { showFighterPopup.value = false },
        alignment = Alignment.Center
    ) {
        Column(
            Modifier
                .size(300.dp, 400.dp)
                .shadow(5.dp, RoundedCornerShape(10.dp))
                .background(Color.White, RoundedCornerShape(10.dp))
                .padding(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Kämpfer kopieren", Modifier.padding(bottom = 10.dp))
                Box(Modifier.weight(1f))
                openAsWindowIconButton({
                    showFighterPopup.value = false

                    WindowManager.openNewWindow(
                        onCloseRequest = {
                            showFighterPopup.value = true
                        },
                        content = {
                            Column(Modifier.padding(start = 10.dp)) {
                                copyFighterContent()
                            }
                        },
                        title = mutableStateOf("Templates")
                    )
                })
                IconButton(
                    onClick = { showFighterPopup.value = false },
                    content = {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Schließen"
                        )
                    },
                    modifier = Modifier.padding(5.dp)
                )
            }

            copyFighterContent()
        }
    }
}

@Composable
fun ColumnScope.copyFighterContent() {
    if (GroupManager.fighters.isEmpty()) {
        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.Center
        ) {
            Text("Keine Kämpfer gefunden", color = Color.Gray)
        }
    } else {
        LazyColumn(Modifier.weight(1f)) {
            items(GroupManager.fighters) { fighter: Fighter ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(fighter.name.value)
                    IconButton(
                        onClick = {
                            val copy = fighter.copy()
                            fighter.group.value.addFighter(copy)
                            FightLog.joined(copy)
                        },
                        content = {
                            Icon(
                                imageVector = Icons.Default.ContentCopy,
                                contentDescription = "Kopieren"
                            )
                        },
                        modifier = Modifier.padding(8.dp)
                    )
                }
            }
        }
    }
    Spacer(modifier = Modifier.height(8.dp))
}

@Composable
fun notepadPopUp(showNotepadPopup: MutableState<Boolean>) {
    var height by remember { mutableStateOf(500.dp) }
    var width by remember { mutableStateOf(500.dp) }

    Popup(
        onDismissRequest = { showNotepadPopup.value = false },
        alignment = Alignment.Center,
        properties = PopupProperties(focusable = true)
    ) {
        Column(
            Modifier
                .size(width, height)
                .shadow(5.dp)
                .background(Color.White, RoundedCornerShape(10.dp))
                .padding(10.dp)
        ) {
            Row(
                Modifier.padding(bottom = 10.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Notizen")
                Box(Modifier.weight(1f))
                openAsWindowIconButton({
                    showNotepadPopup.value = false

                    WindowManager.openNewWindow(
                        onCloseRequest = {
                            showNotepadPopup.value = true
                        },
                        content = {
                            notepadContent()
                        },
                        title = mutableStateOf("Notepad")
                    )
                })
                IconButton(
                    onClick = { showNotepadPopup.value = false },
                    content = {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Schließen"
                        )
                    },
                    modifier = Modifier.padding(5.dp)
                )
            }

            notepadContent()
        }
    }
}

internal fun markEvents(text: AnnotatedString, currentRound: Int): AnnotatedString = buildAnnotatedString {
    append(text)
    val raw = text.text
    var start = 0
    while (start <= raw.length) {
        val nl = raw.indexOf('\n', start)
        val end = if (nl < 0) raw.length else nl
        val lineEnd = if (end > start && raw[end - 1] == '\r') end - 1 else end
        val event = eventIn(raw.substring(start, lineEnd))
        if (event != null) {
            val upcoming = event.first > currentRound
            addStyle(
                SpanStyle(
                    background = if (upcoming) Color(0xFFD1C4E9) else Color(0xFFE0E0E0),
                    color = if (upcoming) Color.Black else Color.DarkGray
                ),
                start,
                lineEnd
            )
        }
        if (nl < 0) break
        start = nl + 1
    }
}

@Composable
private fun notepadContent() {
    val round = currentRound
    val eventHighlighting = remember(round) {
        VisualTransformation { text ->
            TransformedText(markEvents(text, round), OffsetMapping.Identity)
        }
    }
    Column(Modifier.fillMaxSize()) {
        OutlinedTextField(
            value = GroupManager.notepad,
            onValueChange = { text ->
                GroupManager.notepad = text
            },
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .onPreviewKeyEvent { event ->
                    if (event.type == KeyEventType.KeyDown) {
                        when (event.key) {
                            Key.Escape -> {
                                menuFocusRequester.requestFocus()
                                true
                            }
                            else -> false
                        }
                    } else {
                        false
                    }
                },
            singleLine = false,
            visualTransformation = eventHighlighting
        )
        Text(
            "Tipp: Eine Zeile \"Runde 5: ...\" erinnert dich in dieser Runde.",
            color = Color.Gray,
            modifier = Modifier.padding(top = 6.dp)
        )
    }
}

@Composable
fun templatesPopUp(showTemplatesPopup: MutableState<Boolean>) {
    val templates = remember { Data.loadTemplates().toMutableStateList() }
    val popupState = remember { mutableStateOf(0) } // 0 = managen, 1 = addTemplate
    var width by remember { mutableStateOf(300.dp) }
    var height by remember { mutableStateOf(400.dp) }

    Popup(
        onDismissRequest = { showTemplatesPopup.value = false },
        alignment = Alignment.Center
    ) {
        Column(
            Modifier
                .size(width, height)
                .shadow(5.dp)
                .background(Color.White, RoundedCornerShape(10.dp))
                .padding(10.dp)
        ) {
            Row(
                horizontalArrangement = Arrangement.Start,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Templates", Modifier.padding(bottom = 8.dp))
                Box(Modifier.weight(1f))
                openAsWindowIconButton({
                    showTemplatesPopup.value = false

                    WindowManager.openNewWindow(
                        onCloseRequest = {
                            showTemplatesPopup.value = true
                        },
                        content = {
                            Column(Modifier.padding(start = 10.dp)) {
                                templatesPopupContent(popupState, templates)
                            }
                        },
                        title = mutableStateOf("Templates")
                    )
                })
                IconButton(
                    onClick = { showTemplatesPopup.value = false },
                    content = {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Schließen"
                        )
                    },
                    modifier = Modifier.padding(8.dp)
                )
            }
            templatesPopupContent(popupState, templates)
        }
    }
}

@Composable
private fun ColumnScope.templatesPopupContent(
    popupState: MutableState<Int>,
    templates: SnapshotStateList<Fighter>,
) {
    when (popupState.value) {
        0 -> {
            LazyColumn(Modifier.weight(1f)) {
                items(templates) { fighter: Fighter ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.Start,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(fighter.name.value)
                        Box(Modifier.weight(1f))
                        IconButton(
                            onClick = {
                                val copy = fighter.copy()
                                GroupManager.freeGroup.value.addFighter(copy)
                                FightLog.joined(copy)
                            },
                            content = { Icon(
                                imageVector = Icons.Default.Add,
                                contentDescription = "Nutzen"
                            ) },
                            modifier = Modifier.padding(5.dp)
                        )
                        IconButton(
                            onClick = {
                                templates.remove(fighter)
                                Data.saveTemplates(templates)
                            },
                            content = { Icon(
                                imageVector = Icons.Default.Delete,
                                contentDescription = "Löschen"
                            ) },
                            modifier = Modifier.padding(5.dp)
                        )
                    }
                }
            }
        }
        1 -> {
            if(GroupManager.fighters.isEmpty()) {
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    Text("Keine Kämpfer gefunden", color = Color.Gray)
                }
            }
            else {
                LazyColumn(Modifier.weight(1f)) {
                    items(GroupManager.fighters) { fighter: Fighter ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.Start,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(fighter.name.value)
                            Box(Modifier.weight(1f))
                            IconButton(
                                onClick = {
                                    templates.add(fighter)
                                    Data.saveTemplates(templates)
                                    popupState.value = 0
                                },
                                content = { Icon(
                                    imageVector = Icons.Default.Add,
                                    contentDescription = "Hinzufügen"
                                ) },
                                modifier = Modifier.padding(5.dp)
                            )
                        }
                    }
                }
            }
        }
    }

    Spacer(modifier = Modifier.height(8.dp))
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Center,
    ) {
        when (popupState.value) {
            0 -> {
                Button(
                    onClick = { popupState.value = 1 },
                    content = { Text("Neues Template hinzufügen") }
                )
            }
            1 -> {
                Button(
                    onClick = { popupState.value = 0 },
                    content = { Icon(Icons.AutoMirrored.Default.ArrowLeft, "Zurück") }
                )
            }
        }
    }
}

@Composable
fun currentFighterManagement() {
    // One Index back
    LaunchedEffect(KeyBinds.lastFighter.value) {
        if(KeyBinds.lastFighter.value && GroupManager.fighters.isNotEmpty()) {
            GroupManager.previousTurn()
        }
    }
    Button(
        onClick = {
            GroupManager.previousTurn()
        },
        content = { Icon(
            imageVector = Icons.AutoMirrored.Default.ArrowLeft,
            contentDescription = "One index back"
        ) },
        modifier = Modifier.padding(5.dp)
    )

    // Info
    if(GroupManager.fighters.getOrNull(currentIndex) != null) {
        Text(
            (currentIndex + 1).toString(),
            Modifier.padding(5.dp, 0.dp),
            fontStyle = FontStyle.Italic,
        )
    }
    Text(
        if (GroupManager.fighters.getOrNull(currentIndex) == null) "Liste ist leer" else GroupManager.fighters[currentIndex].name.value,
        Modifier.padding(5.dp, 0.dp)
    )

    // One Index forth
    LaunchedEffect(KeyBinds.nextFighter.value) {
        if(KeyBinds.nextFighter.value && GroupManager.fighters.isNotEmpty()) {
            advanceTurn()
        }
    }
    Button(
        onClick = {
            advanceTurn()
        },
        content = { Icon(
            imageVector = Icons.AutoMirrored.Default.ArrowRight,
            contentDescription = "One index forth"
        ) },
        modifier = Modifier.padding(5.dp)
    )
}

@Composable
fun currentRoundManagement() {
    Text("Runden")
    IconButton(
        onClick = { if(currentRound > 1) currentRound-- },
        content = { Icon(
            imageVector = Icons.AutoMirrored.Filled.ArrowLeft,
            contentDescription = "Zurück"
        ) },
        modifier = Modifier.padding(5.dp)
    )
    Text(currentRound.toString())
    IconButton(
        onClick = {
            currentRound++
            showRoundEvents(currentRound)
        },
        content = { Icon(
            imageVector = Icons.AutoMirrored.Filled.ArrowRight,
            contentDescription = "Vorwärts"
        ) },
        modifier = Modifier.padding(5.dp)
    )
}