# Actions on several fighters, saved conditions, messages, undo for deleting, recovery

Status: planned
Branch: `fight-actions`, created from `master` (contains the finished `fight-log`)
Other app: not affected, it can stay on `master`. `plans/reinforcements.md` comes after this plan.

## Goal

One window applies damage, healing or a condition from one fighter to any number of others, with half damage for those who made their saving throw. Conditions that are used often can be saved. HP flash green or red when they change, and short messages say what happened, with a button to take it back. Deleted fighters can be brought back, and after a crash the fight continues where it was.

## Behavior

**Window "Aktion"**
```
+-- Aktion ------------------------------------------------------- x -+
| [Schaden] [Heilen] [Zustand]                          [von Mira]    |
| Ziele (3)                          |                                |
| [Alle] [Gegner] [Charaktere]       |  [Zahl]  [Schaden zufügen]     |
| [ ] # Mira       TP 23/23          |                                |
| [x] # Goblin 1   TP 7/7    [voll]  |                                |
| [x] # Goblin 2   TP 7/7    [halb]  |                                |
| [x] # Ork        TP 15/15  [voll]  |                                |
+---------------------------------------------------------------------+
Right side for "Zustand":
| [Dauer in eigenen Zügen (leer = unbegrenzt)]                        |
| Gespeichert                              [Bearbeiten]               |
| [Gesegnet 10] [Vergiftet 3]                                         |
| Bei den Zielen                                                      |
| [Blind ✕] [Liegend ✕]                                              |
| Alle Zustände                                                       |
| [Betäubt] [Bewusstlos] ...                                          |
| [Eigener Zustand]                                                   |
| [Hinzufügen] [Speichern]                                            |
```
- Opened in three ways:
  - Alt+A: from whoever has the turn, "Schaden", nobody ticked. Does nothing while another window is open, or without fighters.
  - The crosshair icon between number and name of a fighter: from that fighter, "Schaden", nobody ticked.
  - "+ Zustand" of a fighter: from whoever has the turn, "Zustand", that fighter ticked. So one click on a condition is enough, as before. This replaces the old window for conditions.
- "von Mira" is the existing `sourceButton`.
- Targets are listed in turn order, with a square in the color of their group. A click anywhere on the row ticks it. Defeated fighters are gray but can be ticked.
- "Alle" and one button for each group with fighters (also "Keine", the group for fighters without one) tick everyone in it. If all of them are ticked already, they untick them. They skip defeated fighters, and in "Schaden" also the source, who can still be ticked by hand.
- "voll" is only visible for ticked fighters in "Schaden". Clicking changes it: voll, halb, doppelt, voll. Half is rounded down.
- In "Schaden" and "Heilen", fighters without HP show "keine TP" and cannot be ticked. Those ticked before in "Zustand" are skipped.
- The cursor is in "Zahl" when the window opens in "Schaden" or "Heilen", when changing to them, and again after every click on a target or group. Enter applies. The button says "Schaden zufügen" or "TP heilen".
- Applying without a number puts the cursor into "Zahl". Applying without a target changes "Ziele (0)" to a red "Wähle mindestens ein Ziel". The buttons are never disabled.
- Applying closes the window. Everything done with one click is **one** step for undo.
- The fields "Schaden" and "Heilen" in the list of fighters stay as they are, for a single target.

**Saved conditions**: name and duration, for all fights.
- "Speichern" saves the text in "Eigener Zustand" with the duration above. For "Vergiftet 3": type Vergiftet and 3. It applies nothing and leaves the window open. Empty name: the cursor goes into the field.
- The same name with the same duration is saved only once. The same name with another duration is a second entry. Order: as saved. Max. 40 characters.
- Clicking a saved one applies it with its duration. If the field for the duration is filled, that one counts.
- "Bearbeiten" shows a cross on each, and a click then deletes it. The button says "Fertig" meanwhile. Without saved conditions, both the title "Gespeichert" and the button are missing.

**Removing a condition from several**: "Bei den Zielen" lists every condition that at least one ticked fighter has, each name once. A click removes it from all ticked fighters and closes the window. Without any, the title is missing too. The cross on a condition in the list of fighters stays.

**Deleting fighters** can be undone with Alt+Z, "Verlauf" or the message. This counts for the trash can, Alt+Backspace and "Ja" when deleting a group.
- The fighter comes back at its old place, in its group, with HP and conditions. A deleted group comes back too.
- If it had the turn and nobody has moved on since, it gets the turn back. Otherwise whoever has the turn keeps it.
- It also works before the fight has started and for somebody at 0 HP. Those are still not listed in "Verlauf".
- "Nein" when deleting a group, and "Wirklich alles löschen?", cannot be undone.

