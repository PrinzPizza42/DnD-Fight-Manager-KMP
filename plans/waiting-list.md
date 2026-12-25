# Waiting list: fighters who join later

Status: planned
Branch: `waiting-list`, created from `log-console` after all its steps are done
Other app: `Dungeon-Master-Manager/plans/waiting-list.md`. **This plan goes first.** Step 1 changes a file in both repos.

## Goal

Fighters are prepared before the fight without taking part. During the fight they join with one click. In the Dungeon Master Manager they are teams marked as waiting.

## Behavior

```
 Warteliste                                  [X]
 [#] Wachen (3)               [Alle dazuholen]
     Goblin 3   TP 7  RK 15  Init. [12] [Dazuholen]
     Goblin 4   TP 7  RK 15  Init. [12] [Dazuholen]
     Hauptmann  TP 40 RK 17  Init. [ 0] [Dazuholen]
 [Aus dem Kampf auf die Warteliste]
```

- "Warteliste (3)" in "Extra Funktionen", below "Kämpfer aus DMM hinzufügen", or Alt+W. Without fighters it says "Warteliste".
- **Joining**: like reinforcements: at the end of the list, whoever has the turn keeps it, message "Dazugekommen: Goblin 3, Goblin 4", recorded as "kommt dazu". They join the group with the name of their team, or a new one in its color. The window stays open while someone is waiting, otherwise it closes.
- **"Aus dem Kampf auf die Warteliste"** opens a menu with all fighters. Whoever is chosen leaves the fight and waits with HP, conditions and counters. This is for fights without the other app, for someone who flees and may return, and for a wrong click on "Dazuholen". Undo brings them back into the fight.
- **Initiative** can be entered here at any time. It is saved, and the fighter still has it after joining. The user then sorts with Alt+O, which keeps the turn.
- **Round events**: if someone is waiting when the message of a round event appears ("Runde 3: Wachen kommen"), it has the button "Warteliste", which opens the list. The message stays until it is closed.
- Empty list: "Niemand wartet. Im Dungeon Master Manager kannst du beim Vorbereiten ein Team auf \"Kommt später dazu\" stellen."
- The list is saved with the fight and by the automatic backup. "Kämpfer- und Gruppenliste leeren", loading and a new fight empty it.
- Conditions with a duration keep running while waiting.
- Numbers are given at the start: with two goblins in the fight and two waiting, those waiting are "Goblin 3" and "Goblin 4". Later reinforcements continue with 5.

## Not included

- No joining by itself in a certain round. The message of the round event reminds of it and opens the list.
- No rolling of initiative and no sorting by itself: the group has its own rules for that.
- No deleting from the list. Whoever does not join is not in the result, so players do not see them in the log.

## Decisions

- Waiting fighters are not in `GroupManager.fighters` and their groups not in `GroupManager.groups`. Otherwise every place that counts, targets or saves fighters would have to skip them.
- A fight with waiting teams has format version 2, all other files keep 1. An older Fight Manager would let everyone fight at once, so it has to refuse such a fight. It says "Bitte aktualisiere den Fight Manager".

## Read first

- `FightInbox.kt`: complete. `Data.kt`: `fightAsText`, `readOrder`, `restoreFromLines`, `showLoaded`
- `FightLog.kt`: `delete`, `joined`, `rebaseConditions`. `Combat.kt`: `sourceButton`, `combatOverlay`

## Steps

- [x] 1. The exchange format, in both repos
  - Change: `Exchange.kt`: `data class Team(val name: String, val color: String?, val isWaiting: Boolean = false)`, documented with "Waiting teams do not fight yet". Key `team.<i>.isWaiting`, only written if true.
  - `const val FORMAT_VERSION = 2` is the newest version that can be read. New: `private const val BASE_VERSION = 1`. `Fight.toProperties` writes `FORMAT_VERSION` if a team is waiting, otherwise `BASE_VERSION`. **All other places that write `formatVersion` use `BASE_VERSION`** (`FightResult.toProperties` and both `send` functions for requests).
  - Copy the file to `../Dungeon-Master-Manager/shared/src/commonMain/kotlin/de/luca/dnd_exchange/Exchange.kt`. There, first create the branch `waiting-list` from `master`. If that repo has changes to tracked files other than deleted plans, stop and ask. Commit there too, with the same message.
  - Test: `ExchangeTest`, in both repos: a fight with one waiting team arrives unchanged and has version 2. Without one it has version 1 and no key `isWaiting`. A result and a `FighterRequest` have version 1.
  - Check: `./check.sh ExchangeTest`, then `./check.sh`, in both repos
  - Commit: "Mark teams that join later in the exchange"

