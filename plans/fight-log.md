# Record what happens each round

Status: planned
Branch: `fight-log`, created from `fight-teams` after **all** steps of `plans/fight-teams.md` are done in both repos. Both plans change `Exchange.kt`, `fightResult` and the log.
Other app: `Dungeon-Master-Manager/plans/fight-log.md`. **This plan goes first.** Step 1 changes a file in both repos.

## Goal

The app remembers damage, healing and conditions with their round and turn. When the fight ends, they are sent along, and the log in the Dungeon Master Manager lists what happened each round.

## Behavior

- Recorded automatically, without any extra click:
  - "Schaden" and "Heilen", also with Enter: the typed number and the HP afterwards
  - HP changed in "Werte von ...": the new HP
  - a condition that was added, with its duration, and one that was removed by hand
- Each entry knows the round and whose turn it was. That is not necessarily who caused it, because nobody enters that.
- **Corrections**: if a change brings back exactly what was there before the last entry, for the same fighter in the same turn, that entry is removed instead of adding a second one. Typing 50 damage and healing 50 leaves no trace. The same goes for adding and removing the same condition.
- Going back a turn deletes nothing. Entries made then belong to the turn that is shown.
- **Saving** a fight saves the entries too. After loading, the display starts in round 1 as before, but the entries continue: saved in round 6, the first round after loading is round 6 in the log.
- **"Kampf beenden"**: new checkbox "Rundenverlauf ins Protokoll übernehmen", on by default, only visible with "Protokoll in der Kampagne speichern" and at least one entry.
- The entries are cleared when a fight is started, when everything is deleted, when the fight is cleared after ending it, and replaced when a fight is loaded.

## Not included

- No list of the entries in this app.
- Nothing about who attacked, dice, misses, or conditions that run out by themselves.
- No entry for setting up HP: if there were none before, nothing is recorded.

## Decisions

- The Dungeon Master Manager writes the text, because it has two languages. This app only sends values.
- Names are stored as they are at that moment. Renaming a fighter later does not change earlier entries.
- HP of characters are not sent, except 0. The log leaves them out already, because only the players know them for sure.
- `FORMAT_VERSION` stays 1. An older Dungeon Master Manager ignores the entries.
- `GroupManager.deleteEverything` does **not** clear the entries: loading calls it *after* `Data.load`, which would delete the loaded ones.

## Read first

- `Combat.kt`: `combatLine`, `showStatsOverlay`, `showConditionOverlay`
- `Data.kt`: `save`, `load`, and the click on a file in `paintLoadOverlay`
- `EndFight.kt`: complete
- `Exchange.kt`: `FightResult`, `FightResult.toProperties`, `Properties.toFightResult`
- `CombatTest`, `EndFightTest`, `InitiativeTest.savesWithRulesAndBonusStillLoad` (how a save file is tested)

## Steps

Each step compiles, is tested and gets its own commit.

- [ ] 1. Entries in the exchange format, in both repos
  - Change: `Exchange.kt`
    ```kotlin
    enum class FightEventKind { DAMAGE, HEALING, HP_SET, CONDITION_ADDED, CONDITION_REMOVED }

    /**
     * Something that happened to [fighter]. [turnOf] had the turn, null if it was [fighter] itself.
     * [hp] is the value afterwards. It is null if unknown, and for players unless it is 0.
     * [amount] is the damage or healing, for CONDITION_ADDED the duration in turns or null without a limit.
     */
    data class FightEvent(
        val round: Int, val turnOf: String?, val fighter: String, val kind: FightEventKind,
        val amount: Int? = null, val hp: Int? = null, val maxHp: Int? = null, val condition: String? = null
    )
    ```
    `FightResult`: last field `val events: List<FightEvent> = emptyList()`.
  - Keys: `events` (count, only if there are any) and `event.<i>.<field>`. Reading: a missing `events` is an empty list. An event with an unknown `kind` or without `round` or `fighter` is left out, the others are kept.
  - Copy the file to `../Dungeon-Master-Manager/shared/src/commonMain/kotlin/de/luca/dnd_exchange/Exchange.kt`. There, first create the branch `fight-log` from `fight-teams`. If that repo has uncommitted changes, stop and ask. Commit there too, with the same message.
  - Test: `ExchangeTest`, in both repos: a result with one event of each kind arrives unchanged. A text without `events` gives an empty list. With 2 events, of which the first has `kind=TELEPORT`, only the second arrives.
  - Check: `./check.sh ExchangeTest` in both repos
  - Commit: "Add what happened to the result of a fight"