**"Kämpfer- und Gruppenliste leeren"** opens the question "Wirklich alles löschen?" that Alt+Shift+Backspace already has.

**Recovery**: one second after the last change, the fight is written into its own file, with order, turn and round. "Speichern" and its files stay as they are. If a fight is still there when the app starts, it asks: "Der letzte Kampf ist noch da" / "<name>, Runde <n>", with "Wiederherstellen", "Verwerfen" and "Später (Esc)".
- "Später" keeps the file until there is something new in the app.
- The file is deleted when the fight is emptied, for example after "Kampf beenden".
- It also asks after closing the app normally in the middle of a fight. That is intended.

**HP flash**: when HP or temporary HP go down, the button with the HP turns light red, when they go up light green, and fades to white in about a second. Also when undoing. Not when a fighter appears, is loaded, gets its first HP, or scrolls into view.

**Messages**: a small dark box at the bottom above the bar, at the top while a window is open. It disappears after 6 seconds, errors stay until closed with "Schließen". At most 3, the oldest one goes first.

| When | Text | Button |
|---|---|---|
| "Aktion" with at least 2 targets | "Mira → 3 Kämpfer: 6–12 Schaden" | Rückgängig |
| somebody falls from above 0 to 0 HP by "Schaden" in the list or by "Aktion" | "Ork ist bei 0 TP", "Ork, Goblin 1 sind bei 0 TP" | Rückgängig |
| Undo | "Rückgängig gemacht: Mira → Ork: 12 Schaden, TP 3/15" | |
| Alt+Z without anything to undo | "Es gibt nichts rückgängig zu machen" | |
| Next turn | "Vergiftet ist vorbei: Goblin 1" | |
| Fighter deleted | "Ork entfernt", for a group "Goblins entfernt: 3 Kämpfer" | Rückgängig |
| Saved | "Gespeichert: encounter_1" | |
| Not saved | "Speichern fehlgeschlagen: ..." (error) | |
| Recovery file not written | "Automatische Sicherung fehlgeschlagen: ..." (error), once until it works again | |

If an "Aktion" with several targets also makes somebody fall, it is one message: "Mira → 3 Kämpfer: 12 Schaden. Bei 0 TP: Goblin 1, Goblin 2".

"Rückgängig" in a message is only visible while that action is the last one that can be undone, so it never takes back something else.

## Not included

- No dice, no automatic resistances or saving throws. Half and double are chosen by hand.
- No message for every single hit in the list: the flash shows it.
- No reminder for checks of "Konzentration". The user decided against it.
- No redo. No message for a new round.
- No moving of fighters in the turn order by hand. The user does not need it.
- More features are in `plans/reinforcements.md` and then `plans/fight-tools.md`.
- No sending of saved conditions to the Dungeon Master Manager.

## Decisions

- One window for everything on several fighters. A second one for conditions would have the same list of targets.
- Targets are remembered by `fighter.id`, not by `Fighter`: it is a data class, and its hash changes when it moves to another group.
- Deleting can be undone, unlike `plans/fight-log.md` says. Arrivals still cannot.
- Recovery is always on, although automation is optional otherwise: it changes nothing the user made and only asks.
- Messages are created where the user clicks, not in `FightLog` or `GroupManager`: loading and tests use those too.
- `Data.save` swallows errors and closes the window as if everything was saved. That is fixed here.

## Read first

- `Combat.kt`: complete. `combatOverlay`, `sourceButton`, `smallButton`, `amountField` are reused
- `FightLog.kt`: complete
- `FightLogOverlay.kt`: `describe`, and how it moves the focus after `combatOverlay`
- `App.kt`: `App`, `extraMenusPopup`, `currentFighterManagement`, the scrollbar in `fightersList`
- `Fighter.kt`: `paintListElement`. `Data.kt`: `paintSaveOverlay`, `save`, `loadTemplates`

## Steps

Each step compiles, is tested and gets its own commit.

