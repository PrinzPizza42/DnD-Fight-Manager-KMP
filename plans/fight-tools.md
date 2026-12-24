# Sums, temporary HP, counters, death saving throws, events

Status: planned
Branch: `fight-tools`, created from `reinforcements` after all steps of `plans/reinforcements.md` are done
Other app: not affected

## Goal

Small tools for the table: type sums as damage, give temporary HP to several fighters, count anything on a fighter, mark death saving throws, and be reminded of events in a round.

## Behavior

**Sums**: the fields "Zahl" accept "8+5+3". While there is a "+", the button in "Aktion" shows the result: "Schaden zufügen (16)". "8+" counts as 8, "+" alone as empty. Max. 9999. The log contains only the sum.

**Temporary HP**: a fourth mode "Temp. TP" in "Aktion", button "Temporäre TP geben". They do not add up: the higher value stays. No shares. Fighters without HP cannot be ticked. One step for undo. In "Verlauf" it is one line: "Notiz: Mira → 3 Kämpfer: 8 temporäre TP".

**Counters**: a chip between the conditions: `[−] Leg. Aktionen 2/3 [+]`, without a maximum `[−] Treffer 4 [+]`.
- Created in the window that opens with the button "TP ..." or "+ TP / RK", in a new part "Zähler": per line name (max. 16 characters), maximum (empty = none), "je Zug auffüllen", and a trash can. Below "+ Zähler". Max. 6 per fighter. Lines without a name are dropped with "Übernehmen".
- With a maximum it starts full and stays between 0 and the maximum. Without one it starts at 0. At 0 the chip is gray.
- "je Zug auffüllen" (off by default, only with a maximum) fills it when the turn of the fighter begins, only when going forward.
- Saved with the fight and in templates. Copies start fresh, like their HP.
- Not in the log and not part of undo: the other button corrects a wrong click.

**Death saving throws**: for fighters at 0 HP without "Bei 0 TP besiegt: Zug überspringen", so for characters. Two rows of three small boxes in the line of the fighter: "Rettung ○○○" in green and "○○○" in red. A click on a box fills up to there, a click on the last filled one empties it. With three filled the word "stabil" or "tot" is shown. Nothing else happens by itself. Above 0 HP they disappear and are empty again. Undo of that healing brings them back.

**Events**: a line in the notes that begins with "Runde 5:" is an event. When round 5 begins, a message shows "Runde 5: Die Decke stürzt ein" until it is closed.
- Before the fight: write the line into "Notizen für den Fight Manager" in the Dungeon Master Manager. They arrive in the notes here, and prepared fights keep them.
- During the fight: write it into the notes (Alt+N).
- "Runde 5" may be followed by spaces and must be at the beginning of a line; upper and lower case do not matter. Several for one round: one message, one line each. Round 1 is shown on nothing.
- Only when a round begins by going forward, with "next turn" or the arrow at "Runden". Going back and forward again shows it again.

## Not included

- No dice, no automatic failures for damage at 0 HP, no automatic healing.
- No counters from the Dungeon Master Manager.
- No own window for events.

## Decisions

- Temporary HP are recorded as one `NOTE` with undo. A new `FightEventKind` would need changes in both apps, and `HP_SET` ignores changes of temporary HP.
- Events are lines in the notes: they are saved, sent and prepared already, without a new format.

## Read first

- `Combat.kt`: `combatLine`, `amountField`, `showStatsOverlay`. `ActionOverlay.kt`, `FightLog.kt`, `Notices.kt`: complete
- `Fighter.kt`: `copy`, `toString`, `combatToText`. `Data.kt`: `getFighterFromLine`

## Steps

- [x] 1. Sums
  - Change: `Combat.kt`: `internal fun sumOf(text: String): Int?`: null without any digit. `amountField` accepts digits and "+", max. 20 characters. Use it in `combatLine` and `ActionOverlay.kt` instead of `toIntOrNull`. The field in `combatLine` stays 50 dp wide, the one in "Aktion" is 130 dp.
  - Test: `CombatTest`: "8+5+3" 16, "8+" 8, "+" null, "" null, "9999+9999" 9999, twenty times "9" 9999 without an exception. `ActionTest`, `UiDriver`: "8+5" and Enter in the list: 13 damage.
  - Check: `./check.sh CombatTest ActionTest`
  - Commit: "Add up numbers for damage and healing"

- [x] 2. Temporary HP for several fighters
  - Change: `ActionMode.TEMP_HP("Temp. TP")`. `FightLog.giveTempHp(targets: List<Fighter>, amount: Int, source: Fighter?)`: sets `maxOf(tempHp, amount)`, adds one `NOTE`. If nobody gets more than before, nothing is recorded. Undo sets the old `tempHp` of those who are still there. The text is built when recording.
  - "Alle" and the groups do not skip the source here, as in "Heilen".
  - Test: `ActionTest`: 8 to A (0) and B (10): 8 and 10. Undo: 0 and 10. The entry is a `NOTE`. Four modes fit into one row next to "von Mira" (screenshot).
  - Check: `./check.sh ActionTest FightLogTest`
  - Commit: "Give temporary hit points to several fighters"

