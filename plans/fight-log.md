# Record what happens each round

Status: planned
Branch: `fight-log`, created from `fight-teams` after **all** steps of `plans/fight-teams.md` are done in both repos. Both plans change `Exchange.kt`, `fightResult` and the log.
Other app: `Dungeon-Master-Manager/plans/fight-log.md`. **This plan goes first.** Step 1 changes a file in both repos.

## Goal

The app remembers what happens in a fight, with round and author: damage, healing, conditions, arrivals and short notes. It can be looked at and undone here. When the fight ends, it is sent along and the log in the Dungeon Master Manager lists it.

## Behavior

**Recorded automatically**
- "Schaden" and "Heilen", also with Enter: the typed number and the HP afterwards
- HP changed in "Werte von ...": the new HP
- a condition that was added, with its duration, and one that was removed by hand
- fighters that join or leave after the fight has started. It has started in round 2, or if it is not the first fighter's turn, or if there is any entry.
  - Leaving is not recorded for someone at 0 HP: they have fallen already.
  - Somebody who joined and is removed again without any other entry leaves no trace.

**Who did it**: whoever has the turn, unless another one is chosen.
- Behind "Heilen" there is a button "von Mira", but only while a number is typed. It opens a list of all fighters and "Niemand" (for traps or falling). After "Schaden" or "Heilen" it is reset.
- The window for conditions has the same button above the list.
- "Werte von ..." and removing a condition have no author.

**Window "Verlauf"**: Alt+R, or "Verlauf und Rundennotiz" in "Extra Funktionen"
```
+-- Verlauf ------------------------------------------ x -+
| [Notiz zu Runde 3                    ] [Hinzufügen]     |
| [Rückgängig: Boss, 12 Schaden]                          |
| Runde 3                                                 |
|   Notiz: Die Brücke stürzt ein                          |
| Runde 2                                                 |
|   Liufre → Boss: 12 Schaden, TP 28/40                   |
|   Mira: 5 geheilt, TP 17/20                             |
+---------------------------------------------------------+
```
- The cursor is in the field for the note. Enter or "Hinzufügen" adds it and closes the window. An empty one does nothing. Max. 200 characters.
- Newest round first, within a round from top to bottom in the order it happened. Empty: "Noch nichts passiert".
- Real HP are shown here also for characters, like everywhere in this app.

**Undo**: Alt+Z, or the button in the window. It takes back the last damage, healing, HP change, condition or note, also from an earlier turn, and again the one before that. The turn does not change. Arrivals and departures are skipped. After loading a fight, older entries cannot be undone. Without anything to undo the button is missing and Alt+Z does nothing.

**Saving** a fight saves the entries too. After loading, the display starts in round 1 as before, but the entries continue: saved in round 6, the first round after loading is round 6 in the log.

**"Kampf beenden"**: "Rundenverlauf ins Protokoll übernehmen", on by default, only visible with "Protokoll in der Kampagne speichern" and at least one entry. Next to it "kurz", off by default: one line per fighter and round.

The entries are cleared when a fight is started, when everything is deleted and when the fight is cleared after ending it. Loading a fight replaces them.

## Not included

- No dice, misses, or conditions that run out by themselves.
- No editing of entries, no redo.
- No entry for setting up HP: if there were none before, nothing is recorded.

## Decisions

- Nothing is removed automatically if damage is healed again in the same turn. It could be real, and there is undo for typos.
- Entries point to the fighter, so renaming someone later changes the name in all entries. "+ Kämpfer" creates "Fighter-5" first, which would stay in the log otherwise. After loading, the names of older entries are fixed.
- The log in the Dungeon Master Manager is written there, because it has two languages. This app only sends values. The texts of the window here are German and separate.
- HP of characters are not sent, except 0. This happens in `fightResult`, not when recording, because undo and the window need them.
- `FORMAT_VERSION` stays 1. An older Dungeon Master Manager ignores the entries.
- `GroupManager.deleteEverything` does **not** clear the entries: loading calls it *after* `Data.load`, which would delete the loaded ones.
- Arrivals are recorded where the user clicks, **not** in `Group.addFighter` and `deleteFighter`: loading, starting and moving between groups use those too.

## Read first