- [x] 1. HP flash, and a helper for UI tests
  - Move `plans/UiDriver.kt.txt` to `composeApp/src/jvmTest/kotlin/de/luca/dnd_fight_manager_kmp/UiDriver.kt` (`git mv`). It is finished and tested with this version of Compose. Do not replace it by the one from the other app, which does not compile here.
  - Add to the recipe "Tests" in `AGENTS.md`: "Screens: `UiDriver` clicks by label and types, example `ActionTest`. `SHOTS=<folder> ./check.sh <TestClass>` saves the screenshots."
  - Change: `Combat.kt`
    - `internal fun hpChange(old: CombatStats, new: CombatStats): Int`: 0 if one of them has no `hp`, otherwise the difference of `hp + tempHp`.
    - `smallButton` gets the last-but-one parameter `background: Color = Color.White` (before `onClick`), used as `containerColor`.
    - In `combatLine`: `var previous by remember { mutableStateOf(stats) }`, `val flash = remember { Animatable(0f) }`, `var flashColor`. In `LaunchedEffect(stats)`: calculate `hpChange(previous, stats)`, set `previous = stats`. If it is not 0: set the color, `flash.snapTo(1f)`, `delay(150)`, `flash.animateTo(0f, tween(800))`. Set `previous` **before** the animation, because a second hit cancels the effect.
      If it is 0, do not touch the animation, except: a change of only the AC restarts the effect and would leave the color standing. So in that case call `flash.animateTo(0f, tween(300))`.
    - Background: `lerp(Color.White, flashColor, flash.value)`. Red `0xFFFF8A80`, green `0xFFA5D6A7`. The text is black while `flash.value > 0f`, because the orange and red text is unreadable on them.
  - Test: `CombatTest`: `hpChange` of 10+4 temporary to 10+1: -3. 10 to 15: 5. null to 20: 0. Only another AC: 0.
  - Test: new `ActionTest` with the `clear()` of `FightLogTest`. `UiDriver.run(content = { App(mutableStateOf("x")) })`: Ork with 20/20. `click("Zahl")`, `type("5")`, `press(Key.Enter)`, `waitForText("TP 15/20")`. The pixel 4 px left of `boundsOf("TP 15/20")` at half height is more red than green. After `delay(1500)` and `frames()` it is white (`0xFFFFFFFF`). It is white too directly after opening the app with a wounded fighter.
  - Check: `./check.sh ActionTest CombatTest`
  - Commit: "Flash hit points when they change"

- [x] 2. Several entries as one step for undo
  - Change: `FightLog.kt`
    ```kotlin
    class LogEntry(/* as before */, /** Entries of one click have the same number and are undone together. */ val action: Int = 0)

    // in FightLog
    fun asOneAction(block: () -> Unit)        // everything recorded inside gets the same number. try/finally
    val undoable: LogEntry?                   // as before: the last one with undo
    val undoableEvents: List<FightEvent>      // all entries with undo and the action of undoable, oldest first
    fun undo(): List<FightEvent>              // undoes those, newest first. Returns them oldest first, empty if there was nothing
    ```
    Every entry recorded outside of `asOneAction` gets a new number, starting at 1. Loaded entries keep 0; they have no `undo`. Read the events before removing the entries.
  - Change: `FightLogOverlay.kt`: `internal fun List<FightEvent>.describeAction(): String`
    - empty: "". One: `describe()`.
    - Several with the same `kind` (and the same `text` for conditions): `"<source> → 3 Kämpfer: <what>"`, without `"<source> → "` if none has a source. The source is the first that is not null.
      `<what>`: "12 Schaden", or "6–12 Schaden" for different amounts (smallest, en dash, largest). "5 geheilt" in the same way. "Vergiftet (3 Züge)" as in `describe`. "nicht mehr Vergiftet" for `CONDITION_REMOVED`.
    - Several `LEFT`: "3 Kämpfer verlassen den Kampf".
    - Anything else: "3 Änderungen".
    - The button "Rückgängig: ..." uses `FightLog.undoableEvents.describeAction()`.
  - Test: `FightLogTest`
    - Damage 12, 6 and 12 to three fighters in `asOneAction`: 3 entries, "Mira → 3 Kämpfer: 6–12 Schaden". One `undo` restores all and returns 3 events. A hit before it is still there and needs a second `undo`.
    - The same goblin hit twice in one action, 7 HP, damage 3 and 3: after `undo` 7 HP.
    - An exception in `asOneAction`: the next entry has its own number.
  - Check: `./check.sh FightLogTest`
  - Commit: "Undo everything from one click together"

