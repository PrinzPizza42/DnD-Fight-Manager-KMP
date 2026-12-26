package de.luca.dnd_fight_manager_kmp

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.onClick
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import java.nio.file.Paths
import kotlin.io.path.exists
import kotlin.uuid.ExperimentalUuidApi
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardReturn
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.colorspace.ColorSpaces
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.text.input.TextFieldValue
import de.luca.dnd_exchange.FightEvent
import de.luca.dnd_exchange.FightEventKind
import de.luca.dnd_exchange.WindowKind
import de.luca.dnd_fight_manager_kmp.Overlay.closeOverlay
import de.luca.dnd_fight_manager_kmp.hotkeys.KeyBinds
import kotlinx.coroutines.launch
import java.io.IOException
import java.io.PrintWriter
import java.io.StringWriter
import java.net.URLDecoder
import java.net.URLEncoder
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption

internal fun writeAtomically(file: Path, text: String) {
    val parent = file.parent
    if (parent != null) Files.createDirectories(parent)
    val temp = Files.createTempFile(parent, file.fileName.toString(), ".tmp")
    try {
        Files.writeString(temp, text, Charsets.UTF_8)
        try {
            Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
        } catch (_: AtomicMoveNotSupportedException) {
            Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING)
        }
    } catch (e: Throwable) {
        runCatching { Files.deleteIfExists(temp) }
        throw e
    }
}

object Data {
    private val userHome = System.getProperty("user.home")
    private val folder = Paths.get(userHome).resolve("DnD-Fight-Manager-KMP")
    internal val globalSettingsFolder = folder.resolve("global_settings")
    private const val templateFileName = "templates.txt"

    const val SEPARATOR = ";;"
    private const val GROUP_START = "{{"
    private const val GROUP_END = "}}"
    private const val COLOR_SEPARATOR = ","
    private const val notepadSTART = "Notepad:"
    private const val LOG_START = "Log:"
    private const val LOG_ENTRY_PREFIX = "L,"
    private const val WAITING_ENTRY_PREFIX = "W,"

    @OptIn(ExperimentalFoundationApi::class)
    @Composable
    fun paintSaveOverlay(onClose: () -> Unit, currentListName: MutableState<String>) {
        val menuFocusRequester = remember { FocusRequester() }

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
                Row(horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                    BasicTextField(
                        value = "Speicherort: $folder",
                        onValueChange = {},
                        readOnly = true
                    )
                    Box(Modifier.weight(1f))
                    IconButton(
                        onClick = { onClose() },
                        content = {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Schließen"
                            )
                        }
                    )
                }