- `Combat.kt`: `combatLine`, `showStatsOverlay`, `showConditionOverlay`, `combatOverlay`
- `Data.kt`: `save`, `load`, and the click on a file in `paintLoadOverlay`
- `EndFight.kt`: complete
- `Exchange.kt`: `FightResult`, `FightResult.toProperties`, `Properties.toFightResult`
- `CombatTest`, `EndFightTest`, `InitiativeTest.savesWithRulesAndBonusStillLoad` (how a save file is tested)

## Steps

Each step compiles, is tested and gets its own commit.

- [x] 1. Entries in the exchange format, in both repos
  - Change: `Exchange.kt`
    ```kotlin
    enum class FightEventKind { DAMAGE, HEALING, HP_SET, CONDITION_ADDED, CONDITION_REMOVED, JOINED, LEFT, NOTE }

    /**
     * Something that happened to [fighter], which is only null for a NOTE. [source] did it, null if nobody or [fighter] itself.
     * [amount] is the damage or healing, for CONDITION_ADDED the duration in turns or null without a limit.
     * [hp] is the value afterwards, null if unknown. [text] is the condition or the note.
     */
    data class FightEvent(
        val round: Int, val kind: FightEventKind, val fighter: String?, val source: String? = null,
        val amount: Int? = null, val hp: Int? = null, val maxHp: Int? = null, val text: String? = null
    )
    ```
    `FightResult`: last fields `val events: List<FightEvent> = emptyList()` and `val isShortLog: Boolean = false`.
  - Keys: `events` (count, only if there are any), `event.<i>.<field>`, `isShortLog` (only if true). Reading: a missing `events` is an empty list. An event with an unknown `kind`, without `round`, or without `fighter` if it is no NOTE, is left out. The others are kept.
  - Copy the file to `../Dungeon-Master-Manager/shared/src/commonMain/kotlin/de/luca/dnd_exchange/Exchange.kt`. There, first create the branch `fight-log` from `fight-teams`. If that repo has uncommitted changes, stop and ask. Commit there too, with the same message.
  - Test: `ExchangeTest`, in both repos: a result with one event of each kind arrives unchanged. A text without `events` gives an empty list. With 2 events, of which the first has `kind=TELEPORT`, only the second arrives.
  - Check: `./check.sh ExchangeTest` in both repos
  - Commit: "Add what happened to the result of a fight"

- [x] 2. Record damage, healing and conditions
  - New: `FightLog.kt`
    ```kotlin
    /** [target] and [source] are null after loading, then the names in [event] count. */
    class LogEntry(private val saved: FightEvent, val target: Fighter?, val source: Fighter?, val isPlayer: Boolean, val undo: (() -> Unit)?) {
        val event: FightEvent get() // saved, with the current names of target and source
    }

    object FightLog {
        val entries: List<LogEntry>                  // backed by mutableStateListOf
        val round: Int                               // GroupManager.currentRound + roundOffset
        val currentFighter: Fighter?                 // who has the turn
        // These change the fighter and record it
        fun changeStats(fighter: Fighter, kind: FightEventKind, amount: Int?, new: CombatStats, source: Fighter? = null)
        fun addCondition(fighter: Fighter, condition: Condition, turns: Int?, source: Fighter? = null)
        fun removeCondition(fighter: Fighter, condition: Condition)
        fun note(text: String)
        val undoable: LogEntry?                      // the last one with undo
        fun undo()                                   // runs it and removes the entry
        fun clear()                                  // also sets roundOffset to 0
        fun restore(savedRound: Int, entries: List<LogEntry>) // roundOffset = savedRound - 1
    }
    ```
    Compare fighters with `===`, because `Fighter` is a data class and two goblins can be equal. `source === fighter` is stored as null.
  - `changeStats` sets the stats in every case. It records nothing if `amount` is 0, if there were no HP before or are none now, and for `HP_SET` with the same HP.
  - Undo of stats sets only `hp` and `tempHp` back, so a new AC stays. Undo of an added condition removes it and brings back the one with the same name it replaced. Undo of a removed one adds it again, unless one with that name is there. If the fighter was deleted, only the entry disappears.
  - `addCondition` replaces a condition with the same name, as `showConditionOverlay` does now.
  - Change: `Combat.kt`: `use` gets the kind and calls `changeStats` with `FightLog.currentFighter` as source. The "✕" on a condition, `showConditionOverlay` and `showStatsOverlay` use the functions above. `CombatStats.damage` and `heal` stay as they are.
  - Clear in: `startFight`, `clearFight` in `EndFight.kt`, "Clear all" in `App.kt`, and both places in `Overlay.kt` that call `deleteEverything` for "Wirklich alles löschen?".
  - Test: new `FightLogTest`. Add `FightLog.clear()` to its `clear()` and to the ones in `CombatTest`, `EndFightTest`, `FightInboxTest` and `InitiativeTest`.
    - Mira is the source, Ork (20/20) gets 7 damage: `FightEvent(1, DAMAGE, "Ork", "Mira", 7, 13, 20)`. Ork as its own source: null.
    - Ork is renamed to "Boss" afterwards: the entry says "Boss".
    - 50 damage to someone with 20/20 and 3 temporary, then `undo`: 20/20 and 3 temporary, no entry. AC changed in between: the new AC stays.
    - Two goblins with the same name and values: undo changes only the right one.
    - Damage, `nextTurn()`, healing, `undo` twice: HP as at the beginning, the turn is still the second one.
    - "Vergiftet" for 3 turns replaces an unlimited one: `amount` 3. After `undo` the unlimited one is back.
    - `startFight` clears the entries.
  - Check: `./check.sh FightLogTest CombatTest`
  - Commit: "Record what happens in a fight"