- [ ] 3. Messages
  - New: `Notices.kt`
    ```kotlin
    class Notice(val text: String, val isError: Boolean, val action: Int?) { val id = Uuid.random() }

    object Notices {
        val all: List<Notice>                 // mutableStateListOf, oldest first, at most 3
        fun show(text: String, isError: Boolean = false, action: Int? = null)
        fun close(notice: Notice)
        fun clear()
    }

    fun undoWithNotice()                      // FightLog.undo(), closes notices with an action that is gone, shows the result
    fun showFallen(fallen: List<Fighter>)     // nothing for an empty list. action = FightLog.undoable?.action
    fun advanceTurn()                         // GroupManager.nextTurn() and the message about conditions that ended
    @Composable fun noticeHost()
    ```
  - `advanceTurn`: before `nextTurn()`, collect every fighter with its conditions where `remaining(isTurnOver) > 0`. Afterwards, those with `remaining == 0` have ended. `isTurnOver` is `index < GroupManager.currentIndex`, calculated each time. Skip defeated fighters. Text: "Vergiftet ist vorbei: Goblin 1". Several are joined with ", ": "Vergiftet ist vorbei: Goblin 1, Blind ist vorbei: Ork".
  - `noticeHost`: last child inside `CompositionLocalProvider` in `App`, so it is above the overlay. `Box(Modifier.fillMaxSize().padding(...))` without any click modifier, or it blocks the app. `BottomCenter` with 70 dp distance, `TopCenter` with 5 dp while `Overlay.isActive`. Boxes max. 480 dp wide, `Color(0xFF323232)`, white text, max. 3 lines. Errors `Color(0xFFB00020)`. For each `key(notice.id)`: `LaunchedEffect(Unit) { if(!notice.isError) { delay(6000); Notices.close(notice) } }`.
  - The button "Rückgängig" is shown if `notice.action != null && FightLog.undoable?.action == notice.action`. It calls `undoWithNotice()`. After clicking it or "Schließen", call `menuFocusRequester.requestFocus()` unless an overlay is open: the focus disappears with the button and no shortcut works anymore.
  - Call sites:
    - `App.kt`: Alt+Z calls `undoWithNotice()`. Both `GroupManager.nextTurn()` in `currentFighterManagement` become `advanceTurn()`.
    - `FightLogOverlay.kt`: the undo button calls `undoWithNotice()`.
    - `Combat.kt`, `use` in `combatLine`: `showFallen` if `hp` was above 0 and is 0 now.
    - `App.kt`, "Clear all" in `extraMenusPopup`: call `Overlay.showDeleteEverythingOverlay()` instead of deleting.
    - `Data.kt`: `save` returns `Boolean`. It calls `Notices.show` for both results. At the end of `use { out -> ... }`: `if(out.checkError()) throw IOException("Die Datei konnte nicht geschrieben werden")`, because `PrintWriter` reports no errors by itself. In `paintSaveOverlay` the code for Enter and for the button is the same twice: make it one local function that sets `currentListName` and closes only if `save` returned true.
    - Search `grep -rn "nextTurn()\|FightLog.undo()" composeApp/src/jvmMain`: only `Notices.kt` and the definitions are left.
  - Add `Notices.clear()` to the `clear()` of `ActionTest`, `CombatTest`, `EndFightTest`, `FightInboxTest`, `FightLogTest` and `InitiativeTest`.
  - Test: new `NoticeTest`
    - "Blind" for 1 turn on A, who has the turn: `advanceTurn` gives "Blind ist vorbei: A". A second `advanceTurn` gives nothing new. A defeated fighter: nothing.
    - 4 messages: the first one is gone.
    - `UiDriver`: `click("Extra Funktionen")`, `clickLast("Kämpfer- und Gruppenliste leeren")`: "Wirklich alles löschen?" is shown and the fighters are still there.
    - `Data.save("a/b")` (the folder does not exist) returns false and shows an error. `Data.save("ok")` returns true.
    - `UiDriver`: Ork with 5 HP, 9 damage: "Ork ist bei 0 TP". `clickLast("Rückgängig")`: "TP 5/5", and "Rückgängig gemacht" is shown. Then `press(Key.F, alt = true)` adds a fighter, which proves that the shortcuts still work.
    - `UiDriver`: Ork falls, then 3 damage to A: "Rückgängig" is not shown anymore.
  - Check: `./check.sh NoticeTest FightLogTest`
  - Commit: "Show messages for undo, falling and saving"

