# No blur, Shift+Enter heals, marked events, reviving after three saves

Status: planned
Branch: `small-improvements`, created from `master`
Other app: not affected

## Goal

Four small changes: windows open without the slow blur, Shift+Enter heals instead of damaging, recognised events are marked in the notes, and three successful death saving throws offer to revive the character.

## Behavior

- **Blur**: the fight behind an open window is no longer blurred. The dark layer in front of it stays.
- **Shift+Enter** in the field "Zahl" of a fighter heals, Enter still damages. In the window "Aktion" the same applies in the modes "Schaden" and "Heilen": Shift+Enter always heals. In "Temp. TP" both keys give temporary HP.
- **Events**: in the notes, a line that will remind the user has a light purple background, matching the purple of the app. If its round has begun or is over, the background is gray. Lines that do not work ("Runde5: ...", "Runde 1: ...", nothing after the colon) stay unmarked, so the user sees the mistake.
- **Three successes**: the third green box opens the window "Drei Rettungswürfe geschafft" with the text "<Name> wiederbeleben?", a field "TP" containing 1, and the buttons "Wiederbeleben" and "Nur stabil".
  - Enter in the field is "Wiederbeleben". It heals by that number, is in "Verlauf" as healing and can be undone. Afterwards the three successes are there again, without the window.
  - "Nur stabil", Esc and the X only close the window. "stabil" is shown as before. A click on "stabil" opens the window again.
  - An empty field or 0 does nothing and focuses the field.
  - Not opened if three failures are marked.

## Not included

- Nothing for three failures. No dice.
- The shadows and animations stay.
- No marking in the Dungeon Master Manager.

## Decisions

- The blur is the cause: rendering one frame with ten fighters and an open window at 1920x1050 took 150 ms with it and 20 ms without (software rendering; a graphics card is faster, but does the same work).
- The window asks instead of reviving by itself, because the official rule is only "stable at 0 HP".

## Read first

- `Combat.kt`: `combatLine`, `deathSavesRow`, `amountField`, `sumOf`. `ActionOverlay.kt`: `submitAmount`
- `Notices.kt`: `eventsOf`. `App.kt`: `notepadContent`

## Steps

- [x] 1. Remove the blur
  - Change: `App.kt`: delete the line `.blur(if(Overlay.isActive) 3.dp else 0.dp)` and its import.
  - Test: none, the full run is enough.
  - Check: `./check.sh`
  - Commit: "Remove the slow blur behind windows"

- [x] 2. Shift+Enter heals
  - Change: `amountField` gets the parameter `onShiftEnter: () -> Unit = onEnter`, called for Enter and NumPadEnter if `event.isShiftPressed`. `combatLine` passes `{ use(FightEventKind.HEALING, CombatStats::heal) }`.
  - `submitAmount` gets the parameter `mode: ActionMode = activeMode` and uses it instead of `activeMode`. Shift+Enter passes `HEAL` in `DAMAGE` and `HEAL`, otherwise `activeMode`. Callers use a lambda now, because `::submitAmount` no longer fits `() -> Unit`.
  - `UiDriver.press` gets a last parameter `shift: Boolean = false`, passed as `isShiftPressed` to both events.
  - Add to `Overlay.showHotkeysOverlay`: "Enter / Shift + Enter im Feld \"Zahl\"" to "Schaden / Heilen". The same in the table in `README.md`, in English.
  - Test: `ActionTest`, copy `sumInFighterListAppliesTotalDamage`: 10 of 20 HP, "5" and Shift+Enter: 15. Then "5" and Enter: 10. In "Aktion", mode "Schaden", one target at 10 of 20: "4" and Shift+Enter: 14.
  - Check: `./check.sh ActionTest`, then `./check.sh`
  - Commit: "Heal with Shift and Enter"

- [x] 3. Mark events in the notes
  - Change: `Notices.kt`: `private val EVENT_LINE = Regex("""^runde\s+(\d+)\s*:\s*(.+)$""", RegexOption.IGNORE_CASE)` and `internal fun eventIn(line: String): Pair<Int, String>?`: round and trimmed text, null if there is no match, the text is blank or the round is below 2. `eventsOf` uses it, so marking and reminding never differ.
  - Change: `App.kt`: the `OutlinedTextField` in `notepadContent` gets a `visualTransformation`. Read `currentRound` in the composable and `remember` the transformation with it as key. It returns `TransformedText(marked, OffsetMapping.Identity)`. `marked` is the unchanged text, with `SpanStyle(background, color)` from the start to the end of each line for which `eventIn` is not null.
  - Colors: round above `currentRound`: background `0xFFD1C4E9`, text black. Otherwise background `0xFFE0E0E0`, text `Color.DarkGray`.
  - Never insert or remove characters there: the cursor would jump. This was tried with the versions of this project and works.
  - Put the marking into `internal fun markEvents(text: AnnotatedString, currentRound: Int): AnnotatedString`, so it can be tested.
  - Test: `NoticeTest`: "Runde 5: A\nRunde5: B\nRunde 1: C\nrunde 2 : D\nRunde 7:" in round 3: two spans, 0 to 10 purple and the whole fourth line gray, text unchanged. `roundEventsParseCorrectlyAndTriggerOnlyWhenRoundAdvances` stays as it is.
  - Check: `./check.sh NoticeTest`, then `./check.sh`
  - Commit: "Mark recognised events in the notes"

- [x] 4. Revive after three successes
  - Change: `Combat.kt`: `private fun showReviveOverlay(fighter: Fighter) = Overlay.showOverlay({ combatOverlay("Drei Rettungswürfe geschafft") { ... } })`. Use `amountField` and focus it like in `showActionOverlay` (`withFrameNanos {}` first). `onEscape = Overlay::closeOverlay`.
  - "Wiederbeleben": `sumOf`, must be above 0. `FightLog.changeStats(fighter, FightEventKind.HEALING, number, fighter.stats.value.heal(number))`, then close. `changeStats` already resets the saving throws and restores them with undo.
  - In `combatLine`, `onChange` of `deathSavesRow`: store the new value first. Then open the window if successes went from below 3 to 3 and failures are below 3.
  - `deathSavesRow` gets `onStable: () -> Unit`, the text "stabil" is clickable.
  - Test: `CombatTest.deathSavesPersistResetOnHealingRestoreOnUndoAndHideForMonsters`: after `click("Rettung 3")` the window is open. Add `click("Nur stabil")` there; the rest of the test stays.
  - New test: 0 of 20 HP, "Rettung 3", "Wiederbeleben": 1 HP, no saving throws, one entry `HEALING`. `FightLog.undo()`: 0 HP, 3 successes, `Overlay.isActive` is false. With 3 failures no window opens.
  - Check: `./check.sh CombatTest`, then `./check.sh`
  - Commit: "Offer to revive after three saving throws"

## Risks

- Shift+Enter in "Aktion" must not use the shares "halb" and "doppelt". `applyAmount` already ignores them for `HEAL`.

## Done when

- [x] `./check.sh` passes
- [ ] Click through by the user: open and close windows with a large window, Shift+Enter in the list, type an event, three successes.