- [x] 3. Save and load it
  - Change: `Data.kt`, `save`: before the line `Notepad:`, only if there are entries: one line `Log:<FightLog.round>`, then per entry one line `L,` and `isPlayer` and the 8 fields in the order of `FightEvent`, each encoded with `URLEncoder`, null as empty, separated by commas. These lines contain no `;;`, so older versions skip them.
  - Change: `load`: in the branch for lines with one part, `else ->`: lines that start with `Log:` or `L,`. An unreadable line is skipped like in the exchange format. After reading, `FightLog.restore(...)`, or `FightLog.clear()` if there was no `Log:` line.
  - Make `save` internal for the test.
  - Test: `FightLogTest`
    - Save in round 6 with 2 entries, one with the name `Ork, "der" ;; 50%`: after `load`, both events are the same, nothing is undoable, and with `currentRound = 1` a new entry has round 6.
    - Repeat it the way the app does: `load`, then `GroupManager.deleteEverything()`: the entries are still there.
    - A file without entries looks exactly as before and clears the entries of the fight before it. The file from `InitiativeTest` loads without entries.
    - Notes with a line `Log:3` stay notes.
  - Check: `./check.sh FightLogTest InitiativeTest`
  - Commit: "Save what happened with the fight"

- [x] 4. Fighters that join or leave
  - Change: `FightLog.kt`: `val hasStarted: Boolean`, `fun joined(fighter: Fighter)`, `fun left(fighter: Fighter)`, both without undo and with the rules from "Behavior". Call `joined` after adding and `left` **before** deleting.
  - Call `joined` in `App.kt`: "+ Kämpfer" and its shortcut, `copyCurrentFighter`, the copy popup, the templates popup. Copies are a new object: keep it in a variable.
  - Call `left`: the trash button in `Fighter.kt`, `deleteCurrentFighter` in `App.kt`, and for every member before both calls of `deleteGroupWithAllFighters` in `Overlay.kt`. Not in `GroupManager` and `Group`.
  - Test: `FightLogTest`
    - Before the start: nothing. In round 2: `JOINED`, renamed afterwards: the new name.
    - Joined and removed: no entry. Joined, damaged, removed: 3 entries. At 0 HP and removed: no `LEFT`.
    - `transferFighter` in round 2 records nothing.
  - Check: `./check.sh FightLogTest`
  - Commit: "Record who joins and leaves a fight"