- [ ] 4. Window for damage and healing
  - New: `ActionOverlay.kt`
    ```kotlin
    enum class ActionMode(val label: String) { DAMAGE("Schaden"), HEAL("Heilen"), CONDITION("Zustand") }

    enum class Share(val label: String) { FULL("voll"), HALF("halb"), DOUBLE("doppelt");
        fun of(amount: Int): Int              // amount, amount / 2, amount * 2
        val next: Share }

    /** All in one step for undo. Healing ignores the shares. Skips fighters without HP or no longer in the fight. */
    fun applyAmount(mode: ActionMode, source: Fighter?, amount: Int, targets: List<Pair<Fighter, Share>>)

    fun showActionOverlay(source: Fighter?, mode: ActionMode = ActionMode.DAMAGE, targets: List<Fighter> = emptyList())
    ```
  - `applyAmount` uses `FightLog.changeStats` in `asOneAction`, with `CombatStats.damage` and `heal`, then shows the message from the table. Events for the text: `FightLog.undoableEvents`, but only if something was recorded (compare `FightLog.entries.size` before and after).
  - State in the window: `mutableStateMapOf<Uuid, Share>()` for the ticked fighters. Read the fighters from `GroupManager.fighters` each time, because they can change while the window is open.
  - Groups: `GroupManager.fighters.map { it.group.value }.distinctBy { it.uuid.value }`. Compare groups by `uuid.value`.
  - Layout: `combatOverlay` gets the parameter `width: Dp = 520.dp`, here 740 dp. Below the row with modes: `Row(Modifier.weight(1f, fill = false))` with two columns, left `weight(1f)`, right 320 dp. The list on the left is a `LazyColumn` with `weight(1f, fill = false)`, rows 36 dp high, with a visible scrollbar like in `fightersList`. The buttons for groups are in a `FlowRow` with `heightIn(max = 66.dp)` that scrolls. The button of the active mode is filled (`Button`), the others are `smallButton`.
    Space in the default window: 563 dp, minus 40 padding, 58 title, 38 modes leaves 427 dp for both columns.
  - Make `sourceButton`, `smallButton`, `amountField` in `Combat.kt` internal. `amountField` gets `onEscape: () -> Unit = { menuFocusRequester.requestFocus() }`. The window passes `Overlay::closeOverlay`, or Esc would need two presses.
  - Focus on "Zahl": like `showFightLogOverlay` with `withFrameNanos {}`, in `LaunchedEffect(mode)`, not for `CONDITION`.
  - In this step "Zustand" is not offered yet: list the modes `DAMAGE, HEAL`.
  - Icon: `Fighter.kt`, `IconButton` between the number and the name, `Icons.Default.GpsFixed`, `contentDescription = "Aktion"`, without extra padding. Not next to the trash can.
  - Shortcut Alt+A: recipe in `AGENTS.md`. "Schaden oder Zustand für mehrere". Only if `!Overlay.isActive`.
  - Test: `ActionTest`
    - `Share`: 13 gives 13, 6, 26. 1 gives 0 for half.
    - `applyAmount`: damage 13 from Mira to A full (20/20), B half (20/20), C without HP: 7, 14, unchanged. One undo restores all. Message "Mira → 2 Kämpfer: 6–13 Schaden". One target that survives: no message.
    - Healing 5 with `DOUBLE`: 5.
    - `UiDriver`: group "Goblins" with 2 goblins 7/7, Mira 20/20 has the turn. `press(Key.A, alt = true)`, `clickLast("Goblins")`, "Ziele (2)" is shown. `clickLast("voll")`, `type("7")`, `press(Key.Enter)`. One goblin 0, the other 4, Mira 20. Take a `screenshot`.
      (`clickLast`, because the list of fighters behind the window contains the same labels.)
    - `UiDriver`: Enter without a target: "Wähle mindestens ein Ziel", the window is still open.
  - Look at screenshots (`SHOTS=<folder> ./check.sh ActionTest`) with 3 and with 20 fighters in 6 groups: the button for applying is completely visible.
  - Check: `./check.sh ActionTest CombatTest`
  - Commit: "Damage and heal several fighters at once"

- [ ] 5. Conditions for several fighters
  - Change: `ActionOverlay.kt`: mode `CONDITION` with the right side from the sketch, still without "Gespeichert" and "Speichern".
    `fun applyCondition(name: String, turns: Int?, source: Fighter?, targets: List<Fighter>)`: trims, ignores an empty name, uses `FightLog.addCondition` in `asOneAction`. Calculate `isTurnOver` for **each** target, as `showConditionOverlay` does now, or the duration is wrong for those who had their turn.
  - The conditions are between the field for the duration and the one for the own name, in a column with `weight(1f, fill = false)` that scrolls, with a visible scrollbar. Both fields stay visible.
  - "Bei den Zielen": at the top of that scrolling column. Only conditions with `remaining` null or at least 0, like in `combatLine`.
    `fun removeConditionFromAll(name: String, targets: List<Fighter>)`: `FightLog.removeCondition` for each condition with this name, in `asOneAction`, and the message for at least 2 fighters.
  - "+ Zustand" in `combatLine` calls `showActionOverlay(FightLog.currentFighter, ActionMode.CONDITION, listOf(fighter))`. Remove `showConditionOverlay`. Move `CONDITIONS` and `optionalNumberField` as internal where they are needed. If `Source` in `Combat.kt` is still used by `combatLine`, it stays.
  - "Hinzufügen" is not disabled for an empty name: it moves the cursor into the field.
  - Test: `ActionTest`
    - A, B, C, B has the turn. "Blind" for 2 turns to all: `remaining` is 2 for each. One undo removes all three. The message is "B → 3 Kämpfer: Blind (2 Züge)".
    - `UiDriver`: `click("+ Zustand")`, `clickLast("Blind")`: only that fighter is blind and the window is closed.
    - `UiDriver`: own condition by typing and Enter, two targets.
    - "Blind" on A and B with different durations, not on C: `removeConditionFromAll` on all three gives "2 Kämpfer: nicht mehr Blind". One undo restores both durations.
  - Check: `./check.sh ActionTest CombatTest`
  - Commit: "Add and remove conditions of several fighters at once"

