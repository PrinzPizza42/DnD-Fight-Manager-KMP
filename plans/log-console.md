# Fight log like a console, also as its own window

Status: planned
Branch: `log-console`, created from `condition-effects` after all its steps are done
Other app: not affected

## Goal

"Verlauf" looks like the combat log of Baldur's Gate 3: dark, compact, with colored damage and healing, newest at the bottom. It can stay open in its own window during the fight.

## Behavior

```
 Verlauf                               [⤢] [X]
 +--------------------------------------------+
 | -- Runde 1 --                              |
 | Mira → Goblin 1: 7 Schaden, TP 5/12        |
 | Mira → Goblin 2: 12 Schaden, gefallen      |
 | -- Runde 2 --                              |
 | Notiz: Die Brücke brennt                   |
 +--------------------------------------------+
 [Notiz zu Runde 2                ] [Hinzufügen]
 [Rückgängig: Notiz: Die Brücke brennt        ]
```

- Alt+R and "Verlauf und Rundennotiz" open it as before, with the cursor in the note.
- The button with the arrows closes it and opens the window "Verlauf", 520 x 600 dp. If that window is already open, it comes to the front. There is only one.
- In the window, a new note is added and the field stays focused for the next one. In the popup, "Hinzufügen" closes it as before.
- Closing the window only closes it. It does not open the popup again.
- New entries appear at the bottom at once. Whoever has scrolled up stays there.

## Not included

- The texts of the log do not change, and neither does the log in the Dungeon Master Manager.
- No filters, no search. No entries for the beginning of a turn: that is noise.
- The shortcuts of the main window do not work in the log window. "Rückgängig" is there as a button.

## Decisions

- Colors are laid over the text of `describe()`, so both can never differ.
- `reverseLayout` instead of scrolling by code: the newest entry stays visible by itself.

## Read first

- `FightLogOverlay.kt`: complete. `CustomWindow.kt`, `WindowManager.kt`: complete
- `App.kt`: `notepadPopUp`, only for `openAsWindowIconButton`. `FightInbox.kt`: `bringToFront`

## Steps

- [x] 1. The look
  - Change: `FightLogOverlay.kt`: `internal fun FightEvent.describeStyled(): AnnotatedString`: append `describe()`, then `addStyle` for the parts, found with `indexOf` from the end of the previous part, in this order: `source`, `fighter`, then depending on the kind. A part that is not found gets no style.
    - Names: bold `0xFFF5F5F4`. "<amount> Schaden" and "gefallen" (bold): `0xFFF87171`. "<amount> geheilt": `0xFF4ADE80`. Name of the condition: `0xFFC4B5FD`. A note completely: `0xFFFCD34D`. The rest: `0xFFD6D3D1`.
  - `internal fun fightLogConsole(modifier: Modifier)`: a box with the background `0xFF1C1917`, `RoundedCornerShape(6.dp)`, 10 dp padding, text `FontFamily.Monospace`, 13 sp, line height 18 sp. Round lines "── Runde 3 ──" in `0xFFD6B36A`. Empty: "Noch nichts passiert" in `0xFFA8A29E`.
  - Build one flat list: rounds ascending, in each the line of the round and its entries in order. Show it with `LazyColumn(reverseLayout = true)` and `items(rows.asReversed())` **without keys**: with keys, new entries stay hidden below. `VerticalScrollbar(..., reverseLayout = true)`, style copied from `fightersList`, colors light gray. Both were tested with 50 entries.
  - The popup uses it with `heightIn(max = 300.dp)`. The note moves below it, as in the sketch.
  - Test: `FightLogTest`: for all events of `describeFormatsEveryEventKind`, `describeStyled().text == describe()`. Fighter "5" who takes 5 damage from "Schaden": no exception, the text is the same. `UiDriver` with 60 entries in 3 rounds: the last one is shown, then add another one: it is shown. Screenshot.
  - Check: `./check.sh FightLogTest`, then `./check.sh`
  - Commit: "Show the fight log like a console"

- [x] 2. Its own window
  - Change: `CustomWindow` gets `size: DpSize = DpSize(800.dp, 600.dp)` and passes one `WindowState(size = size)` to `Window`, stored as a field. `WindowManager.openNewWindow` gets the same parameter, last. 800 x 600 is the size the windows have today.
  - Change: `FightLogOverlay.kt`: move everything below the title into `internal fun ColumnScope.fightLogContent(isWindow: Boolean, onNoteAdded: () -> Unit)`. The console gets `Modifier.weight(1f)` in the window.
  - `internal fun openFightLogWindow()`: remember the `CustomWindow` in a private variable. If it is still in `WindowManager.windowList`, bring it to the front by its title like `bringToFront`, otherwise open it with `onCloseRequest = {}` and the title "Verlauf".
  - **Outside of `App` there is no `LocalAppScope`** and no window for `Overlay`. Do not use either in `fightLogContent`.
  - `combatOverlay` has no place for the button in its title row: add the parameter `actions: @Composable () -> Unit = {}`, shown before the X.
  - Test: `UiDriver` with `fightLogContent(true) {}` in a column and without `App`: type a note, Enter: the entry is there, the field is empty, a second note works. In `App`: Alt+R, click "Open as window": `Overlay.isActive` is false and `WindowManager.windowList` contains one window with the title "Verlauf"; a second time: still one. Remove it at the end of the test, also if it fails.
  - README: one line.
  - Check: `./check.sh FightLogTest`, then `./check.sh`
  - Commit: "Open the fight log in its own window"

## Risks

- The real window is not tested by `UiDriver`. The user has to look at it.

## Done when

- [x] `./check.sh` passes
- [ ] Click through by the user: open the window, cause damage in the main window, watch it appear, add a note, scroll up, close and open it again.