- [x] 5. Window with the rounds, notes and undo
  - New: `FightLogOverlay.kt`: `fun showFightLogOverlay()` with `combatOverlay("Verlauf")`, a `textField`, the button for undo and a `LazyColumn` with `heightIn(max = 300.dp)`. And `internal fun FightEvent.describe(): String`:
    - `DAMAGE` "Liufre → Boss: 12 Schaden, TP 28/40", at 0 "..., gefallen". `HEALING` "Mira: 5 geheilt, TP 17/20". `HP_SET` "Boss: TP 10/40"
    - `CONDITION_ADDED` "Liufre → Boss: Vergiftet (3 Züge)", "(1 Zug)", without a limit no brackets. `CONDITION_REMOVED` "Boss: nicht mehr Vergiftet"
    - `JOINED` "Ork kommt dazu", `LEFT` "Ork verlässt den Kampf", `NOTE` "Notiz: ..."
  - Change: `FightLog.changeStats`: undo of `HP_SET` also sets `maxHp` back, otherwise 20/20 changed to 10/10 becomes 20/10. Undo of damage and healing leaves `maxHp` alone. The AC stays in both cases. Test it in `FightLogTest`.
  - The text on the button for undo is "Rückgängig: " and `describe()`, one line, with an ellipsis.
  - Focus: `combatOverlay` focuses itself in a `LaunchedEffect`, which runs after those of its content. So request the focus for the field after `withFrameNanos {}`, with `Modifier.focusRequester` passed to `textField`. Check that the "r" of Alt+R does not end up in the field.
  - Shortcuts: Alt+R and Alt+Z as in the recipe in `AGENTS.md`: `KeyBinds.kt`, `App.kt`, `Overlay.showHotkeysOverlay` ("Verlauf und Rundennotiz", "Letzte Änderung rückgängig machen"), `README.md`. Menu item in `extraMenusPopup` below "Hotkeys".
  - Test: `FightLogTest`: `describe` for every line above. An empty note adds nothing, a note with 300 characters is cut to 200, `undo` removes a note.
  - Check: `./check.sh FightLogTest`
  - Commit: "Show what happened, with notes and undo"

- [ ] 6. Choose who did it
  - Change: `Combat.kt`: `@Composable private fun sourceButton(target: Fighter, source: Fighter?, onChange: (Fighter?) -> Unit)`: a `smallButton` "von <name>" or "von niemandem", max. 140 dp wide with an ellipsis, with a `DropdownMenu` of all fighters and "Niemand".
  - In `combatLine` it is behind "Heilen", so "Schaden" and "Heilen" do not move when it appears. Only shown while `amount` is not empty.
  - The choice is null-able in two ways, so keep it as `var chosen by remember { mutableStateOf<Source?>(null) }` with `private class Source(val fighter: Fighter?)`. Null means nothing chosen: whoever has the turn. Reset it in `use`, also if the turn changes.
  - In `showConditionOverlay` above the list of conditions, always visible.
  - Look at a screenshot with 784 dp width, "TP 120/120 +10  RK 18", "Infos" and two conditions. "Schaden" and "Heilen" have to stay completely visible.
  - Test: `FightLogTest`: `changeStats` without a source gives "Boss: 12 Schaden, ..." without an arrow. The button itself is checked by the user, because this app has no helper for UI tests.
  - Check: `./check.sh FightLogTest CombatTest`
  - Commit: "Choose who caused damage and conditions"

- [ ] 7. Send it
  - Change: `EndFight.kt`: `fightResult` gets the last parameters `withEvents: Boolean = true, isShort: Boolean = false` and fills `events`, empty if false or without a log. `hp` and `maxHp` are null for `isPlayer`, except `hp` 0. `rounds` is `FightLog.round`, also in the text "Runde ...".
  - Change: `showEndFightOverlay`: one row with both checkboxes below the one for notes. "kurz" only while the first one is ticked. Reduce `heightIn(max = 144.dp)` to `108.dp`, so the button stays visible in the default window.
  - Test: `EndFightTest`: with an entry, `withEvents` true and false. A character with 7 damage: `hp` null, at 0: `hp` 0. An Ork keeps its HP. Restored in round 6, now round 2: `rounds` is 7.
  - Check: `./check.sh EndFightTest`, then `./check.sh`
  - README: one line below "Turn Tracking".
  - Commit: "Send what happened with the result"

## Risks

- Every place that changes HP or conditions has to go through `FightLog`. Search at the end: `grep -rnE "(stats|conditions)\.value (=|-=|\+=)" composeApp/src/jvmMain`. Only `FightLog.kt` may be left.
- Saved fights: old files and older versions of the app must still work.
- HP of characters must not reach the Dungeon Master Manager, because players can see the log.

## Done when

- [ ] `./check.sh` passes in both repos. It also compares `Exchange.kt`, so both repos must be on `fight-log`.
- [ ] Click through by the user, in the default window size:
  1. Two rounds with damage, healing and a condition, once with another author.
  2. Alt+R, type a note, Enter. Alt+Z twice.
  3. Add a fighter in round 2 and rename it.
  4. Save, load, one more round, end it with all checkboxes.