- [ ] 6. Saved conditions
  - New: `SavedConditions.kt`
    ```kotlin
    data class SavedCondition(val name: String, val turns: Int?)

    object SavedConditions {
        var all: List<SavedCondition>? by mutableStateOf(null)   // null: not loaded, or not readable. private set
        suspend fun load()
        suspend fun add(condition: SavedCondition)
        suspend fun remove(condition: SavedCondition)
    }
    ```
  - File: `conditions.txt` in the folder `global_settings`, next to `templates.txt`. One line each: name with `URLEncoder`, `:`, turns or empty. Lines that cannot be read are skipped. A missing file is an empty list.
  - Read and write in `withContext(Dispatchers.IO)`, one after another (`Mutex`). Write a temporary file in the same folder, then `Files.move` with `REPLACE_EXISTING` and `ATOMIC_MOVE`. Change `all` only after writing succeeded.
  - An `IOException` when loading: message "Gespeicherte Zustände konnten nicht gelesen werden" (error), `all` stays null, and `add` then writes nothing, or it would replace the file. When writing: "Speichern fehlgeschlagen: ...".
  - Load in `App` in a `LaunchedEffect(Unit)`. Save with `LocalAppScope.current`, not with `rememberCoroutineScope()`, which ends with the window.
  - The button of a saved condition: "Vergiftet 3", without a limit only the name. In "Bearbeiten": "Vergiftet 3 ✕".
  - README: one line each for actions, saved conditions and messages below "Features", and Alt+A in the table.
  - Test: new `SavedConditionsTest`: `Von; Hexe,: 50%` without a limit and "Vergiftet" 3 arrive unchanged after `load`. Twice the same: one entry. "Vergiftet" 10: a second one. A damaged line between two good ones is skipped. Delete the file before and after.
  - Test: `ActionTest`, `UiDriver`: type "Gesegnet", duration 10, `clickLast("Speichern")`, "Gesegnet 10" is shown, `clickLast` on it: `remaining` is 10. With 2 in the field for the duration: 2.
    ("Speichern" also exists in the top bar behind the window, `clickLast` finds the right one.)
  - Take a screenshot with 12 saved conditions: both fields and buttons are visible.
  - Check: `./check.sh`
  - Commit: "Save conditions that are used often"

