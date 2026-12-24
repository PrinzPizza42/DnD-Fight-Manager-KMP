# Get fighters and prepared fights from the Dungeon Master Manager

Status: planned
Branch: `reinforcements`, created from `fight-actions` after **all** steps of `plans/fight-actions.md` are done. It uses the messages from there.
Other app: `Dungeon-Master-Manager/plans/reinforcements.md`. **This plan goes first.** Step 1 changes a file in both repos.

## Goal

During a fight, a window of the Dungeon Master Manager opens from here. There the user chooses entities and how many of each, and they join the running fight. Nothing is replaced. Prepared fights can be started from "Laden", and "Infos" can follow the turn.

## Behavior

- "Kämpfer aus DMM hinzufügen" in "Extra Funktionen", or Alt+D. The other app is opened if necessary. Meanwhile the message "Der Dungeon Master Manager wird geöffnet…" is shown. If it cannot be opened: the same window as for "Infos".
- The new fighters are added at the end of the list, with initiative 0, and whoever has the turn keeps it. Message: "Dazugekommen: Goblin 3, Goblin 4". They are recorded with `FightLog.joined`.
- Numbers continue: with "Goblin 1" and "Goblin 2" in the fight, the next is "Goblin 3". With a single "Goblin" it is "Goblin 2", and the first one is not renamed. The first and only one gets no number.
- Group: the one chosen in the other app. With "Automatisch": the group of the others of the same entity. Otherwise characters go to the group of another character, or to a new group "Spieler", and everyone else into a new group with their name, as when starting a fight.
- They wait while a window is open here, like fights do. If they are older than 10 minutes, they are dropped.
- "Sortieren" and Alt+O keep the turn at whoever has it. **This is a bug today:** B has the turn, someone with a higher initiative joins, and after sorting the wrong fighter has the turn. In round 1 at the first position the turn stays at the top, because sorting then usually means that the fight has not started.

- **Prepared fights**: the window of "Laden" has a button "Vorbereitete Kämpfe aus dem Dungeon Master Manager". It closes the window and opens one of the other app with the prepared fights. The chosen one arrives like every fight from there: at once if nothing is here, otherwise after the question that already exists.
- **"Infos folgen dem Zug"** in "Extra Funktionen", or Alt+I. Off after every start of the app. It opens one window of the other app, which then always shows whoever has the turn, without taking the focus away from here. For fighters without an entity it keeps the last one. If that window is closed there, it stays closed until this is switched off and on again. The menu item then says "Infos folgen dem Zug ✓". Messages: "Infos folgen dem Zug" and "Infos folgen dem Zug nicht mehr".

## Not included

- No list of who is in the fight already in the other window.
- No rolling of initiative and no automatic sorting.
- No renaming of fighters that are already there.

## Decisions

- Reinforcements use the format of `Fight`, but another folder. In `fights` an older app would replace the running fight with them.
- `FORMAT_VERSION` stays 1, because older apps never read the new folders.
- The groups are sent along with the request, so they can be chosen in the other window. The answer names the group. If it was renamed or deleted meanwhile, a new one with that name is created.

## Read first

- `Exchange.kt`: `send(request: EntityRequest)`, `takeEntityRequests`, `waitingResults`, `discard`
- `FightInbox.kt`: complete. `DungeonMasterLink.kt`: `open`
- `FightInboxTest`, `DungeonMasterLinkTest`, `ExchangeTest.oldAndDamagedEntityRequestsAreDropped`

## Steps

- [x] 1. The exchange format, in both repos
  - Change: `Exchange.kt`
    ```kotlin
    /** Asks the Dungeon Master Manager for more fighters. [groups] are those that exist, to choose from. */
    data class FighterRequest(val projectPath: String?, val groups: List<Team> = emptyList(), val kind: WindowKind = WindowKind.REINFORCEMENTS)

    /** Which window the request opens. */
    enum class WindowKind { REINFORCEMENTS, PREPARED_FIGHTS }

    // EntityRequest gets the last field. START opens the following window, UPDATE only changes an open one
    enum class FollowMode { START, UPDATE }
    val follow: FollowMode? = null

    // in ExchangeFolder
    fun send(request: FighterRequest)                                           // folder "fighter-requests"
    fun takeFighterRequests(maxAgeMs: Long = 60_000): List<FighterRequest>
    fun sendReinforcements(fight: Fight)                                        // folder "reinforcements"
    fun waitingReinforcements(maxAgeMs: Long = 600_000): List<ReceivedFight>    // oldest first, deletes older ones
    fun discardReinforcements(received: ReceivedFight)                          // only this file
    ```
    Keys of the request: `formatVersion`, `projectPath`, `groups` (count), `group.<i>.name`, `group.<i>.color`. A missing `groups` is an empty list. `kind` is only written for `PREPARED_FIGHTS`; a request with an unknown one is dropped. `follow` of an `EntityRequest` is only written if set, an unknown value is null.
    `takeFighterRequests` does the same as `takeEntityRequests`. Move the common part into a private generic function with a parameter for reading. `takeEntityRequests` must behave as before.
  - Copy the file to `../Dungeon-Master-Manager/shared/src/commonMain/kotlin/de/luca/dnd_exchange/Exchange.kt`. There, first create the branch `reinforcements` from `master`. If that repo has uncommitted changes to tracked files, stop and ask. Commit there too, with the same message.
  - Test: `ExchangeTest`, in both repos: `kind` and `follow` arrive, and an `EntityRequest` without `follow` writes the same keys as before. A request with two groups, one without a color, arrives once. Old and damaged ones are dropped and deleted. Reinforcements arrive unchanged and in order, `newestFight()` stays null, and `discardReinforcements` leaves the other one. With `maxAgeMs = 1` after 5 ms they are gone.
  - Check: `./check.sh ExchangeTest` in both repos
  - Commit: "Add requests for more fighters to the exchange"

