# Actions on several fighters, saved conditions, messages

Status: planned
Branch: `fight-actions`, created from `master` (contains the finished `fight-log`)
Other app: not affected, it can stay on `master`. `plans/reinforcements.md` comes after this plan.

## Goal

One window applies damage, healing or a condition from one fighter to any number of others, with half damage for those who made their saving throw. Conditions that are used often can be saved. HP flash green or red when they change, and short messages say what happened, with a button to take it back.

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

**HP flash**: when HP or temporary HP go down, the button with the HP turns light red, when they go up light green, and fades to white in about a second. Also when undoing. Not when a fighter appears, is loaded, gets its first HP, or scrolls into view.

**Messages**: a small dark box at the bottom above the bar, at the top while a window is open. It disappears after 6 seconds, errors stay until closed with "Schließen". At most 3, the oldest one goes first.

| When | Text | Button |
|---|---|---|
| "Aktion" with at least 2 targets | "Mira → 3 Kämpfer: 6–12 Schaden" | Rückgängig |
| somebody falls from above 0 to 0 HP by "Schaden" in the list or by "Aktion" | "Ork ist bei 0 TP", "Ork, Goblin 1 sind bei 0 TP" | Rückgängig |
| Undo | "Rückgängig gemacht: Mira → Ork: 12 Schaden, TP 3/15" | |
| Alt+Z without anything to undo | "Es gibt nichts rückgängig zu machen" | |
| Next turn | "Vergiftet ist vorbei: Goblin 1" | |
| Saved | "Gespeichert: encounter_1" | |
| Not saved | "Speichern fehlgeschlagen: ..." (error) | |

If an "Aktion" with several targets also makes somebody fall, it is one message: "Mira → 3 Kämpfer: 12 Schaden. Bei 0 TP: Goblin 1, Goblin 2".

"Rückgängig" in a message is only visible while that action is the last one that can be undone, so it never takes back something else.

## Not included

- No dice, no automatic resistances or saving throws. Half and double are chosen by hand.
- No message for every single hit in the list: the flash shows it.
- No redo. No message for a new round.
- No sending of saved conditions to the Dungeon Master Manager.

## Decisions

- One window for everything on several fighters. A second one for conditions would have the same list of targets.
- Targets are remembered by `fighter.id`, not by `Fighter`: it is a data class, and its hash changes when it moves to another group.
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

- [ ] 1. HP flash, and a helper for UI tests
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

- [ ] 2. Several entries as one step for undo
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
      `<what>`: "12 Schaden", or "6–12 Schaden" for different amounts (smallest, en dash, largest). "5 geheilt" in the same way. "Vergiftet (3 Züge)" as in `describe`.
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
    - `Data.kt`: `save` returns `Boolean`. It calls `Notices.show` for both results. At the end of `use { out -> ... }`: `if(out.checkError()) throw IOException("Die Datei konnte nicht geschrieben werden")`, because `PrintWriter` reports no errors by itself. In `paintSaveOverlay` the code for Enter and for the button is the same twice: make it one local function that sets `currentListName` and closes only if `save` returned true.
    - Search `grep -rn "nextTurn()\|FightLog.undo()" composeApp/src/jvmMain`: only `Notices.kt` and the definitions are left.
  - Add `Notices.clear()` to the `clear()` of `ActionTest`, `CombatTest`, `EndFightTest`, `FightInboxTest`, `FightLogTest` and `InitiativeTest`.
  - Test: new `NoticeTest`
    - "Blind" for 1 turn on A, who has the turn: `advanceTurn` gives "Blind ist vorbei: A". A second `advanceTurn` gives nothing new. A defeated fighter: nothing.
    - 4 messages: the first one is gone.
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
  - "+ Zustand" in `combatLine` calls `showActionOverlay(FightLog.currentFighter, ActionMode.CONDITION, listOf(fighter))`. Remove `showConditionOverlay`. Move `CONDITIONS` and `optionalNumberField` as internal where they are needed. If `Source` in `Combat.kt` is still used by `combatLine`, it stays.
  - "Hinzufügen" is not disabled for an empty name: it moves the cursor into the field.
  - Test: `ActionTest`
    - A, B, C, B has the turn. "Blind" for 2 turns to all: `remaining` is 2 for each. One undo removes all three. The message is "B → 3 Kämpfer: Blind (2 Züge)".
    - `UiDriver`: `click("+ Zustand")`, `clickLast("Blind")`: only that fighter is blind and the window is closed.
    - `UiDriver`: own condition by typing and Enter, two targets.
  - Check: `./check.sh ActionTest CombatTest`
  - Commit: "Add conditions to several fighters at once"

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

## Ideas (not agreed, do not build)

- Bring back a deleted fighter with undo. Today the trash can and Alt+Backspace are final.
- Damage to somebody with "Konzentration": message "Mira: Konzentration prüfen, SG 10".
- Remove one condition from several fighters.
- Save the fight by itself every turn, to restore it after a crash.
- "Kämpfer- und Gruppenliste leeren" in "Extra Funktionen" asks no question, unlike Alt+Shift+Backspace.

## Risks

- `FightLog` stays the only place that changes HP and conditions: `grep -rnE "(stats|conditions)\.value (=|-=|\+=)" composeApp/src/jvmMain` finds only `FightLog.kt`.
- The box with messages must not take clicks from the list below it.
- Shortcuts stop working if the focus is lost. Test one after closing each new window or button.

## Done when

- [ ] `./check.sh` passes
- [ ] Click through by the user, in the default window size:
  1. Alt+A, tick a group, one of them "halb", number, Enter. "Rückgängig" in the message.
  2. The crosshair of somebody who does not have the turn: the log names the right one.
  3. "+ Zustand" for one, then for three. Save a condition and use it again after restarting the app.
  4. Next turn until a condition ends.