- [ ] 7. Undo for deleted fighters
  - Three bugs are fixed on the way. The first two were reproduced:
    1. The last one in the list has the turn and is deleted: nobody has the turn, and Alt+Backspace or Alt+C then crashes the app (`IndexOutOfBoundsException` in `extraMenusPopup`).
    2. Choosing another group moves the fighter to the end of the list, and the turn may go to somebody else.
    3. "Nein" when deleting a group does the same with its fighters.
  - Change: `Group.kt`, `GroupManager.kt`, `Fighter.kt`
    - `fightersAdd` and `fightersRemove` set `fighters.value` instead of replacing the state, or changes stay unnoticed by the UI and by step 8.
    - `Fighter`: the default of `group` becomes `mutableStateOf(GroupManager.freeGroup.value)`. Today it is the state of `freeGroup` itself, and setting `group.value` would replace the free group.
    - `GroupManager.transferFighter` and `Group.transferFighterToFreeGroup`: remove from one group, add to the other, `fighter.group.value = <new group>`. Do **not** touch `GroupManager.fighters`, `currentIndex` or call `deleteFighter`/`addFighter`.
    - `Group.restoreFighter(fighter: Fighter, indexInGroup: Int, indexInFight: Int)`: inserts in both lists, with `coerceIn(0, size)`. Raises `currentIndex` if `indexInFight <= currentIndex`, so the turn stays.
    - `GroupManager.restoreGroup(group: Group, index: Int)`.
  - Change: `FightLog.kt`
    - `LogEntry` gets the last parameter `val isHidden: Boolean = false`. `entries` returns only those that are not hidden, so "Verlauf", saving, sending and `hasStarted` need no change. `undoable`, `undoableEvents` and `undo` use all.
    - `fun delete(fighter: Fighter)` replaces `left`. It remembers the index in the group, in the fight and of the group, `currentIndex`, `currentRound` and whether it had the turn. Then `group.value.deleteFighter(fighter)`. If `currentIndex` is now behind the end and the list is not empty: `currentIndex = 0`, `currentRound++`.
    - Always adds an entry `LEFT` with undo. It is hidden in the cases where `left` recorded nothing: not started, 0 HP, just joined. For just joined, the `JOINED` entry is removed as before, and undo puts it back.
    - Undo: if the group is missing in `GroupManager.groups` and is not the free group (compare `uuid.value`), `restoreGroup`. Then `restoreFighter`. If it had the turn, and `currentIndex` and `currentRound` are still those from right after the deletion, set both back.
  - Call sites, each followed by the message from the table: trash can in `Fighter.kt`; `deleteCurrentFighter` in `App.kt` with `getOrNull(currentIndex)`, the same for `copyCurrentFighter`; "Ja" in `Overlay.deleteGroupPopup`: `asOneAction { group.fighters.value.forEach(FightLog::delete) }`, then `GroupManager.deleteGroupWithAllFighters(group)`. Read the number of fighters before. The other call in `showAllGroupsOverlay` is only for empty groups: remove its `forEach(FightLog::left)`.
  - `GroupManager.deleteEverything` and `Group.deleteAllFighters` stay as they are.
  - Test: `FightLogTest`. Change `left` to `delete` in the existing tests. The expected values stay the same.
    - A, B, C, B has the turn. Delete A, undo: A, B, C, B has the turn. Delete B: C has the turn. Undo: B has it. Delete B, `nextTurn`, undo: the turn stays where it is.
    - A, B in round 1, B has the turn, delete B: A in round 2. Undo: B in round 1.
    - Damage 5 to Ork, delete, undo twice: Ork is back with full HP.
    - Before the start: `entries` is empty, `hasStarted` is false, undo brings the fighter back.
    - A group of 3 among others, deleted: one undo restores group, order and turn. Also if the first of them had the turn.
    - `transferFighter` of A in A, B, C: the order stays, A has the turn, and `GroupManager.freeGroup.value` is still the same group.
  - Test: `ActionTest`, `UiDriver`: A, B, B has the turn. Alt+Delete twice, then Alt+Delete on the empty list, Alt+F still adds a fighter. `clickLast("Rückgängig")` after a deletion brings it back.
  - Check: `./check.sh`
  - Commit: "Bring back deleted fighters with undo"

- [ ] 8. Continue after a crash
  - Change: `Data.kt`, without changing the files of "Speichern"
    - `internal fun fightAsText(extraLines: List<String> = emptyList()): String` with the code from `save`, the extra lines directly before `Notepad:`. `save` writes this text.
    - `internal fun parseFight(lines: List<String>): MutableList<Group>` with the code from `load`. `load` calls it.
    - Move the code behind the click in `paintLoadOverlay` into `internal fun showLoaded(groups: MutableList<Group>, name: String)`. Keep its order: `deleteEverything` comes after reading.
  - New: `Recovery.kt`: `class Recovery(private val file: Path = <global_settings>/recovery.txt)`
    - Extra lines, both without `;;`:
      `Turn:<currentIndex>,<currentRound>,<list name>,<campaignPath or empty>`, texts with `URLEncoder`.
      `Order:2,0,1`: for each fighter in turn order its position in the file (free group first, then the groups).
    - `internal fun text(): String?`: null if there are no fighters, no groups and the notepad is blank.
    - `suspend fun run()`: `snapshotFlow(::text).collectLatest { delay(1000); ... }`. Writes with the atomic function from step 6, moved to `Data.kt`. On null, deletes the file, but only if `run` has seen a fight before. Otherwise an empty app at the start would delete it. An `IOException` shows the message once until writing works again.
    - `suspend fun offer()`: reads the file in `Dispatchers.IO`, shows the question and returns without waiting for the answer. The text stays in memory for "Wiederherstellen". The question goes into `Overlay.kt` as `showRecoveryOverlay`, built with `showQuestionOverlay`.
    - `internal fun restore(lines: List<String>)`: `parseFight`, `showLoaded`, then the order, `campaignPath`, round and turn.
      Conditions are loaded as if it were round 1. Afterwards replace each: `conditionFor(name, lastRound, isTurnOver = index < currentIndex)` with the restored round, or they last too long or too short.
      The `Log:` line contains the round of the log: `FightLog.restore` gets the parameter `currentRound: Int = 1`, `roundOffset = savedRound - currentRound`.
      Look for `Turn:` and `Order:` only above `Notepad:`. If `Order:` does not contain every position exactly once, keep the order of the file.
    - Any exception while restoring: `GroupManager.deleteEverything()`, `GroupManager.fighters.clear()`, `FightLog.clear()`, move the file to `recovery-damaged.txt`, message "Der letzte Kampf konnte nicht gelesen werden" (error).
  - Change: `App.kt`: `fun App(title: MutableState<String>, recovery: Recovery? = null)`. One `LaunchedEffect(Unit)`: `recovery?.offer()`, `launch { recovery?.run() }`, then `FightInbox().run()`, so a waiting fight does not come before the question. `main.kt` passes one `Recovery()`, created outside of the composable. Tests that open `App` do not pass it, or a fight from one test shows the question in the next.
  - README: one line.
  - Test: new `RecoveryTest` with a file in a temporary folder
    - Two groups, order C, A, B (different from the order of the groups), B has the turn in round 4, A has "Blind" with 2 left, B "Taub" with 1 left, one entry in the log, notes with the line `Turn:9`. `text()`, clear everything, `restore`: all of it is the same, also both remaining times and `FightLog.round`.
    - The same with a fight that was loaded in round 6 of the log before.
    - `Data.save` writes the same as before this step: compare with a fixed text without `Turn:`.
    - `UiDriver` with `App(..., recovery)`: add a fighter, after `delay(1500)` the file exists. A second `UiDriver` with an empty app shows the question. `clickLast("Wiederherstellen")` shows the fighter. "Verwerfen" deletes the file. "Später (Esc)" keeps it, also after 1.5 seconds.
    - A damaged file: message, and `recovery-damaged.txt` exists.
  - Check: `./check.sh`
  - Commit: "Offer the last fight after a crash"

