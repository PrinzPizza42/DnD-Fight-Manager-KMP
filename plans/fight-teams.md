# Teams from the Dungeon Master Manager

Status: planned
Branch: `fight-teams`, created from `fight-exchange`
Other app: `Dungeon-Master-Manager/plans/fight-teams.md`. **This plan goes first.** Start only when `plans/map-fights.md` over there is finished, because step 1 changes a file in both repos.

## Goal

A fight from the Dungeon Master Manager can contain teams. Each team becomes a group with its name and color, and the result tells who was in which group.

## Behavior

- Every team with fighters becomes one group, in the order of the teams.
- Fighters without a team are grouped as today: all players in "Spieler", every other entity in its own group. That also covers files of an older Dungeon Master Manager.
- Numbers run through the whole fight. 3 goblins in one team and 2 in another are "Goblin 1" to "Goblin 5". A single goblin has no number.
- The result contains the name of the group each fighter was in at the end. Fighters without a group (`GroupManager.freeGroup`) have none.

## Not included

- No changes to the UI or the save files.

## Decisions

- `FORMAT_VERSION` stays 1. An older Fight Manager ignores the teams and groups as before, which is not wrong.
- `InitiativeRule`, `Participant.rule` and `initiativeBonus` are not used here any more, but stay in `Exchange.kt` for now: the Dungeon Master Manager still uses them. Step 1 of the other plan removes them in both repos.
- All fighters of a team have its color. A group has only one color here.

## Read first

- `Exchange.kt`: `Participant`, `Fight`, `Fight.toProperties`, `Properties.toFight`
- `FightInbox.kt`: `groupsOf`, `fightersOf`
- `EndFight.kt`: `fightResult`
- `FightInboxTest`, `EndFightTest`, `ExchangeTest`

## Steps

- [ ] 1. Teams in the exchange format, in both repos
  - Change: `Exchange.kt`:
    ```kotlin
    /** Fighters on the same side. [color] looks like "#RRGGBB". */
    data class Team(val name: String, val color: String?)
    ```
    `Participant`: last field `val team: Int? = null`, the index in `Fight.teams`. `Fight`: last field `val teams: List<Team> = emptyList()`. `FighterResult`: last field `val team: String? = null`, the name of the group.
  - Keys: `teams` (count, only if there are any), `team.<i>.name`, `team.<i>.color`, `participant.<i>.team`, `fighter.<i>.team`. Reading: a missing `teams` is an empty list. A `team` that is missing, no number or outside of the list is null.
  - Copy the file to `../Dungeon-Master-Manager/shared/src/commonMain/kotlin/de/luca/dnd_exchange/Exchange.kt`. There, first create the branch `fight-teams` from `map-fights`. If that repo has uncommitted changes, stop and ask. Commit there too, with the same message.
  - Test: `ExchangeTest`, in both repos: a fight with 2 teams and a participant without a team arrives unchanged. The existing sample text without teams still gives the same `Fight`. `participant.0.team=7` with 2 teams gives null. A result with and without `team` arrives unchanged.
  - Check: `./check.sh ExchangeTest` in both repos
  - Commit: "Add teams to the exchange format"

- [ ] 2. Teams become groups
  - Change: `FightInbox.kt`, `groupsOf`: first the teams, then the participants without a team as before. Empty teams give no group. Blank team name: "?". Color: `parseColor(team.color)`, otherwise random.
  - Change: `fightersOf`: numbers per `participant.entity` over all participants of the fight, in the order of the participants. Number only if the total count of that entity is larger than 1.
  - Test: `FightInboxTest`
    - Teams "Helden" (#3B82F6: Mira, Guard) and "Bande" (#EF4444: 3 goblins): exactly these two groups, in this order, with these colors and members.
    - 3 goblins in one team and 2 in another: names "Goblin 1" to "Goblin 5", each once.
    - One team and one participant without a team: a group for each.
    - The existing tests without teams pass unchanged.
  - Check: `./check.sh FightInboxTest`
  - Commit: "Turn teams into groups"

- [ ] 3. The result contains the groups
  - Change: `EndFight.kt`, `fightResult`: `team` is the name of `fighter.group.value`, null for `GroupManager.freeGroup.value` and for a blank name.
  - Test: `EndFightTest`: a fighter in "Bande" has team "Bande", one in the free group has null, and one that was moved to another group with `GroupManager.transferFighter` has the new one.
  - Check: `./check.sh EndFightTest`, then `./check.sh`
  - Commit: "Send the groups with the result of a fight"

## Done when

- [ ] `./check.sh` passes in both repos
- [ ] Click through by the user, after the other plan is finished: start a fight with three teams. Names, colors and fighters are right. End it with the log: the log shows the teams.
