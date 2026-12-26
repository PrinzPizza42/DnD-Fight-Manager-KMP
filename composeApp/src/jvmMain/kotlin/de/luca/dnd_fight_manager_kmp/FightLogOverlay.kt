package de.luca.dnd_fight_manager_kmp

import androidx.compose.foundation.ScrollbarStyle
import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.luca.dnd_exchange.FightEvent
import de.luca.dnd_exchange.FightEventKind
import kotlinx.coroutines.delay
import java.awt.Frame
import java.awt.Toolkit
import java.awt.datatransfer.StringSelection

private val LOG_BG = Color(0xFF1C1917)
private val LOG_TEXT = Color(0xFFD6D3D1)
private val LOG_MUTED = Color(0xFFA8A29E)
private val LOG_ROUND = Color(0xFFD6B36A)
private val LOG_NAME = Color(0xFFF5F5F4)
private val LOG_DAMAGE = Color(0xFFF87171)
private val LOG_HEALING = Color(0xFF4ADE80)
private val LOG_TEMP_HP = Color(0xFF38BDF8)
private val LOG_DEATH_SAVE_OK = Color(0xFF4ADE80)
private val LOG_DEATH_SAVE_FAIL = Color(0xFFF87171)
private val LOG_STAT = Color(0xFF93C5FD)
private val LOG_CONDITION = Color(0xFFC4B5FD)
private val LOG_NOTE = Color(0xFFFCD34D)

internal fun FightEvent.describe(): String {
    val who = if (source != null) "$source → $fighter" else fighter.orEmpty()
    val hpText = hp?.let { "TP $it" + maxHp?.let { max -> "/$max" }.orEmpty() }
    val cause = text?.takeIf { it.isNotBlank() }?.let { " ($it)" }.orEmpty()
    return when (kind) {
        FightEventKind.DAMAGE -> {
            val detail = listOfNotNull(
                text?.takeIf { it.isNotBlank() },
                absorbed?.takeIf { it > 0 }?.let { "$it durch Temp. TP" }
            ).joinToString(", ")
            val detailText = if (detail.isNotEmpty()) " ($detail)" else ""
            val after = when {
                hp == 0 && (overkill ?: 0) > 0 -> "gefallen ($overkill Überschuss)"
                hp == 0 -> "gefallen"
                else -> hpText
            }
            "$who: ${listOfNotNull("${amount ?: 0} Schaden$detailText", after).joinToString(", ")}"
        }
        FightEventKind.HEALING -> {
            "$who: ${listOfNotNull("${amount ?: 0} geheilt$cause", hpText).joinToString(", ")}"
        }
        FightEventKind.REVIVED -> {
            val detail = listOfNotNull(amount?.let { "+$it TP" }, text?.takeIf { it.isNotBlank() }).joinToString(", ")
            val label = if (detail.isNotEmpty()) "wiederbelebt ($detail)" else "wiederbelebt"
            "$who: ${listOfNotNull(label, hpText).joinToString(", ")}"
        }
        FightEventKind.DEATH_SAVE -> {
            val isSuccess = text == "success"
            val count = amount ?: 0
            val status = if (count >= 3) (if (isSuccess) ", stabil" else ", tot") else ""
            "$who: Rettungswurf ${if (isSuccess) "geschafft" else "fehlgeschlagen"} ($count/3$status)"
        }
        FightEventKind.TEMP_HP -> {
            if ((amount ?: 0) > 0) "$who: $amount temporäre TP" else "$who: keine temporären TP mehr"
        }
        FightEventKind.HP_SET -> "$who: ${hpText.orEmpty()}"
        FightEventKind.STAT_CHANGED -> {
            val statLabel = when (text) {
                "ac" -> "RK"
                "max_hp" -> "Max. TP"
                else -> text.orEmpty()
            }
            val change = when {
                hp != null && amount != null -> "$hp → $amount"
                amount != null -> "$amount"
                else -> "entfernt"
            }
            "$who: $statLabel $change"
        }
        FightEventKind.COUNTER_CHANGED -> {
            val value = maxHp?.let { "${amount ?: 0}/$it" } ?: "${amount ?: 0}"
            "$who: ${text.orEmpty()} $value"
        }
        FightEventKind.CONDITION_ADDED -> {
            val duration = when (amount) {
                null -> ""
                1 -> " (1 Zug)"
                else -> " ($amount Züge)"
            }
            "$who: ${text.orEmpty()}$duration"
        }
        FightEventKind.CONDITION_REMOVED -> {
            if (amount == 1) "$who: ${text.orEmpty()} vorbei" else "$who: nicht mehr ${text.orEmpty()}"
        }
        FightEventKind.JOINED -> "${fighter.orEmpty()} kommt dazu"
        FightEventKind.LEFT -> "${fighter.orEmpty()} verlässt den Kampf"
        FightEventKind.NOTE -> "Notiz: ${text.orEmpty()}"
    }
}