- [ ] 9. Continue a saved fight
  - "Laden" of a fight that was saved in the middle asks: "<name>" / "Gespeichert in Runde 4, Goblin 2 ist am Zug", with "Fortsetzen", "Von vorn" and "Abbrechen (Esc)". Nothing is replaced before the answer.
    - "Fortsetzen": order, round, turn, remaining times and round of the log as when saving.
    - "Von vorn": round 1 as today, but in the saved order. HP and conditions stay as saved, as today.
    - Files without these lines, or saved in round 1 at the first fighter, load without a question.
  - Change: `Data.save` passes the lines `Turn:` and `Order:` from step 8 to `fightAsText`, but only if `currentRound > 1`, `currentIndex > 0` or the order differs from the one in the file. Otherwise the file looks exactly as before. Older versions skip both lines.
  - Change: move reading and applying these lines from `Recovery.restore` to `Data.kt`, so both use the same code, with a parameter for "Von vorn". `campaignPath` is restored in both cases.
  - The question goes into `Overlay.kt`, built with `showQuestionOverlay`. Read the file before showing it.
  - Test: `RecoveryTest`: the first case of step 8 with `Data.save` instead of `text()`, once continued, once from the start (round 1, order C, A, B, first one has the turn). `FightLogTest.saveWithoutEntriesLooksAsBeforeAndClearsExistingLogOnLoad` and `InitiativeTest.savesWithRulesAndBonusStillLoad` pass unchanged. Adapt the comparison from step 8 to the new lines.
  - Test: `UiDriver`: save in round 3, Alt+L, click the file, `clickLast("Fortsetzen")`.
  - Check: `./check.sh`
  - Commit: "Continue saved fights where they stopped"

## Risks

- `FightLog` stays the only place that changes HP and conditions: `grep -rnE "(stats|conditions)\.value (=|-=|\+=)" composeApp/src/jvmMain` finds only `FightLog.kt`.
- The box with messages must not take clicks from the list below it.
- Two open windows of the app (started twice) write the same recovery file. The last change counts.
- Shortcuts stop working if the focus is lost. Test one after closing each new window or button.

## Done when

- [ ] `./check.sh` passes
- [ ] Click through by the user, in the default window size:
  1. Alt+A, tick a group, one of them "halb", number, Enter. "Rückgängig" in the message.
  2. The crosshair of somebody who does not have the turn: the log names the right one.
  3. "+ Zustand" for one, then for three. Save a condition and use it again after restarting the app.
  4. Next turn until a condition ends. Remove a condition from three at once.
  5. Delete a fighter and a whole group, take both back.
  6. Save in round 3, load it, "Fortsetzen".
  7. End the app in the middle of a fight, start it again, "Wiederherstellen": order, turn and conditions are right.