                var fileNameState by remember { mutableStateOf(TextFieldValue(currentListName.value)) }
                fun confirmSave() {
                    if (save(fileNameState.text)) {
                        currentListName.value = fileNameState.text
                        onClose()
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                textField(
                    fileNameState,
                    { newText -> fileNameState = newText },
                    "Dateiname (ohne .txt)",
                    Modifier.fillMaxWidth(),
                    ::confirmSave
                )

                Box(Modifier.weight(1f))
                Row(modifier = Modifier.padding(top = 10.dp).fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                    Button(
                        onClick = ::confirmSave,
                        content = {
                            Text("Speichern")
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardReturn,
                                contentDescription = "Enter"
                            ) },
                        modifier = Modifier.padding(5.dp)
                    )
                }
            }
        }
        LaunchedEffect(Unit) { menuFocusRequester.requestFocus() }
        LaunchedEffect(KeyBinds.closeMenu.value) { if(KeyBinds.closeMenu.value) closeOverlay() }
    }

    @OptIn(ExperimentalFoundationApi::class, ExperimentalComposeUiApi::class)
    @Composable
    fun paintLoadOverlay(
        onClose: () -> Unit,
        currentListName: MutableState<String>
    ) {
        val fileList = remember { getAvailableFiles().toMutableStateList() }
        val menuFocusRequester = remember { FocusRequester() }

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
                Row(horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                    BasicTextField(
                        value = "Lade Datei aus: $folder",
                        onValueChange = {},
                        readOnly = true
                    )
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

                if (fileList.isEmpty()) {
                    Box(
                        Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("Keine Dateien gefunden.", color = Color.Gray)
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .weight(1f)
                            .padding(vertical = 10.dp)
                            .background(Color(0xFFEEEEEE), RoundedCornerShape(5.dp))
                    ) {
                        items(fileList) { fileName ->
                            var isHovered by remember { mutableStateOf(false) }
                            val shadow by animateDpAsState(if(isHovered) 5.dp else 0.dp, tween(200))

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(70.dp)
                                    .clickable {
                                        val lines = readSavedLines(fileName)
                                        val turn = readTurn(lines)
                                        val name = fileName.removeSuffix(".txt")
                                        if (turn != null && (turn.round > 1 || turn.index > 0)) {
                                            val order = readOrder(lines)
                                            val fighterName = fighterNameAtTurn(lines, turn, order)
                                            val detail = if (fighterName != null) {
                                                "Gespeichert in Runde ${turn.round}, $fighterName ist am Zug"
                                            } else {
                                                "Gespeichert in Runde ${turn.round}"
                                            }
                                            Overlay.showContinueFightOverlay(
                                                title = name,
                                                text = detail,
                                                onContinue = { restoreFromLines(lines, fallbackName = name, fromStart = false) },
                                                onFromStart = { restoreFromLines(lines, fallbackName = name, fromStart = true) }
                                            )
                                        } else {
                                            restoreFromLines(lines, fallbackName = name, fromStart = false)
                                            onClose()
                                        }
                                    }
                                    .padding(5.dp)
                                    .shadow(shadow, shape = RoundedCornerShape(10.dp))
                                    .background(Color.LightGray, RoundedCornerShape(10.dp))
                                    .padding(5.dp)
                                    .onPointerEvent(PointerEventType.Enter) { isHovered = true }
                                    .onPointerEvent(PointerEventType.Exit) { isHovered = false },
                                Arrangement.Center,
                                Alignment.CenterVertically
                            ) {
                                Icon(imageVector = Icons.Default.FileOpen, contentDescription = "File", Modifier.padding(horizontal = 10.dp))
                                Text(fileName)
                                Box(Modifier.weight(1f))
                                IconButton(
                                    onClick = {
                                        removeFile(fileName)
                                        fileList.remove(fileName)
                                    },
                                    content = { Icon(
                                        imageVector = Icons.Default.Delete,
                                        contentDescription = "Löschen"
                                    ) },
                                    modifier = Modifier.padding(8.dp)
                                )
                            }
                        }
                    }
                }

                val scope = LocalAppScope.current
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    horizontalArrangement = Arrangement.Center
                ) {
                    Button(
                        onClick = {
                            onClose()
                            scope.launch { dungeonMasterLink.requestFighters(WindowKind.PREPARED_FIGHTS) }
                        }
                    ) {
                        Text("Vorbereitete Kämpfe aus dem Dungeon Master Manager", color = Color.White)
                    }
                }
            }
        }
        LaunchedEffect(Unit) { menuFocusRequester.requestFocus() }
        LaunchedEffect(KeyBinds.closeMenu.value) { if(KeyBinds.closeMenu.value) closeOverlay() }
    }

    private fun removeFile(filename: String) {
        val file = folder.resolve("$filename.txt").toFile()
        if(file.exists()) file.delete()
        println("Removed $filename")
    }

    private fun getAvailableFiles(): List<String> {
        secureFolders()
        val files = folder.toFile().listFiles()
        return files
            ?.filter { it.isFile && it.name.endsWith(".txt") }
            ?.map { it.name.removeSuffix(".txt") }
            ?.sorted()
            ?: listOf()
    }

    @OptIn(ExperimentalUuidApi::class)
    internal fun fightAsText(extraLines: List<String> = emptyList()): String {
        val writer = StringWriter()
        PrintWriter(writer).use { out ->
            // Free Group always first
            saveGroup(GroupManager.freeGroup.value, out)

            // All other groups
            GroupManager.groups.forEach { group ->
                saveGroup(group, out)
            }

            // Log lines contain no SEPARATOR so older versions ignore them
            if (FightLog.entries.isNotEmpty()) {
                out.println("$LOG_START${FightLog.round}")
                FightLog.entries.forEach { entry ->
                    out.println(entry.toLogLine())
                }
            }

            // Waiting lines contain no SEPARATOR so older versions ignore them
            WaitingList.groups.forEach { group ->
                val encodedName = URLEncoder.encode(group.name, Charsets.UTF_8)
                val colorHex = "#%06X".format(group.color.toArgb() and 0xFFFFFF)
                group.fighters.forEach { fighter ->
                    val encodedFighter = URLEncoder.encode(fighter.toString(), Charsets.UTF_8)
                    out.println("$WAITING_ENTRY_PREFIX$encodedName,$colorHex,$encodedFighter")
                }
            }

            extraLines.forEach(out::println)

            // Notepad always last
            out.println(notepadSTART)
            GroupManager.notepad.lines().forEach { line ->
                out.println("= $line")
            }
        }
        return writer.toString()
    }

    internal data class TurnInfo(val index: Int, val round: Int, val name: String, val campaignPath: String?)

    private fun currentOrderInFile(): List<Int> {
        val inFileOrder = GroupManager.freeGroup.value.fighters.value + GroupManager.groups.flatMap { it.fighters.value }
        return GroupManager.fighters.map { fighter -> inFileOrder.indexOfFirst { it === fighter } }
    }

    internal fun turnAndOrderLines(): List<String> {
        val order = currentOrderInFile()
        val encodedName = URLEncoder.encode(GroupManager.currentListName.value, Charsets.UTF_8)
        val encodedCampaign = GroupManager.campaignPath?.let { URLEncoder.encode(it, Charsets.UTF_8) }.orEmpty()
        return listOf(
            "Turn:${GroupManager.currentIndex},${GroupManager.currentRound},$encodedName,$encodedCampaign",
            "Order:${order.joinToString(",")}"
        )
    }

    internal fun readTurn(lines: List<String>): TurnInfo? {
        val header = lines.takeWhile { it != notepadSTART }
        val line = header.firstOrNull { it.startsWith("Turn:") } ?: return null
        val parts = line.removePrefix("Turn:").split(",")
        val index = parts.getOrNull(0)?.toIntOrNull() ?: return null
        val round = parts.getOrNull(1)?.toIntOrNull() ?: return null
        val name = runCatching { URLDecoder.decode(parts.getOrNull(2).orEmpty(), Charsets.UTF_8) }.getOrNull() ?: return null
        val campaign = runCatching { URLDecoder.decode(parts.getOrNull(3).orEmpty(), Charsets.UTF_8) }.getOrNull()?.ifEmpty { null }
        return TurnInfo(index, round, name, campaign)
    }

    internal fun readOrder(lines: List<String>): List<Int>? {
        val header = lines.takeWhile { it != notepadSTART }
        val line = header.firstOrNull { it.startsWith("Order:") } ?: return null
        val raw = line.removePrefix("Order:")
        if (raw.isEmpty()) return emptyList()
        return raw.split(",").map { it.toIntOrNull() ?: return null }
    }

    internal fun readWaiting(lines: List<String>): List<WaitingGroup> {
        val header = lines.takeWhile { it != notepadSTART }
        val result = mutableListOf<WaitingGroup>()
        for (line in header) {
            if (!line.startsWith(WAITING_ENTRY_PREFIX)) continue
            try {
                val parts = line.removePrefix(WAITING_ENTRY_PREFIX).split(",")
                if (parts.size != 3) error("Expected 3 parts")
                val groupName = URLDecoder.decode(parts[0], Charsets.UTF_8)
                val hex = parts[1].removePrefix("#")
                if (!parts[1].startsWith("#") || hex.length != 6) error("Invalid color: ${parts[1]}")
                val color = Color(0xFF000000.toInt() or hex.toInt(16))
                val fighterLine = URLDecoder.decode(parts[2], Charsets.UTF_8)
                val fighter = getFighterFromLine(fighterLine)
                val existingIndex = result.indexOfFirst { it.name == groupName && it.color == color }
                if (existingIndex >= 0) {
                    result[existingIndex] = result[existingIndex].copy(fighters = result[existingIndex].fighters + fighter)
                } else {
                    result += WaitingGroup(groupName, color, listOf(fighter))
                }
            } catch (e: Exception) {
                println("Could not read waiting fighter line: $line (${e.message})")
            }
        }
        return result
    }

    private fun fighterNameAtTurn(lines: List<String>, turn: TurnInfo, order: List<Int>?): String? {
        val names = mutableListOf<String>()
        var inGroup = false
        for (line in lines) {
            if (line == notepadSTART) break
            when (line) {
                GROUP_START -> inGroup = true
                GROUP_END -> inGroup = false
                else -> if (inGroup) {
                    val parts = line.split(SEPARATOR)
                    if (parts.size >= 2) names += parts[1]
                }
            }
        }
        val ordered = if (order != null && order.size == names.size &&
            order.toSet().size == order.size && order.all { it in names.indices }
        ) order.map { names[it] } else names
        return ordered.getOrNull(turn.index)
    }

    internal fun readSavedLines(fileName: String): List<String> {
        val finalName = if (fileName.endsWith(".txt")) fileName else "$fileName.txt"
        val file = folder.resolve(finalName).toFile()
        return if (file.exists()) file.readLines() else emptyList()
    }

    internal fun restoreFromLines(lines: List<String>, fallbackName: String? = null, fromStart: Boolean = false) {
        val turn = readTurn(lines)
        val order = readOrder(lines)
        val waiting = readWaiting(lines)
        val restoredRound = if (fromStart) 1 else (turn?.round?.coerceAtLeast(1) ?: 1)
        val groups = parseFight(lines, currentRound = restoredRound)
        showLoaded(groups, fallbackName ?: turn?.name ?: GroupManager.currentListName.value)
        waiting.forEach { WaitingList.add(it.name, it.color, it.fighters) }
        if (order != null && order.size == GroupManager.fighters.size &&
            order.toSet().size == order.size && order.all { it in GroupManager.fighters.indices }
        ) {
            val reordered = order.map { GroupManager.fighters[it] }
            GroupManager.fighters.clear()
            GroupManager.fighters.addAll(reordered)
        }
        GroupManager.campaignPath = turn?.campaignPath
        if (!fromStart) {
            GroupManager.currentRound = restoredRound
            GroupManager.currentIndex = if (GroupManager.fighters.isEmpty()) 0 else (turn?.index ?: 0).coerceIn(0, GroupManager.fighters.lastIndex)
            GroupManager.fighters.forEachIndexed { index, fighter ->
                FightLog.rebaseConditions(fighter, isTurnOver = index < GroupManager.currentIndex, round = GroupManager.currentRound)
            }
            WaitingList.groups.flatMap { it.fighters }.forEach { fighter ->
                FightLog.rebaseConditions(fighter, isTurnOver = true, round = GroupManager.currentRound)
            }
        }
    }

    @OptIn(ExperimentalUuidApi::class)
    internal fun save(fileName: String): Boolean {
        secureFolders()

        val finalName = if (fileName.endsWith(".txt")) fileName else "$fileName.txt"
        val file = folder.resolve(finalName).toFile()

        return try {
            val order = currentOrderInFile()
            val extra = if (GroupManager.currentRound > 1 || GroupManager.currentIndex > 0 || order != order.indices.toList()) {
                turnAndOrderLines()
            } else emptyList()
            val content = fightAsText(extra)
            file.printWriter().use { out ->
                out.print(content)
                if (out.checkError()) throw IOException("Die Datei konnte nicht geschrieben werden")
            }
            println("Erfolgreich gespeichert unter: ${file.absolutePath}")
            Notices.show("Gespeichert: ${finalName.removeSuffix(".txt")}")
            true
        } catch (e: Exception) {
            e.printStackTrace()
            println("Fehler beim Speichern: ${e.message}")
            Notices.show("Speichern fehlgeschlagen: ${e.message ?: e.javaClass.simpleName}", isError = true)
            false
        }
    }

    @OptIn(ExperimentalUuidApi::class)
    private fun saveGroup(group: Group, out: PrintWriter) {
        val name = group.name.value.replace(SEPARATOR, " ")

        var color = ""
        color = "${group.color.value.red}"
        color = "$color$COLOR_SEPARATOR${group.color.value.green}"
        color = "$color$COLOR_SEPARATOR${group.color.value.blue}"
        color = "$color$COLOR_SEPARATOR${group.color.value.alpha}"

        val uuid = group.uuid.value.toString().replace(SEPARATOR, " ")
        val groupLine = "$name$SEPARATOR$color$SEPARATOR$uuid"

        out.println(groupLine)
        out.println(GROUP_START)

        group.fighters.value.forEach { fighter ->
            out.println(fighter.toString())
        }

        out.println(GROUP_END)
    }

    private fun secureFolders() {
        if (!folder.exists()) {
            folder.toFile().mkdirs()
            println("Ordner erstellt: $folder")
        }
        if(!globalSettingsFolder.exists()) {
            globalSettingsFolder.toFile().mkdirs()
            println("Ordner erstellt: $globalSettingsFolder")
        }
    }

    @OptIn(ExperimentalUuidApi::class)
    internal fun showLoaded(groups: MutableList<Group>, name: String) {
        val freeGroup = groups[0]
        groups.remove(freeGroup)
        GroupManager.currentListName.value = name
        GroupManager.deleteEverything()
        GroupManager.freeGroup.value = freeGroup
        GroupManager.addAll(groups)
        GroupManager.currentIndex = 0
        GroupManager.currentRound = 1
    }

    @OptIn(ExperimentalUuidApi::class)
    fun load(fileName: String): MutableList<Group> {
        val finalName = if (fileName.endsWith(".txt")) fileName else "$fileName.txt"
        val file = folder.resolve(finalName).toFile()
        val lines = if (file.exists()) file.readLines() else emptyList()
        return parseFight(lines)
    }

    @OptIn(ExperimentalUuidApi::class)
    internal fun parseFight(lines: List<String>, currentRound: Int = 1): MutableList<Group> {
        val groupList = mutableListOf<Group>()

        var currentGroup: Group? = null
        var notepad = ""
        var inNotepad = false
        var savedRound: Int? = null
        val loadedEntries = mutableListOf<LogEntry>()

        lines.forEach { line ->
            if(inNotepad) {
                try {
                    notepad = if(notepad.isEmpty()) line.subSequence(2, line.length).toString() else "$notepad\n${line.subSequence(2, line.length)}"
                } catch (e: IndexOutOfBoundsException) {
                    e.printStackTrace()
                    println("Could not read line: $line")
                }
            }
            else {
                val parts = line.split(SEPARATOR)
                when(parts.size) {
                    // Structure elements
                    1 -> {
                        when(parts[0]) {
                            GROUP_START -> {
                                println("\nGroup load ${currentGroup!!.name.value} start")
                            }
                            GROUP_END -> {
                                if(currentGroup != null) {
                                    println("Group load ${currentGroup!!.name.value} end\n")

                                    groupList.add(currentGroup!!)
                                    currentGroup = null
                                }
                                else {
                                    error("Tried adding currentGroup but it was null, this should not be the case")
                                }
                            }
                            notepadSTART -> {
                                inNotepad = true
                            }
                            else -> {
                                when {
                                    parts[0].startsWith(LOG_START) -> {
                                        savedRound = parts[0].removePrefix(LOG_START).toIntOrNull()
                                    }
                                    parts[0].startsWith(LOG_ENTRY_PREFIX) -> {
                                        logEntryFromLine(parts[0])?.let(loadedEntries::add)
                                    }
                                }
                            }
                        }
                    }

                    // A group
                    else -> {
                        // Group head
                        if(currentGroup == null) {
                            val name = parts[0]
                            val rgba = parts[1].split(COLOR_SEPARATOR)
                            val color = Color(red = rgba[0].toFloat(), green = rgba[1].toFloat(), blue = rgba[2].toFloat(), alpha = rgba[3].toFloat(), colorSpace = ColorSpaces.Srgb)

                            val group = Group(
                                name = mutableStateOf(name),
                                color = mutableStateOf(color)
                            )
                            currentGroup = group
                        }
                        // Group body
                        else {
                            currentGroup!!.addFighter(getFighterFromLine(line))
                        }
                    }
                }
            }
        }

        GroupManager.notepad = notepad
        if (savedRound != null) FightLog.restore(savedRound!!, loadedEntries, currentRound) else FightLog.clear()
        println("Loaded ${groupList.size} groups")
        return groupList
    }

    private fun LogEntry.toLogLine(): String {
        val e = event
        val base = listOf(isPlayer, e.round, e.kind, e.fighter, e.source, e.amount, e.hp, e.maxHp, e.text)
        val fields = if (e.absorbed != null || e.overkill != null) base + listOf(e.absorbed, e.overkill) else base
        return LOG_ENTRY_PREFIX + fields.joinToString(",") { value ->
            value?.let { URLEncoder.encode(it.toString(), Charsets.UTF_8) }.orEmpty()
        }
    }

    private fun logEntryFromLine(line: String): LogEntry? {
        val raw = line.removePrefix(LOG_ENTRY_PREFIX).split(",")
        if (raw.size < 9) return null
        val parts = runCatching { raw.map { URLDecoder.decode(it, Charsets.UTF_8) } }.getOrNull() ?: return null
        val isPlayer = parts[0] == "true"
        val round = parts[1].toIntOrNull() ?: return null
        val kind = FightEventKind.entries.find { it.name == parts[2] } ?: return null
        val fighter = parts[3].ifEmpty { null }
        if (fighter == null && kind != FightEventKind.NOTE) return null
        val event = FightEvent(
            round = round,
            kind = kind,
            fighter = fighter,
            source = parts[4].ifEmpty { null },
            amount = parts[5].toIntOrNull(),
            hp = parts[6].toIntOrNull(),
            maxHp = parts[7].toIntOrNull(),
            text = parts[8].ifEmpty { null },
            absorbed = parts.getOrNull(9)?.toIntOrNull(),
            overkill = parts.getOrNull(10)?.toIntOrNull()
        )
        return LogEntry(saved = event, target = null, source = null, isPlayer = isPlayer, undo = null)
    }

    fun loadTemplates(): MutableList<Fighter> {
        secureFolders()

        val templates = mutableListOf<Fighter>()
        val file = globalSettingsFolder.resolve(templateFileName).toFile()

        if(!file.exists()) println("Could not load templates because file does not exist")
        else {
            file.forEachLine { line ->
                try {
                    templates.add(getFighterFromLine(line))
                } catch (e: Exception) {
                    println("Could not create fighter from line: $line")
                    e.printStackTrace()
                }
            }
        }

        return templates
    }

    @OptIn(ExperimentalUuidApi::class)
    fun saveTemplates(templates:List<Fighter>) {
        secureFolders()

        val file = globalSettingsFolder.resolve(templateFileName).toFile()

        try {
            file.printWriter().use { out ->
                templates.forEach { fighter ->
                    out.println(fighter.toString())
                }
            }
            println("Erfolgreich templates gespeichert unter: ${file.absolutePath}")
        } catch (e: Exception) {
            e.printStackTrace()
            println("Fehler beim Speichern: ${e.message}")
        }
    }

    fun getFighterFromLine(line: String): Fighter {
        val parts = line.split(SEPARATOR)

        val name = parts[1]
        val info = parts[2]
        val init = parts[3].toIntOrNull() ?: 0

        return Fighter(
            name = mutableStateOf(name),
            extraInfo = mutableStateOf(info),
            initiative = mutableStateOf(init),
            entity = parts.getOrNull(4)?.let(::entityRefFromText),
            stats = mutableStateOf(statsFromText(parts.getOrNull(6))),
            conditions = mutableStateOf(conditionsFromText(parts.getOrNull(7))),
            skipWhenDown = mutableStateOf(parts.getOrNull(6)?.split(",")?.getOrNull(4) == "true"),
            entityType = parts.getOrNull(4)?.let(::entityTypeFromText),
            counters = mutableStateOf(countersFromText(parts.getOrNull(8))),
            deathSaves = mutableStateOf(deathSavesFromText(parts.getOrNull(9)))
        )
    }
}