internal fun List<FightEvent>.describeAction(): String {
    if (isEmpty()) return ""
    if (size == 1) return single().describe()
    val kind = first().kind
    if (all { it.kind == kind }) {
        if (kind == FightEventKind.LEFT) return "$size Kämpfer verlassen den Kampf"
        val what = when (kind) {
            FightEventKind.DAMAGE -> "${amountRange()} Schaden"
            FightEventKind.HEALING -> "${amountRange()} geheilt"
            FightEventKind.REVIVED -> "wiederbelebt"
            FightEventKind.TEMP_HP -> "${amountRange()} temporäre TP"
            FightEventKind.CONDITION_ADDED -> if (all { it.text == first().text }) {
                val duration = when (first().amount) {
                    null -> ""
                    1 -> " (1 Zug)"
                    else -> " (${first().amount} Züge)"
                }
                "${first().text.orEmpty()}$duration"
            } else null
            FightEventKind.CONDITION_REMOVED -> if (all { it.text == first().text }) "nicht mehr ${first().text.orEmpty()}" else null
            else -> null
        }
        if (what != null) {
            val source = firstNotNullOfOrNull { it.source }
            val who = if (source != null) "$source → $size Kämpfer" else "$size Kämpfer"
            return "$who: $what"
        }
    }
    return "$size Änderungen"
}

private fun List<FightEvent>.amountRange(): String {
    val min = minOf { it.amount ?: 0 }
    val max = maxOf { it.amount ?: 0 }
    return if (min == max) "$min" else "$min–$max"
}