- [ ] 2. Record it
  - New: `FightLog.kt`
    ```kotlin
    object FightLog {
        val events: List<FightEvent>
        val round: Int                               // GroupManager.currentRound + roundOffset
        fun changeStats(fighter: Fighter, kind: FightEventKind, amount: Int?, new: CombatStats) // sets the stats and records
        fun addCondition(fighter: Fighter, condition: Condition, turns: Int?)                   // sets and records
        fun removeCondition(fighter: Fighter, condition: Condition)                             // sets and records
        fun clear()                                  // also sets roundOffset to 0
        fun restore(savedRound: Int, events: List<FightEvent>) // roundOffset = savedRound - 1
    }
    ```
    Internally a list of entries: the event, and for corrections the fighter, the fighter with the turn and the `CombatStats` before. These three are null after `restore`. Compare fighters with `===`, because `Fighter` is a data class and two goblins can be equal.
  - `changeStats` sets the stats in every case. It records nothing if `amount` is 0, if there were no HP before or are none now, for `HP_SET` with the same HP, and for `HP_SET` of a player unless the HP are 0.
  - Correction: the last entry has the same fighter, round and turn, and its stats before equal `new`: remove it, record nothing. Only the **last** entry is looked at.
  - `addCondition` replaces a condition with the same name, as `showConditionOverlay` does now.
  - Change: `Combat.kt`: `use` gets the kind and calls `changeStats`. The "✕" on a condition, `showConditionOverlay` and `showStatsOverlay` use the functions above. `CombatStats.damage` and `heal` stay as they are.
  - Clear in: `startFight`, `clearFight` in `EndFight.kt`, "Clear all" in `App.kt`, and both places in `Overlay.kt` that call `deleteEverything` for "Wirklich alles löschen?".
  - Test: new `FightLogTest`. Add `FightLog.clear()` to its `clear()` and to the ones in `CombatTest`, `EndFightTest`, `FightInboxTest` and `InitiativeTest`.
    - Mira has the turn in round 1, Ork (20/20) gets 7 damage: `FightEvent(1, "Mira", "Ork", DAMAGE, 7, 13, 20)`. On its own turn `turnOf` is null.
    - 50 damage to someone with 20/20, then 50 healing: no entry, HP 20. Next: 5 damage, `nextTurn()`, 5 healing: two entries.
    - Two goblins with the same name and values: damage to one, healing the other is no correction.
    - 7 damage to a character: `hp` null. Damage to 0: `hp` 0.
    - "Vergiftet" for 3 turns: `amount` 3. Removed in the same turn: no entry. Removed in the next turn: `CONDITION_REMOVED`.
    - `startFight` clears the entries.
  - Check: `./check.sh FightLogTest CombatTest`
  - Commit: "Record what happens in a fight"

- [ ] 3. Save and load it
  - Change: `Data.kt`, `save`: before the line `Notepad:`, only if there are entries: one line `Log:<FightLog.round>`, then per entry one line `L,` and the 8 fields in the order of `FightEvent`, each encoded with `URLEncoder`, null as empty, separated by commas. These lines contain no `;;`, so older versions skip them.
  - Change: `load`: in the branch for lines with one part, `else ->`: lines that start with `Log:` or `L,`. An unreadable line is skipped like in the exchange format. After reading, `FightLog.restore(...)`, or `FightLog.clear()` if there was no `Log:` line.
  - Make `save` internal for the test.
  - Test: `FightLogTest`
    - Save in round 6 with 2 entries, one with the name `Ork, "der" ;; 50%` : after `load`, both are the same, and with `currentRound = 1` a new entry has round 6.
    - Repeat it the way the app does: `load`, then `GroupManager.deleteEverything()`: the entries are still there.
    - A file without entries looks exactly as before and clears the entries of the fight before it. The file from `InitiativeTest` loads without entries.
    - Notes with a line `Log:3` stay notes.
  - Check: `./check.sh FightLogTest InitiativeTest`
  - Commit: "Save what happened with the fight"

- [ ] 4. Send it
  - Change: `EndFight.kt`: `fightResult` gets the last parameter `withEvents: Boolean = true` and fills `events`, empty if false or without a log. `rounds` is `FightLog.round`, also in the text "Runde ...".
  - Change: `showEndFightOverlay`: the checkbox below the one for notes. Reduce `heightIn(max = 144.dp)` to `108.dp`, so the button stays visible in the default window.
  - Test: `EndFightTest`: with an entry, `withEvents` true and false. Restored in round 6, now round 2: `rounds` is 7.
  - Check: `./check.sh EndFightTest`, then `./check.sh`
  - README: one line below "Turn Tracking".
  - Commit: "Send what happened with the result"

## Risks

- Every place that changes HP or conditions has to go through `FightLog`. Search at the end: `grep -rnE "(stats|conditions)\.value (=|-=|\+=)" composeApp/src/jvmMain`. Only `FightLog.kt` may be left.
- Saved fights: old files and older versions of the app must still work.

## Done when

- [ ] `./check.sh` passes in both repos. It also compares `Exchange.kt`, so both repos must be on `fight-log`.
- [ ] Click through by the user: a fight over 2 rounds with damage, healing and a condition. Save, load, one more round, end it with all checkboxes in the default window size.

## Ideas

Not agreed yet. Do not build these without a request.

1. **Note for this round**: a shortcut opens one line, such as "The bridge collapses". It appears in the log at that place.
2. **Undo button** for the last damage, healing or condition, also in an earlier turn.
3. **Who did it**: a button "von ..." next to the amount, set to whoever has the turn. Correct for reactions, but one more thing to look at.
4. **Show the entries here**: a window with the rounds so far, for "how much did the dragon take last round?".
5. **Arrivals**: fighters that were added or removed during the fight.