- [x] 2. Keep the turn when sorting
  - Change: `GroupManager.kt`: `fun sortByInitiative()`. Remember the current fighter if `currentRound > 1 || currentIndex > 0`, sort as before, set `currentIndex` to its new place (compare with `===`), otherwise 0. Use it for the button and the shortcut in `App.kt`.
  - Test: `InitiativeTest`: A 20, B 10, B has the turn, C 15 is added, sorted: A, C, B and B has the turn. Round 1, first position, A 5, B 10: B has the turn after sorting. Empty list: nothing happens.
  - Check: `./check.sh InitiativeTest`
  - Commit: "Keep the turn when sorting by initiative"

- [ ] 3. Take over reinforcements
  - Change: `FightInbox.kt`: `fun addReinforcements(fight: Fight): List<Fighter>` with the rules for numbers and groups from "Behavior".
    - First number: the larger of the highest number in the names of fighters with the same `entity` that match `<participant.name> <number>` (`Regex.escape`), and how many of that entity there are, plus 1. Numbered if that is above 1 or `count` above 1. Reuse `fightersOf`.
    - A new group first goes to `GroupManager.add`, then it gets its fighters. Compare groups by `uuid.value`.
    - `GroupManager.campaignPath` is set if it was null.
    - `FightLog.joined` for each. It decides itself whether the fight has started.
  - In `run`, after the part for fights and under the same conditions (`mark != null && !Overlay.isActive`, checked again after reading): `internal fun receiveReinforcements(received: ReceivedFight)`. Remember the names of files that were handled, as `lastFileName` does, so nobody joins twice if deleting fails. An unreadable file: `Notices.show("Die Kämpfer aus dem Dungeon Master Manager konnten nicht gelesen werden", isError = true)` and discard it. Then `bringToFront()`.
  - Test: `FightInboxTest`
    - Goblin 1 and 2 in the group "Gegner", 2 more: "Goblin 3", "Goblin 4" in "Gegner". The turn, round, notes and other fighters are unchanged.
    - Goblin 2 deleted before: "Goblin 3" is still there, the next is "Goblin 4". Only "Goblin": the next is "Goblin 2". Nobody: "Ork" without a number.
    - Team "Wachen" exists: joins it. It does not exist: a new group in its color.
    - A character: joins the group of another one, otherwise "Spieler".
    - In round 2 they are recorded with `JOINED`. The same file twice: added once.
  - Check: `./check.sh FightInboxTest`
  - Commit: "Let fighters from the Dungeon Master Manager join a fight"

- [ ] 4. Ask for them
  - Change: `DungeonMasterLink.kt`: `suspend fun requestFighters()`, like `open`: sends `FighterRequest(campaignPath(), groups)`, colors as `"#%06X".format(color.toArgb() and 0xFFFFFF)`. If the app is not running yet, show the message from "Behavior".
  - Change: menu item below "Kampf beenden" and Alt+D (recipe in `AGENTS.md`). Only if `!Overlay.isActive`. Both with `scope.launch` like `showEntity`.
  - README: one line, and Alt+D in the table.
  - Test: `DungeonMasterLinkTest`: with the other app marked as running, the request arrives with path and groups, red as "#FF0000".
  - Check: `./check.sh`
  - Commit: "Ask the Dungeon Master Manager for more fighters"

- [ ] 5. Prepared fights in "Laden"
  - Change: `DungeonMasterLink.kt`: `requestFighters` gets the parameter `kind`. Change: `Data.paintLoadOverlay`: the button below the list, always visible, also without files. Close the overlay first, because fights only arrive while none is open. Use `LocalAppScope.current`.
  - Test: `DungeonMasterLinkTest`: `PREPARED_FIGHTS` arrives with the campaign, null without one. `UiDriver`: Alt+L shows the button without any files.
  - Check: `./check.sh`
  - Commit: "Open prepared fights from the load window"

- [ ] 6. Infos follow the turn
  - Change: `DungeonMasterLink.kt`: `var isFollowing by mutableStateOf(false)`, `suspend fun toggleFollowing()`, `suspend fun follow(fighter: Fighter?)`.
    - Switching on: like `open`, with `START` and whoever has the turn. If that one has no entity, the first fighter with one. Nobody has one: message "Hier ist niemand aus dem Dungeon Master Manager dabei" and it stays off. If the app cannot be opened, it stays off.
    - `follow` sends `UPDATE` only if the entity differs from the last one sent, and only if the other app `isRunning`. It never starts it. Failures only go to the console, because this happens every turn.
  - Change: `App.kt`: `LaunchedEffect(FightLog.currentFighter?.id, dungeonMasterLink.isFollowing)`, with `delay(300)` first, so going through several turns quickly sends only the last one.
  - Menu item and Alt+I (recipe in `AGENTS.md`). README: one line.
  - Test: `DungeonMasterLinkTest`: `START`, then `UPDATE` for another entity, nothing for a second goblin of the same one, nothing after switching off, nothing if the other app is closed.
  - Check: `./check.sh`
  - Commit: "Let the infos follow the turn"

## Risks

- An older Dungeon Master Manager ignores the request: nothing opens. With "Infos folgen dem Zug" it would open a new window every turn. Both apps have to be updated together.
- Reinforcements must never go through `startFight`, which deletes the running fight.

## Done when

- [ ] `./check.sh` passes in both repos, both on `reinforcements`
- [ ] Click through by the user, after the other plan is finished: in round 2, Alt+D, choose 2 goblins and a character, "Hinzufügen". Set their initiative and sort: the turn stays. Once with the other app closed. Then "Laden" with a prepared fight, and Alt+I for a few turns: the focus stays here.
