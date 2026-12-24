# DnD Fight Manager

Desktop app that runs D&D fights: turn order, rounds, HP, conditions, groups, templates. Kotlin, Compose Desktop. Fights can be sent here from the separate app Dungeon-Master-Manager, and results go back to it.

## How to work

1. If you were given a plan (`plans/<name>.md`), follow it. It was written by someone who read the code. Read the files it names, not the whole project.
2. If there is no plan and the feature touches more than about 3 files, write one from `plans/TEMPLATE.md` first and ask the user to confirm it.
3. Run `git status`. Leave changes you did not make alone. Work on the branch named in the plan, never on `master`.
4. Do one step of the plan at a time. After each: `./check.sh <TestClass>`. Before each commit: `./check.sh` (usually under a minute).
5. Commit after every step that works. Add files by name, never `git add -A`. Do not push.
6. Tick off finished steps in the plan, so someone else can continue.

Stop and ask the user instead of guessing when:
- the code does not match the plan (a named class or function is missing)
- the same error is still there after 3 different attempts
- you would need a new dependency, a change of the save format that is not in the plan, or to delete a feature

Never do these to get a green check: delete or weaken a test, catch and ignore an exception, or report something as tested that you did not run.

## Rules

- Search for an existing composable or helper before you write a new one. Change only what the feature needs: no reformatting, renaming or cleanup elsewhere.
- Files saved by older versions must still load. Add a test with an old file whenever a format changes.
- Do not add dependencies or modules. The app is packaged offline by NixOS with a pinned dependency list.
- `Exchange.kt` is identical in this app and in `Dungeon-Master-Manager` (expected in the folder next to this one). It may use only the JDK. Change both copies together and raise `FORMAT_VERSION` if an older app would misunderstand the new files.
- Automation of something the user does by hand is optional and off by default. Ask before replacing or deleting the user's work.
- Do file work in `withContext(Dispatchers.IO)` and show failures to the user. Rethrow `CancellationException`.
- Set text colors explicitly, also for disabled buttons. The defaults are often unreadable here.
- Comments explain why, not what. Write them in English.
- Tests and experiments must never touch the user's real data in `~/DnD-Fight-Manager-KMP` and `~/.dnd-exchange`. Gradle tests already use a separate home folder.
- The UI is in German. Keep the look of this app and do not copy the style of the Dungeon Master Manager.

## Where things are

Code is in `composeApp/src/jvmMain/kotlin/de/luca/dnd_fight_manager_kmp/`, tests in `composeApp/src/jvmTest/`.

- `App.kt`: main window, top and bottom bar, the menu "Extra Funktionen" (`extraMenusPopup`), notepad, templates
- `GroupManager.kt`: the state of the fight, such as `fighters`, `currentIndex`, `currentRound`, `nextTurn()`
- `Fighter.kt`, `Group.kt`: a fighter and a group, how they are drawn and how they are saved
- `Combat.kt`: HP, AC and conditions. `EndFight.kt`: summary at the end
- `Data.kt`: save files and templates. `Overlay.kt`: popups. `Util.kt`: text fields and color picker
- `FightInbox.kt`, `DungeonMasterLink.kt`: exchange with the Dungeon Master Manager

## Recipes

- **New popup:** `Overlay.showOverlay({ combatOverlay("Titel") { ... } })`, like `showEndFightOverlay`. It handles focus, Esc and the close button. The default window is small, so check that the buttons at the bottom stay visible.
- **New shortcut:** add a state to `hotkeys/KeyBinds.kt`, set it on key down and reset it on key up like `endFight`, react to it in `App.kt`. Then add it to `Overlay.showHotkeysOverlay` and the table in `README.md`.
- **New saved value:** the save format is text separated by `;;`. Only append at the end of a line, encode free text with `URLEncoder`, and write nothing if the value is unused. Lines without it must look like before and still load. Examples: `Fighter.toString`, `Data.getFighterFromLine`, `CombatTest`.
- **Removing fighters:** use `Group.deleteFighter`, which keeps the turn at the right fighter.
- **Countdowns:** calculate them from the current round like `Condition.remaining`, so going back a turn restores them.
- **Tests:** `GroupManager` and `Overlay` are global. Reset them before and after each test like `CombatTest.clear`. Screens: `UiDriver` clicks by label and types, example `ActionTest`. `SHOTS=<folder> ./check.sh <TestClass>` saves the screenshots.

## Report when done

In a few lines: what works and how to use it, what differs from the plan, what you tested and how, what nobody tested. If you could not look at the UI yourself, say so and list what the user should click through.