internal fun FightEvent.describeStyled(): AnnotatedString {
    val full = describe()
    return buildAnnotatedString {
        append(full)
        if (kind == FightEventKind.NOTE) {
            addStyle(SpanStyle(color = LOG_NOTE), 0, full.length)
            return@buildAnnotatedString
        }
        var cursor = 0
        fun stylePart(part: String?, style: SpanStyle) {
            if (part.isNullOrEmpty()) return
            val start = full.indexOf(part, cursor)
            if (start < 0) return
            addStyle(style, start, start + part.length)
            cursor = start + part.length
        }

        val nameStyle = SpanStyle(color = LOG_NAME, fontWeight = FontWeight.Bold)
        if (kind != FightEventKind.JOINED && kind != FightEventKind.LEFT) {
            stylePart(source, nameStyle)
        }
        stylePart(fighter, nameStyle)

        when (kind) {
            FightEventKind.DAMAGE -> {
                stylePart("${amount ?: 0} Schaden", SpanStyle(color = LOG_DAMAGE))
                if (hp == 0) {
                    stylePart("gefallen", SpanStyle(color = LOG_DAMAGE, fontWeight = FontWeight.Bold))
                }
            }
            FightEventKind.HEALING -> {
                stylePart("${amount ?: 0} geheilt", SpanStyle(color = LOG_HEALING))
            }
            FightEventKind.REVIVED -> {
                stylePart("wiederbelebt", SpanStyle(color = LOG_HEALING, fontWeight = FontWeight.Bold))
            }
            FightEventKind.DEATH_SAVE -> {
                val isSuccess = text == "success"
                val count = amount ?: 0
                val color = if (isSuccess) LOG_DEATH_SAVE_OK else LOG_DEATH_SAVE_FAIL
                val style = if (count >= 3) SpanStyle(color = color, fontWeight = FontWeight.Bold) else SpanStyle(color = color)
                stylePart("Rettungswurf ${if (isSuccess) "geschafft" else "fehlgeschlagen"}", style)
            }
            FightEventKind.TEMP_HP -> {
                if ((amount ?: 0) > 0) stylePart("$amount temporäre TP", SpanStyle(color = LOG_TEMP_HP))
            }
            FightEventKind.STAT_CHANGED -> {
                val statLabel = when (text) {
                    "ac" -> "RK"
                    "max_hp" -> "Max. TP"
                    else -> text.orEmpty()
                }
                val change = when {
                    hp != null && amount != null -> "$hp → $amount"
                    amount != null -> "$amount"
                    else -> "entfernt"
                }
                stylePart("$statLabel $change", SpanStyle(color = LOG_STAT))
            }
            FightEventKind.COUNTER_CHANGED -> {
                val value = maxHp?.let { "${amount ?: 0}/$it" } ?: "${amount ?: 0}"
                stylePart("${text.orEmpty()} $value", SpanStyle(color = LOG_STAT))
            }
            FightEventKind.CONDITION_ADDED, FightEventKind.CONDITION_REMOVED -> {
                stylePart(text, SpanStyle(color = LOG_CONDITION))
            }
            FightEventKind.HP_SET, FightEventKind.JOINED, FightEventKind.LEFT, FightEventKind.NOTE -> Unit
        }
    }
}

internal enum class LogFilter(val label: String) {
    ALL("Alle"),
    DAMAGE("Schaden"),
    HEALING("Heilung"),
    CONDITIONS("Zustände"),
    NOTES("Notizen")
}

internal fun FightEvent.matchesFilter(fighterName: String?, category: LogFilter, query: String): Boolean {
    if (fighterName != null && fighter != fighterName && source != fighterName) return false
    val categoryMatches = when (category) {
        LogFilter.ALL -> true
        LogFilter.DAMAGE -> kind == FightEventKind.DAMAGE
        LogFilter.HEALING -> kind == FightEventKind.HEALING || kind == FightEventKind.REVIVED || kind == FightEventKind.TEMP_HP || kind == FightEventKind.DEATH_SAVE
        LogFilter.CONDITIONS -> kind == FightEventKind.CONDITION_ADDED || kind == FightEventKind.CONDITION_REMOVED
        LogFilter.NOTES -> kind == FightEventKind.NOTE || kind == FightEventKind.JOINED || kind == FightEventKind.LEFT || kind == FightEventKind.STAT_CHANGED || kind == FightEventKind.COUNTER_CHANGED || kind == FightEventKind.HP_SET
    }
    if (!categoryMatches) return false
    val cleanQuery = query.trim()
    return cleanQuery.isEmpty() || describe().contains(cleanQuery, ignoreCase = true)
}

private sealed class LogRow {
    class Round(val number: Int) : LogRow()
    class Entry(val event: FightEvent) : LogRow()
}

