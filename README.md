# DnD Fight Manager KMP

A Desktop application built with **Kotlin Multiplatform** and **Compose Multiplatform** to manage Dungeons & Dragons (DnD) encounters. It helps Game Masters (GMs) easily track combat rounds, manage fighter initiatives, and organize groups of monsters and players.

## Features

- **Encounter Management:** Track your encounters and switch between different fight setups.
- **Group Management:** Add and organize groups of fighters for quick setup.
- **Fighter Management:** Add individual fighters, track their stats, and automatically sort them by initiative.
- **Hit Points & Conditions:** Track HP, temporary HP and AC per fighter, apply damage and healing, and add conditions that count down by the turns of the fighter. Defeated monsters are skipped.
- **Multi-Target Actions:** Apply damage (full, half, or double), healing, temporary HP, or conditions to several fighters at once in a single undoable step.
- **Damage & Healing Sums:** Type sums like `8+5+3` directly into damage and healing fields; the action button previews the total.
- **Saved Conditions:** Save frequently used custom conditions with optional durations across fights.
- **Condition Effects:** Conditions can deal damage or heal automatically at the start or end of each turn (or prompt to roll), with color-coded chips and undo support.
- **Fighter Counters:** Add up to 6 custom counters per fighter (with optional maximum and automatic per-turn refill), saved with fights and templates.
- **Death Saving Throws:** Characters at 0 HP show clickable success/failure death save markers ("stabil" / "tot") that reset on healing and restore on undo.
- **Messages & Visual Feedback:** HP buttons flash red or green on change, and short status messages report multi-target actions, fallen fighters, ending conditions, undos, and save results.
- **Turn Tracking:** Easily navigate through the initiative order. The app keeps track of the current fighter and automatically increments the round counter when a full round is completed.
- **Fight Log:** Automatically records damage, healing, conditions, arrivals, and round notes in a dark console view that can also be opened in its own window during a fight, with undo support, save/load, and export to the Dungeon Master Manager.
- **Save & Load:** Persist your encounter data by saving and loading it, so you never lose your progress during a session.
- **Crash Recovery:** Automatically backs up the active fight (including turn order, round, and conditions) and offers to restore it on the next start.
- **Notepad:** A built-in notepad for keeping track of encounter-specific notes or GM secrets.
- **Round Events:** Lines starting with `Runde <n>:` in the notes trigger a sticky reminder message when that round begins.
- **Clear All Data:** Reset the entire application (without touching the saves) by clearing all fighters and groups.
- **Fighter Cloning:** Quickly copy existing fighters to manage swarms or groups of identical enemies.
- **Fights from the Dungeon Master Manager:** "Start fight" in that app opens the fight here, with one group per monster or NPC. "Infos" on a fighter shows its notes, image and PDF in that app. "Kampf beenden" sends a log and the remaining HP of NPCs and monsters back, after you confirmed what to keep. The exchange format is in `Exchange.kt`, which is identical in both projects.
- **Reinforcements & Prepared Fights:** Request more fighters from the Dungeon Master Manager during a running fight (Alt+D) or open prepared fights directly from the Load window.
- **Waiting List:** Keep prepared fighters waiting outside the fight (Alt+W), set their initiative in advance, and bring them in individually or by team.
- **Turn-Following Infos:** Toggle "Infos folgen dem Zug" (Alt+I) to keep an entity window in the Dungeon Master Manager updated to whoever has the turn.
- **Templates Management:** Create, manage, and utilize fighter templates to quickly add pre-configured fighters to any encounter.

## Hotkeys

| Key Combination | Action |
| :--- | :--- |
| **H** | Open this hotkey help menu |
| **Alt + G** | Open groups list |
| **Alt + Shift + G** | Add new group |
| **Alt + F** | Add new fighter |
| **Alt + O** | Sort fighters by initiative |
| **Alt + E** | Show the current fighter in the Dungeon Master Manager |
| **Alt + K** | End the fight and send the result to the Dungeon Master Manager |
| **Alt + D** | Add fighters from the Dungeon Master Manager |
| **Alt + W** | Open waiting list |
| **Alt + I** | Toggle "Infos folgen dem Zug" |
| **Alt + R** | Open fight log and add round note |
| **Alt + Z** | Undo last change |
| **Alt + A** | Apply damage, healing, or condition to several fighters |
| **Alt + S** | Save menu |
| **Alt + L** | Load menu |
| **Alt + N** | Open notepad |
| **Alt + T** | Manage templates |
| **Alt + C** | Copy current fighter |
| **Alt + Backspace / Delete** | Delete current fighter |
| **Alt + Shift + Backspace / Delete** | Delete EVERYTHING (with confirmation) |
| **Arrow Left / Up** | Previous fighter |
| **Arrow Right / Down** | Next fighter |
| **Enter / Shift + Enter in field "Zahl"** | Damage / Heal |
| **Esc** | Close active menu / popup |

## Technology Stack

- [Kotlin Multiplatform (KMP)](https://www.jetbrains.com/help/kotlin-multiplatform-dev/get-started.html)
- [Compose Multiplatform](https://www.jetbrains.com/lp/compose-multiplatform/)
- Desktop (JVM) Target

## Project Structure

This is a Kotlin Multiplatform project targeting Desktop (JVM).

* `composeApp/src` contains the application code.
  - `commonMain` is for code that’s common for all targets.
  - `jvmMain` is the Desktop (JVM) specific part.

## Build and Run

To build and run the development version of the desktop app, use the run configuration from the run widget in your IDE’s toolbar or run it directly from the terminal:

### On macOS/Linux
```shell
./gradlew :composeApp:run
```

### On Windows
```shell
.\gradlew.bat :composeApp:run
```

## Packaging

You can package the application into native distributions (like `.dmg` for macOS, `.msi` for Windows, and `.deb` for Linux).

```shell
./gradlew :composeApp:packageDistributionForCurrentOS
```