- [x] 2. The list
  - New: `WaitingList.kt`:
    ```kotlin
    data class WaitingGroup(val name: String, val color: Color, val fighters: List<Fighter>)

    object WaitingList {
        var groups by mutableStateOf<List<WaitingGroup>>(emptyList()); private set
        val count: Int
        fun add(name: String, color: Color, fighters: List<Fighter>)   // same name and color: into the existing group
        fun remove(fighter: Fighter)                                    // compare with ===, empty groups disappear
        fun clear()
        fun join(fighters: List<Fighter>)
        fun sendToWait(fighter: Fighter)
    }
    ```
  - `join`: for each: `remove`, then the group with this name (`freeGroup` or in `GroupManager.groups`, as in `resolveReinforcementGroup`) or a new one through `GroupManager.add`, `addFighter`, `FightLog.joined`. One message for all.
  - `sendToWait`: remember name and color of the group, `FightLog.delete(fighter, onUndo = { remove(fighter) })`, then `add`. `FightLog.delete` gets this parameter, default `{}`, called at the beginning of its undo.
  - **Undo must not add someone twice**: send away, bring back, undo would add the same fighter again and the list crashes because of the same key. In the undo of `delete`: if `isPresent(fighter)`, do nothing at all.
  - `GroupManager.deleteEverything` also calls `WaitingList.clear()`.
  - Test: new `WaitingListTest`. Clear everything before and after like `CombatTest.clear`.
    - A, B, B has the turn, C and D wait in "Wachen": join C: order A, B, C, B has the turn, group "Wachen" with the right color. Join D: the same group.
    - `sendToWait(A)`: B keeps the turn, A waits with 7 of 20 HP. Undo: A is at its old place and nobody waits.
    - `sendToWait(A)`, join A, undo: A is there once.
    - In round 2: join C, `sendToWait(C)`: no entries are left.
  - Check: `./check.sh WaitingListTest FightLogTest`, then `./check.sh`
  - Commit: "Keep fighters waiting outside of the fight"

- [x] 3. Saving
  - Change: `Data.kt`: in `fightAsText`, before `extraLines`, one line per waiting fighter: `W,<name of the group>,<#RRGGBB>,<Fighter.toString()>`, the first and last part with `URLEncoder`. No line contains `;;`, so older versions ignore them (tested). Nothing is written if nobody waits.
  - `internal fun readWaiting(lines: List<String>): List<WaitingGroup>`: only before the notes, like `readOrder`. Unreadable lines are skipped with a message on the console.
  - `restoreFromLines`: fill `WaitingList` **after** `showLoaded`, which calls `deleteEverything`. Do not do it in `parseFight`. In the part for `!fromStart`: `FightLog.rebaseConditions(fighter, isTurnOver = true, round = GroupManager.currentRound)` for each of them. `true` is right, because `Fighter.toString` also treats someone outside of the list as "turn is over".
  - `Recovery.text` and the condition in `FightInbox.receive`: a fight with only waiting fighters is not empty.
  - Test: `RecoveryTest`: two groups with "Von; Hexe,", HP, a condition with 2 turns in round 3: the same after `text` and `restore`, the condition has 2 turns left. The order of the others is right. A line "W,x" in the notes stays a note. A file without waiting fighters looks as before. A damaged line: the rest loads.
  - Check: `./check.sh WaitingListTest RecoveryTest FightInboxTest`, then `./check.sh`
  - Commit: "Save waiting fighters"

- [x] 4. Take them over from the Dungeon Master Manager
  - Change: `FightInbox.kt`, `groupsOf`: give numbers to participants of teams that fight first, then to those that wait, each in their order. Keep the result indexed by the original position, because the groups look it up there.
  - Waiting teams become `WaitingGroup`s and never a `Group`: `Group.addFighter` would put them into the fight. `startFight` adds them after `deleteEverything`.
  - `addReinforcements`: `highest` and `sameEntity.size` for the numbers also count waiting fighters of the same entity. The group is still chosen only from the fight.
  - Test: `FightInboxTest`: teams "Bande" with 2 goblins, "Wachen" waiting with 2 goblins and a captain, in this order and with "Wachen" first: the fight has "Goblin 1" and "Goblin 2", waiting are "Goblin 3", "Goblin 4", "Hauptmann", with color, HP, entity and type. One goblin as reinforcement: "Goblin 5" in "Bande". A fight with only waiting teams: an empty fight, and the next fight from the other app asks before replacing it.
  - `EndFightTest`: waiting fighters are neither in `fighters` nor in the outcomes.
  - Check: `./check.sh FightInboxTest EndFightTest`, then `./check.sh`
  - Commit: "Take over waiting teams"