@Composable
internal fun fightLogConsole(
    modifier: Modifier = Modifier,
    entries: List<LogEntry> = FightLog.entries,
    emptyText: String = "Noch nichts passiert"
) {
    Box(
        modifier
            .background(LOG_BG, RoundedCornerShape(6.dp))
            .padding(10.dp)
    ) {
        if (entries.isEmpty()) {
            Text(
                emptyText,
                color = LOG_MUTED,
                fontFamily = FontFamily.Monospace,
                fontSize = 13.sp,
                lineHeight = 18.sp
            )
        } else {
            val rows = buildList {
                entries.groupBy { it.event.round }.toSortedMap().forEach { (round, roundEntries) ->
                    add(LogRow.Round(round))
                    roundEntries.forEach { add(LogRow.Entry(it.event)) }
                }
            }
            val listState = rememberLazyListState()
            LazyColumn(
                state = listState,
                reverseLayout = true,
                verticalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier.fillMaxWidth().padding(end = 12.dp)
            ) {
                // No keys: with keys, reverseLayout keeps newly added entries hidden below the viewport
                items(rows.asReversed()) { row ->
                    when (row) {
                        is LogRow.Round -> Text(
                            "── Runde ${row.number} ──",
                            color = LOG_ROUND,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 13.sp,
                            lineHeight = 18.sp,
                            modifier = Modifier.padding(top = 4.dp, bottom = 2.dp)
                        )
                        is LogRow.Entry -> Text(
                            row.event.describeStyled(),
                            color = LOG_TEXT,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 13.sp,
                            lineHeight = 18.sp
                        )
                    }
                }
            }
            VerticalScrollbar(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .fillMaxHeight(),
                adapter = rememberScrollbarAdapter(scrollState = listState),
                reverseLayout = true,
                style = ScrollbarStyle(
                    minimalHeight = 16.dp,
                    thickness = 8.dp,
                    shape = RoundedCornerShape(4.dp),
                    hoverDurationMillis = 300,
                    unhoverColor = Color(0xFF78716C),
                    hoverColor = Color(0xFFA8A29E)
                )
            )
        }
    }
}

@Composable
internal fun fightSummaryConsole(modifier: Modifier = Modifier) {
    val entries = FightLog.entries
    val summary = buildFightSummary(
        events = entries.map { it.event },
        rounds = FightLog.round,
        fighterOrder = GroupManager.fighters.map { it.name.value }
    )
    Box(
        modifier
            .background(LOG_BG, RoundedCornerShape(6.dp))
            .padding(10.dp)
    ) {
        if (entries.isEmpty()) {
            Text(
                "Noch nichts passiert",
                color = LOG_MUTED,
                fontFamily = FontFamily.Monospace,
                fontSize = 13.sp,
                lineHeight = 18.sp
            )
        } else {
            Column(Modifier.fillMaxWidth()) {
                Text(
                    summary.highlightLine(),
                    color = LOG_ROUND,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    modifier = Modifier.padding(bottom = 6.dp)
                )
                if (summary.fighters.isEmpty()) {
                    Text(
                        "Keine Kampfwerte erfasst",
                        color = LOG_MUTED,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 13.sp,
                        lineHeight = 18.sp
                    )
                } else {
                    val listState = rememberLazyListState()
                    Box(Modifier.fillMaxWidth().weight(1f, fill = false)) {
                        LazyColumn(
                            state = listState,
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.fillMaxWidth().padding(end = 12.dp)
                        ) {
                            items(summary.fighters) { fighter ->
                                val line = fighter.describeLine()
                                val styled = buildAnnotatedString {
                                    append(line)
                                    addStyle(SpanStyle(color = LOG_NAME, fontWeight = FontWeight.Bold), 0, fighter.name.length)
                                }
                                Text(
                                    styled,
                                    color = LOG_TEXT,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 13.sp,
                                    lineHeight = 18.sp
                                )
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
                                unhoverColor = Color(0xFF78716C),
                                hoverColor = Color(0xFFA8A29E)
                            )
                        )
                    }
                }
            }
        }
    }
}

private const val FIGHT_LOG_TITLE = "Verlauf"
private var fightLogWindow: CustomWindow? = null

