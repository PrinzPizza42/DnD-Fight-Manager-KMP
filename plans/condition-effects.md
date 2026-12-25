# Conditions with damage or healing

Status: planned
Branch: `condition-effects`, created from `small-improvements` after all its steps are done
Other app: not affected

## Goal

A condition can damage or heal its fighter at the beginning or the end of each of its turns, such as "Brennend" with 5 damage. The color shows which kind it is.

## Behavior

- **Entering it**: in "Aktion", mode "Zustand", below the duration, is a button that changes with each click: "Je Zug: nichts", "Je Zug: Schaden", "Je Zug: Heilung". Next to it, unless it is "nichts", the field "Zahl" (sums work) and a button that changes between "Zugbeginn" (default) and "Zugende". It applies to whichever condition is clicked afterwards, or to the own one.
- **Saved conditions** keep the effect: "Brennend 3 (−5)". If "Je Zug" is not "nichts" when clicking one, that replaces the saved effect.
- **Color of the chip**: damage red `0xFFC62828`, healing green `0xFF2E7D32`, others violet as before, "vorbei" gray. Text: "Brennend 2 (−5)", "Regeneration (+10)", without a number "Brennend 2 (−?)". At the end of the turn: "Brennend 2 (−5, Ende)", "Brennend 2 (−?, Ende)".
- **With a number**: applied when the turn of the fighter begins or ends. Message with "Rückgängig": "Mira: 5 Schaden (Brennend)". Several at once are one message and one step for undo, joined with ", ". If the fighter falls to 0: " Bei 0 TP." is added. What happens at the end of one turn and at the beginning of the next one are two messages and two steps for undo.
- **Without a number**, for damage that is rolled: the message "Mira: Schaden würfeln (Brennend)" or "Mira: Heilung würfeln (Regeneration)" with the button "Eintragen". It opens "Aktion" with this fighter as target, in the right mode, without a source. The message stays until it is closed or the turn changes again. The same for a number if the fighter has no HP here.
- **"Verlauf"**: "Mira: 5 Schaden (Brennend), TP 15/20".
- Healing at full HP does nothing: no message, no entry.
- Only when going forward with "next turn". After going back and forward again nothing is applied a second time in the same round.

## Not included

- No saving throws, no resistances, no dice.
- Defeated monsters ("Bei 0 TP besiegt") have no turn, so nothing is applied to them, neither at the beginning nor at the end.
- Nothing is applied when changing the round with the arrows at "Runden".
- The list of standard conditions gets no default effects, because in the rules none of them causes damage.

## Decisions

- A number is applied without asking: whoever enters it wants that, and undo is one click. Nothing changes for conditions without an effect.
- Rolled damage has no number, because it is different every turn.
- `FightEvent.text` carries the cause. The field is already in the exchange format, and the Dungeon Master Manager ignores it for damage.

## Read first

- `Combat.kt`: `Condition`, `conditionFor`, `conditionChip`. `Fighter.kt`: `combatToText`, `conditionsFromText`
- `FightLog.kt`: `changeStats`, `rebaseConditions`, `asOneAction`. `Notices.kt`: complete
- `SavedConditions.kt`: complete. `ActionOverlay.kt`: `submitCondition`, `applyCondition`

## Steps

- [ ] 1. Data model and saving
  - Change: `Combat.kt`:
    ```kotlin
    /** Happens every turn. [amount] is null if it is rolled. */
    data class ConditionEffect(val isHealing: Boolean, val amount: Int?, val atEnd: Boolean = false)
    data class Condition(val name: String, val lastRound: Int?, val effect: ConditionEffect? = null)
    fun conditionFor(name: String, turns: Int?, isTurnOver: Boolean, round: Int = GroupManager.currentRound, effect: ConditionEffect? = null)
    data class SavedCondition(val name: String, val turns: Int?, val effect: ConditionEffect? = null) // SavedConditions.kt
    ```
  - `FightLog.rebaseConditions` creates new conditions and must pass `it.effect` on. **Otherwise effects vanish when continuing a fight.** `SavedConditions.add` does the same with `normalized`.
  - Save format, for fights, templates and `conditions.txt`: a third part only if there is an effect: `name:turns:D5`, `name::H10`, `name:2:D` (D damage, H healing, no number: rolled). An `E` at the end means the end of the turn: `name:3:D5E`, `name::HE`. Read it with `Regex("([DH])(\\d*)(E?)")` and `matchEntire`. `internal fun effectToText(effect: ConditionEffect): String` and `internal fun effectFromText(text: String?): ConditionEffect?`. Unknown text or a number outside 1 to 9999 is null: the condition stays, without an effect.
  - Reading: split at ":" into three parts instead of `substringAfter`. Names are encoded and contain no ":".
  - Test: `CombatTest`: "Brennend" 3 turns with D5, the same with D5E, "Von; Hexe,:" without a limit with H and with HE arrive through `Fighter.toString` and `Data.getFighterFromLine`. A condition without an effect writes the same text as before. The old line `Blind:2,Taub:` loads. `Blind:2:X9` loads without an effect. `RecoveryTest`: the effect is still there after `Data.restoreFromLines` in round 2. `SavedConditionsTest`: the same, old file and new file.
  - Check: `./check.sh CombatTest RecoveryTest SavedConditionsTest`, then `./check.sh`
  - Commit: "Save effects of conditions"