- [x] 5. The window
  - Change: `WaitingList.kt`: `fun showWaitingListOverlay()` with `combatOverlay("Warteliste")`. The list scrolls with `heightIn(max = 340.dp)` and a scrollbar. "Aus dem Kampf auf die Warteliste" is a menu like in `sourceButton`, disabled without fighters.
  - Initiative: `textFieldInt` with a width of 60 dp, like in `Fighter.paintListElement`, with `remember(fighter.id)` for its state, so it stays at the right fighter when others leave the list. In front of it the text "Init.". The name takes the remaining width and is cut off with "…".
  - Menu item and Alt+W (recipe in `AGENTS.md`), only if `!Overlay.isActive`. Search `App.kt` for `requestFighters` to find all places.
  - `showDeleteEverythingOverlay`: the text becomes "(Kämpfer, Gruppen und Warteliste)".
  - Test: `UiDriver`: Alt+W shows the text for the empty list. Two groups: "Dazuholen" for one, "Alle dazuholen" for the rest: the window is closed, all are in the fight. Two waiting, 12 typed for the second, bring in the first: the second still shows 12, and has `initiative` 12 after joining and after saving and loading. Screenshot with 12 waiting fighters in the default window: the button at the bottom is visible.
  - README: one line, and Alt+W in the table.
  - Check: `./check.sh WaitingListTest`, then `./check.sh`
  - Commit: "Bring in fighters from the waiting list"

- [x] 6. Open it from the message of a round event
  - Change: `Notices.kt`, `showRoundEvents`: if `WaitingList.count > 0`, pass `button = NoticeButton("Warteliste", closes = false, onClick = ::showWaitingListOverlay)`. `NoticeButton` comes from `plans/condition-effects.md`, step 2. If it is missing, stop: the branch started from the wrong place.
  - Test: `NoticeTest`: notes "Runde 2: Wachen kommen", someone waits, `advanceTurn` into round 2: the message has the button. Nobody waits: no button. `UiDriver`: a click opens the list, and the message is still there.
  - Check: `./check.sh NoticeTest`, then `./check.sh`
  - Commit: "Open the waiting list from a round event"

- [ ] 7. Effects happen again after setting the round back (found in the review, stay on `waiting-list`)
  - Problem: fighters remember the last round in which their effects were applied. After setting "Runden" back to 1 with its arrow, for example to fight again with the same fighters, effects do nothing until the old round is reached.
  - Change: `GroupManager.kt`, below `previousTurn`, which stays as it is:
    ```kotlin
    /** Only for the arrow at "Runden". Effects of conditions happen again from here on, unlike after [previousTurn]. */
    fun previousRound() {
        if (currentRound <= 1) return
        currentRound--
        (fighters + WaitingList.groups.flatMap { it.fighters }).forEach {
            it.beginEffectsRound = minOf(it.beginEffectsRound, currentRound - 1)
            it.endEffectsRound = minOf(it.endEffectsRound, currentRound - 1)
        }
    }
    ```
  - Change: `App.kt`, `currentRoundManagement`: the left arrow calls `GroupManager.previousRound()`.
  - Test: `NoticeTest`: A and B with 100 HP, B has "Brennend" D5 and "Glut" D1E, both without a limit. `advanceTurn` 8 times: round 5, B 76. `previousRound` 4 times: round 1. `advanceTurn` 4 times: B 64. This was tried and works.
  - Check: `./check.sh NoticeTest`, then `./check.sh`
  - Commit: "Apply effects again after setting the round back"

## Risks

- Old saves must load. A save with waiting fighters opened in an older version loses them, everything else stays.

## Done when

- [x] `./check.sh` passes in both repos, both on `waiting-list`
- [ ] Click through by the user, after the other plan is finished: prepare a fight with a waiting team, start it, open the list from a round event, enter initiative, bring in one and then all, sort, send one away, undo, save, "Fortsetzen".