private fun copyToClipboard(text: String): Boolean = runCatching {
    Toolkit.getDefaultToolkit().systemClipboard.setContents(StringSelection(text), null)
}.isSuccess

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ColumnScope.fightLogContent(isWindow: Boolean, onNoteAdded: () -> Unit) {
    var showSummary by remember { mutableStateOf(false) }
    var fighterFilter by remember { mutableStateOf<String?>(null) }
    var categoryFilter by remember { mutableStateOf(LogFilter.ALL) }
    var searchQuery by remember { mutableStateOf("") }
    var copied by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf(TextFieldValue("")) }
    val noteFocus = remember { FocusRequester() }

    LaunchedEffect(copied) {
        if (copied) {
            delay(2000)
            copied = false
        }
    }

    val allEntries = FightLog.entries
    val filteredEntries = if (isWindow && !showSummary) {
        allEntries.filter { it.event.matchesFilter(fighterFilter, categoryFilter, searchQuery) }
    } else allEntries

    fun submit() {
        if (note.text.isBlank()) return
        FightLog.note(note.text)
        note = TextFieldValue("")
        onNoteAdded()
        if (isWindow) noteFocus.requestFocus()
    }

    // In the popup, combatOverlay focuses itself in a LaunchedEffect that runs after its content
    LaunchedEffect(Unit) {
        withFrameNanos {}
        noteFocus.requestFocus()
    }

    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (!showSummary) {
            Button(
                onClick = { showSummary = false },
                modifier = Modifier.height(28.dp),
                colors = ButtonDefaults.buttonColors(contentColor = Color.White),
                contentPadding = PaddingValues(horizontal = 10.dp)
            ) { Text("Verlauf", maxLines = 1) }
        } else {
            smallButton("Verlauf") { showSummary = false }
        }
        if (showSummary) {
            Button(
                onClick = { showSummary = true },
                modifier = Modifier.height(28.dp),
                colors = ButtonDefaults.buttonColors(contentColor = Color.White),
                contentPadding = PaddingValues(horizontal = 10.dp)
            ) { Text("Zusammenfassung", maxLines = 1) }
        } else {
            smallButton("Zusammenfassung") { showSummary = true }
        }
        Spacer(Modifier.weight(1f))
        OutlinedButton(
            onClick = {
                val exportEntries = if (isWindow && !showSummary) filteredEntries else allEntries
                val text = formatLogForClipboard(exportEntries, FightLog.round, GroupManager.fighters.map { it.name.value })
                if (copyToClipboard(text)) copied = true
            },
            enabled = allEntries.isNotEmpty(),
            modifier = Modifier.height(28.dp),
            colors = ButtonDefaults.outlinedButtonColors(
                containerColor = Color.White,
                contentColor = Color.Black,
                disabledContainerColor = Color(0xFFF5F5F5),
                disabledContentColor = Color.Gray
            ),
            contentPadding = PaddingValues(horizontal = 10.dp)
        ) {
            Text(if (copied) "Kopiert ✓" else "Kopieren", maxLines = 1)
        }
    }

    if (isWindow && !showSummary) {
        val filterNames = allEntries.flatMap { listOfNotNull(it.event.fighter, it.event.source) }.distinct()
        var fighterDropdownOpen by remember { mutableStateOf(false) }
        FlowRow(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Box {
                smallButton(fighterFilter ?: "Alle Kämpfer", Modifier.widthIn(max = 150.dp)) {
                    fighterDropdownOpen = true
                }
                DropdownMenu(
                    expanded = fighterDropdownOpen,
                    onDismissRequest = { fighterDropdownOpen = false },
                    containerColor = Color.White
                ) {
                    DropdownMenuItem(
                        text = { Text("Alle Kämpfer", color = Color.Black) },
                        onClick = { fighterFilter = null; fighterDropdownOpen = false }
                    )
                    filterNames.forEach { name ->
                        DropdownMenuItem(
                            text = { Text(name, color = Color.Black) },
                            onClick = { fighterFilter = name; fighterDropdownOpen = false }
                        )
                    }
                }
            }
            LogFilter.entries.forEach { filter ->
                if (categoryFilter == filter) {
                    Button(
                        onClick = { categoryFilter = filter },
                        modifier = Modifier.height(28.dp),
                        colors = ButtonDefaults.buttonColors(contentColor = Color.White),
                        contentPadding = PaddingValues(horizontal = 8.dp)
                    ) { Text(filter.label, maxLines = 1) }
                } else {
                    smallButton(filter.label) { categoryFilter = filter }
                }
            }
            BasicTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it.take(80) },
                singleLine = true,
                textStyle = TextStyle(color = Color.Black, fontSize = 13.sp),
                modifier = Modifier
                    .height(28.dp)
                    .widthIn(min = 120.dp, max = 180.dp)
                    .background(Color.White, RoundedCornerShape(5.dp))
                    .border(1.dp, Color.Gray, RoundedCornerShape(5.dp))
                    .padding(horizontal = 8.dp),
                decorationBox = { inner ->
                    Box(contentAlignment = Alignment.CenterStart) {
                        if (searchQuery.isEmpty()) {
                            Text("Suchen…", color = Color.Gray, fontSize = 13.sp, maxLines = 1)
                        }
                        inner()
                    }
                }
            )
        }
    }

    val consoleModifier = if (isWindow) Modifier.fillMaxWidth().weight(1f)
    else Modifier.fillMaxWidth().heightIn(max = 300.dp)

    if (showSummary) {
        fightSummaryConsole(consoleModifier)
    } else {
        fightLogConsole(
            modifier = consoleModifier,
            entries = filteredEntries,
            emptyText = if (allEntries.isEmpty()) "Noch nichts passiert" else "Keine passenden Einträge"
        )
    }

    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // In the standalone window, menuFocusRequester belongs to the main window and must not steal focus
        val fieldModifier = Modifier
            .weight(1f)
            .focusRequester(noteFocus)
            .let { mod ->
                if (!isWindow) mod else mod.onPreviewKeyEvent { event ->
                    when (event.key) {
                        Key.Enter, Key.NumPadEnter -> {
                            if (event.type == KeyEventType.KeyDown) submit()
                            true
                        }
                        Key.Escape -> true
                        else -> false
                    }
                }
            }
        textField(
            value = note,
            onValueChange = { if (it.text.length <= 200) note = it },
            label = "Notiz zu Runde ${FightLog.round}",
            modifier = fieldModifier,
            onEnter = ::submit
        )
        Button(
            onClick = ::submit,
            enabled = note.text.isNotBlank(),
            colors = ButtonDefaults.buttonColors(
                contentColor = Color.White,
                disabledContentColor = Color.DarkGray
            )
        ) {
            Text("Hinzufügen")
        }
    }

    val undoableEvents = FightLog.undoableEvents
    if (undoableEvents.isNotEmpty()) {
        OutlinedButton(
            onClick = { undoWithNotice() },
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.outlinedButtonColors(
                containerColor = Color.White,
                contentColor = Color.Black
            )
        ) {
            Text(
                "Rückgängig: ${undoableEvents.describeAction()}",
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

internal fun openFightLogWindow() {
    val existing = fightLogWindow
    if (existing != null && existing in WindowManager.windowList) {
        val frame = Frame.getFrames().firstOrNull { it.isVisible && it.title == FIGHT_LOG_TITLE }
        if (frame != null) {
            frame.extendedState = frame.extendedState and Frame.ICONIFIED.inv()
            frame.toFront()
        }
        return
    }
    fightLogWindow = WindowManager.openNewWindow(
        onCloseRequest = {},
        content = {
            Column(
                Modifier
                    .fillMaxSize()
                    .background(Color.White)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                fightLogContent(isWindow = true, onNoteAdded = {})
            }
        },
        title = mutableStateOf(FIGHT_LOG_TITLE),
        size = DpSize(520.dp, 600.dp)
    )
}

fun showFightLogOverlay() = Overlay.showOverlay({
    combatOverlay(
        title = FIGHT_LOG_TITLE,
        actions = {
            openAsWindowIconButton {
                Overlay.closeOverlay()
                openFightLogWindow()
            }
        }
    ) {
        fightLogContent(isWindow = false, onNoteAdded = Overlay::closeOverlay)
    }
})