- [ ] 2. Messages with a button, and the cause in the log
  - Change: `Notices.kt`: `class NoticeButton(val label: String, val onClick: () -> Unit)`. `Notice` and `Notices.show` get the last parameters `button: NoticeButton? = null, isForTurn: Boolean = false`. A message with `isForTurn` behaves like a sticky one in `noticeHost`, but `Notices.show` may push it out like one that vanishes, so a round event is never lost because of it. The button closes the message and then calls `onClick`.
  - `NoticeButton` has a third value `val closes: Boolean = true`. With false the message stays. `plans/waiting-list.md` needs that.
  - The button is only shown while `!Overlay.isActive`: opening a window from it would replace a question that still waits for its answer.
  - Change: `FightLog.changeStats` gets the last parameter `cause: String? = null`, stored as `FightEvent.text`. `describe` appends " (cause)" directly after "Schaden" or "geheilt" if `text` is not blank.
  - Test: `FightLogTest.describeFormatsEveryEventKind`: add "Mira: 5 Schaden (Brennend), TP 15/20" and "Mira: 5 geheilt (Regeneration), TP 17/20". `NoticeTest`: one sticky, one `isForTurn`, then two normal ones: the sticky one is still there. `UiDriver`: a click on the button runs it and closes the message, with `closes = false` the message stays. No button while a window is open.
  - Check: `./check.sh FightLogTest NoticeTest`, then `./check.sh`
  - Commit: "Show messages with a button and the cause of damage"

- [ ] 3. Apply the effects
  - Change: `Fighter.kt`: in the body, not in the constructor: `/** So going back and forward does not apply effects twice. */ var beginEffectsRound = 0` and `var endEffectsRound = 0`.
  - Change: `Notices.kt`: `private fun applyEffects(fighter: Fighter, atEnd: Boolean)`. Order in `advanceTurn`: close all messages with `isForTurn`, collect `activeBefore` as today, `applyEffects(current, atEnd = true)` **before** `GroupManager.nextTurn()`, then `nextTurn()`, refill the counters, `applyEffects(newCurrent, atEnd = false)`. Both only if there is a current fighter.
    - Return if `fighter.isDefeated`. Return if `GroupManager.currentRound` is not above `endEffectsRound` or `beginEffectsRound`, depending on `atEnd`, otherwise set it.
    - Conditions whose `effect.atEnd` equals `atEnd`, with `remaining(isTurnOver = false)` of null or above 0, in their order.
    - With a number and HP: `FightLog.changeStats(fighter, kind, amount, new, cause = condition.name)` within one `FightLog.asOneAction`. Use `stats.damage` and `stats.heal`. Skip healing that changes nothing, and damage at 0 HP.
    - The rest becomes one message with "Eintragen". Mode `HEAL` if all of them heal, otherwise `DAMAGE`.
  - The message about conditions that ended and the round events are still shown.
  - Test: `NoticeTest`: A and B with 20 HP, B "Brennend" D5 with 2 turns. Forward: B 15, one entry. Back, forward: still 15. Around twice: 10, then 10 again, and the condition is over. Undo: 15.
    - D5 and H3 on one fighter at 10 of 20: 8, one undo restores 10. D30: 0 HP, the text contains "Bei 0 TP", the turn stays there.
    - H10 at full HP: no entry. D without a number: no entry, message with a button, gone after the next turn. Defeated: nothing.
    - At the end: A has the turn, 20 HP, D5E with 1 turn. Forward: A 15, B has the turn, the condition is over. Back, forward: still 15.
    - A with D5E and B with D3: forward gives two messages. First undo: only B is restored, second undo: A too.
    - A is a monster with 5 HP and D5E: forward: A is at 0, B has the turn. The only fighter with D2 and D3E: forward takes 5 in total.
  - Check: `./check.sh NoticeTest`, then `./check.sh`
  - Commit: "Apply effects of conditions every turn"

- [ ] 4. Enter and see them
  - Change: `ActionOverlay.kt`: the row from "Behavior" as `smallButton` (cycles like `Share.next`) and `amountField(width = 60.dp)`, then the `smallButton` "Zugbeginn" / "Zugende". All three have to fit into one row of 320 dp: check it in the screenshot. Enter there applies the own condition if it has a name, otherwise nothing. "Zahl" is `sumOf`; 0 counts as no number.
  - `applyCondition` gets the last parameter `effect: ConditionEffect? = null`. `submitCondition` gets `defaultEffect: ConditionEffect? = null`, like `defaultTurns`. "Speichern" stores the effect. In "Bearbeiten" the label of a saved condition also contains it.
  - Change: `conditionChip` gets the condition instead of the name. `internal fun effectLabel(effect: ConditionEffect): String`: "(−5)", "(+10)", "(−?)", "(−5, Ende)", with the character "−".
  - The `contentDescription` "<Name> entfernen" stays without the effect.
  - Test: `ActionTest`: choose "Je Zug: Schaden", type 5, own condition "Brennend": the fighter has D5, the chip shows "Brennend (−5)" and is red (`colorAt`). Save it and use it on another fighter. With "Zugende": "Brennend (−5, Ende)", and saved and used again it is still at the end. `twelveSavedConditionsKeepFieldsAndButtonsVisible` still passes with "Je Zug: Schaden" chosen (screenshot).
  - README: one line.
  - Check: `./check.sh ActionTest`, then `./check.sh`
  - Commit: "Enter damage and healing of conditions"

## Risks

- An older version of the app shows conditions with an effect as unlimited, and drops them from the saved conditions. It must not be used on the same files afterwards.
- `Condition(...)` is created in several places. Search with `grep -rn "Condition(\|conditionFor(" composeApp/src/jvmMain`.

## Done when

- [ ] `./check.sh` passes
- [ ] Click through by the user: "Brennend" with 5 and with no number, once at the end of the turn, a few turns, back and forward, undo, save and continue.