- [x] 3. Counters
  - New: `Counters.kt`: `data class Counter(val name: String, val value: Int, val max: Int? = null, val refills: Boolean = false)`, the chip, and the part for `showStatsOverlay`. `Fighter` gets the last parameter `val counters: MutableState<List<Counter>> = mutableStateOf(emptyList())`.
  - Save format: field 9 of the line (`parts[8]`, after the conditions): `name:value:max:refills` joined with ",", name with `URLEncoder`, no maximum is empty. `combatToText` returns the third text only if there are counters. It returns null only if there are none either.
  - `copy()`: the maximum, or 0 without one. `advanceTurn` in `Notices.kt`: fill those of the fighter whose turn begins.
  - A changed maximum in the window: `value` is limited to it. A new counter with a maximum starts full.
  - The window: the part "Zähler" scrolls with `heightIn(max = 160.dp)`, "Übernehmen" stays visible with 6 counters.
  - Test: new `CounterTest`: `Leg;;, : 50%` 2/3 with filling and "Treffer" 4 arrive after saving and loading. A line without counters is the same as before. Old lines load. `advanceTurn` fills only the right one, `previousTurn` nothing. A template keeps them. `UiDriver`: create one, click −. Screenshot of the line with 784 dp, two conditions and two counters.
  - Check: `./check.sh CounterTest CombatTest FightInboxTest`
  - Commit: "Count anything on a fighter"

- [x] 4. Death saving throws
  - Change: `Fighter`: `val deathSaves: MutableState<DeathSaves>`, `data class DeathSaves(val successes: Int = 0, val failures: Int = 0)`. Field 10 (`parts[9]`): `2,1`, only if not 0,0; then field 9 is written too, empty if necessary.
  - `FightLog.changeStats`: if the new HP are not 0, reset them. Undo restores the old ones. `copy()` starts without.
  - Each box has a `contentDescription` "Rettung 1" to "Rettung 3" and "Fehlschlag 1" to "Fehlschlag 3".
  - Test: `CombatTest`: saved and loaded, healing resets, undo brings them back, a monster with `skipWhenDown` shows none. `UiDriver`: click "Rettung 3": "stabil". Click it again: gone.
  - Check: `./check.sh`
  - Commit: "Mark death saving throws"

- [x] 5. Events.
  - New: `internal fun eventsOf(notes: String, round: Int): List<String>`. `Notice` gets `isSticky`: stays until closed, but not red.
  - Call it in `advanceTurn` if `currentRound` has grown, and at the arrow for the next round in `currentRoundManagement`.
  - Below the notes: "Tipp: Eine Zeile \"Runde 5: ...\" erinnert dich in dieser Runde." in gray.
  - Test: `NoticeTest`: "runde 5 : A", "Runde 50: B", "In Runde 5: C", twice round 5. `advanceTurn` within a round shows nothing.
  - Check: `./check.sh`
  - Commit: "Remind of events in a round"

- [x] 6. Two bugs from the review
  - Undoing the deletion of a group whose fighters joined during the fight loses some of them. A, B, then G1, G2, G3 join in a group, delete the group, undo: G2 is missing. `FightLog.undo` removes entries by index, but undoing a deletion puts a `JOINED` entry back in between.
    Change in `FightLog.undo`, from `val indices` to the end of the loop:
    ```kotlin
    // By entry, not by index: undoing a deletion can put a JOINED entry back in between
    val undone = _entries.filter { it.undo != null && it.action == last.action }
    val events = undone.map { it.event }
    for (entry in undone.asReversed()) {
        _entries.remove(entry)
        entry.undo?.invoke()
    }
    ```
  - An event of a round disappears after three more messages, although it should stay until it is closed. Change in `Notices.show`:
    ```kotlin
    // Messages that stay until they are closed must not be pushed out by those that vanish anyway
    while (_all.size >= 3) _all.remove(_all.firstOrNull { !it.isSticky && !it.isError } ?: _all.first())
    ```
  - Test: `FightLogTest`: the case above, B has the turn. After one undo: order A, B, G1, G2, G3, the entries are the same as before the deletion, B has the turn.
  - Test: `NoticeTest`: one sticky message "E", then "m0", "m1", "m2": "E", "m1", "m2" are left. The same with an error instead of the sticky one.
  - Check: `./check.sh`
  - Commit: "Bring back whole groups with undo and keep events visible"

## Risks

- Old saves and templates must load, and the free group must stay the first one in the file.
- The line of a fighter gets crowded. Look at screenshots in the default window.

## Done when

- [x] `./check.sh` passes
- [x] README has one line per feature
- [ ] Click through by the user: "8+5" as damage, temporary HP for a group, a counter that refills, a character at 0 HP and healed again. Save, load, "Fortsetzen".
