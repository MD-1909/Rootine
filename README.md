<p align="center">
  <img src="docs/logo.svg" width="180" alt="Rootine logo">
</p>

<p align="center">
  <b>A routine keeper for Android that lives on your home screen.</b><br>
  Dark, terminal-styled and PDA-inspired, with blue accents.
</p>

<p align="center">
  <img src="https://img.shields.io/badge/Android-10%2B-3794FF?logo=android&logoColor=white" alt="Android 10+">
  <img src="https://img.shields.io/badge/Kotlin-Jetpack%20Compose-3794FF?logo=kotlin&logoColor=white" alt="Kotlin + Compose">
  <img src="https://img.shields.io/badge/license-MIT-3794FF" alt="MIT license">
</p>

---

Rootine keeps three kinds of things in front of you so nothing slips, with work, offline and sleep time shown in the background for context:

| | What it is | Examples |
|---|---|---|
| **Schedule** | Fixed daily time blocks. Read-only on the widget. | Exercise, meals, reading, namaz |
| **Tasks** | Untimed tasks that repeat on chosen weekdays. | A chore every Wednesday, something every day |
| **Reminders** | One-off items for today, with an optional alert. | A delivery, an errand, a call to make |

Tasks and reminders are struck off by tapping anywhere on the row, shown with a small **√** whose bar carries on as the strike-through. Long titles wrap onto extra lines. In the app, long-press a reminder to edit it.

## Screenshots

<sub>Rendered mockups of the current UI with demo data (source: [`docs/design/readme-mockups.html`](docs/design/readme-mockups.html)).</sub>

<table>
  <tr>
    <td align="center"><img src="docs/screenshots/widget.png" width="250"><br><sub>Home screen widget</sub></td>
    <td align="center"><img src="docs/screenshots/quickadd.png" width="250"><br><sub>Quick add from the widget</sub></td>
    <td align="center"><img src="docs/screenshots/nownext.png" width="250"><br><sub>~/root/ine · Now·Next</sub></td>
  </tr>
  <tr>
    <td align="center"><img src="docs/screenshots/waterfall.png" width="250"><br><sub>~/root/ine · Waterfall</sub></td>
    <td align="center"><img src="docs/screenshots/routine.png" width="250"><br><sub>~/root/ine · List with span markers</sub></td>
    <td align="center"><img src="docs/screenshots/blueprint.png" width="250"><br><sub>./blueprint</sub></td>
  </tr>
  <tr>
    <td align="center"><img src="docs/screenshots/settings.png" width="250"><br><sub>./settings</sub></td>
    <td></td><td></td>
  </tr>
</table>

## Features

### Home screen widget
The app is designed to be used mostly through a full-page widget: the schedule across the top, tasks and reminders side by side below.
- **Schedule (top)** — a 4-hour timeline: the current hour plus the next three. A red **NOW** line tracks the time and elapsed time is dimmed. Overlapping blocks share the full width and are layered; blocks that overlap or touch always get different colours, and every title stays visible. **▲ / ▼** shift the window 2 hours to look back or ahead; it snaps back to now after a minute idle (or tap the orange **↺** range).
- **Tasks (bottom left)** — today's weekly tasks with a done count. Tasks carried over from an earlier day are tagged with the day they came from (e.g. `◂WED`).
- **Reminders (bottom right)** — today's one-off items plus a **+** button that opens a quick-add pop-up directly over the home screen.

### ~/root/ine (the day view)
- Browse past and upcoming days with **◀ ▶**; the day shows as a path (~/root/ine/today, ~/root/ine/2027-01-03) and tapping it jumps back to today.
- Four day views, switched with the tabs or by swiping sideways on the schedule (the view follows your finger and the tab highlight slides along): **List**, **Waterfall** (full-day timeline like the widget), **Now·Next** (current block with progress plus countdowns) and **Log** (the day as a terminal printout).
- **./blueprint** is where you define the daily time blocks and weekly tasks that every day is built from.

### Work, Offline and Sleep (optional)
Three background spans, each set up in Settings, shown as hatched bands and start/end markers. They are context only: never highlighted as "now".
- **Work** (purple): hours and days, 9 AM–5 PM Mon–Fri by default. Never alerts.
- **Offline** (green): screens down from a start time until you wake up. Optional alert before it starts.
- **Sleep** (indigo): bedtime to wake-up. Optional alert before bedtime.
- Each can be shown on or hidden from the widget's timeline.

### Namaz (optional)
- A single toggle in Settings turns off everything namaz-related.
- Jamat times for all five prayers, plus an optional **Jumu'ah** time that replaces Dhuhr on Fridays.
- Notifications a configurable number of minutes before jamat (15 by default).
- Namaz blocks appear on the timeline automatically, in teal.

### Notifications
- Each schedule block can have its own alert, either at the start time or X minutes before.
- Reminders can have a date and time; the notification has a **√ Done** action.
- **End-of-day review** (optional, 9 PM by default): lists unfinished weekly tasks and lets you move them to tomorrow or cancel them, all at once from the notification or one by one in the app. When it's off, missed tasks are simply missed.
- Alarms use exact scheduling and survive reboots, time changes and time zone changes.

### Updates
- Settings → **UPDATES**: checks GitHub Releases once a day (can be switched off) and notifies you when a new version is out. **Check for updates** checks on demand.
- The update dialog shows the release notes, then downloads and installs the signed APK. Android asks you to allow installs from Rootine the first time and may ask you to confirm each update.

### Carry-over rules
- Struck-off reminders disappear the next day; unfinished ones carry over until done.
- A reminder with an alert on a future date stays out of the list until that day begins.
- Tasks and reminders are listed A–Z, with struck-off items below open ones.
- Weekly tasks follow the end-of-day review setting above.
- The day rolls over at midnight.

## Install

Download the latest APK from [Releases](https://github.com/MD-1909/Rootine/releases) and open it on your phone (allow installs from your browser or file manager when asked).

## Building

Requirements: the Android SDK (API 36) and a **JDK 21** that Gradle can find.

```sh
./gradlew assembleDebug                    # build
adb install -r app/build/outputs/apk/debug/app-debug.apk
./gradlew testDebugUnitTest                # unit tests
```

Gradle picks the JDK through `gradle/gradle-daemon-jvm.properties`, so your shell's `JAVA_HOME` can point to a newer JDK. If your JDK 21 isn't auto-detected, add its path to `~/.gradle/gradle.properties`:

```properties
org.gradle.java.installations.paths=/path/to/jdk-21
```

Local builds take their version from the latest git tag, so they install over a published release without losing data.

After installing, open the app once (it asks for notification permission), then use **Pin widget** in the app or add the widget from your launcher. On Samsung and other aggressive battery managers, set Rootine's battery use to *Unrestricted* so alarms fire on time. The Settings screen shows the status of each permission.

### Releases

Releases are published by the **Release APK** workflow (Actions → Release APK → *Run workflow*). Enter a tag like `v1.2.0`; the workflow runs the unit tests, builds a signed APK with `versionName` 1.2.0 (`versionCode` = major·10000 + minor·100 + patch), and publishes it as a GitHub release. The notes list the commit subjects since the previous release (README-only commits are left out), so write commit subjects as user-facing changes. The in-app updater shows these notes.

Signing uses the repository secrets `KEYSTORE_BASE64`, `STORE_PASSWORD`, `KEY_PASSWORD` and `KEY_ALIAS`. To sign local builds with the same key, create a gitignored `keystore.properties` in the project root:

```properties
storeFile=/path/to/rootine-release.jks
storePassword=...
keyPassword=...
keyAlias=rootine
```

Without it, builds fall back to the standard debug key.

## Tech

- **Kotlin**, **Jetpack Compose** (app) and **Jetpack Glance** (widget)
- The timeline is drawn on a `Canvas` into a bitmap so the widget keeps its terminal look
- State is stored as a single JSON file (`kotlinx.serialization`) behind a `StateFlow`; every change reschedules alarms and refreshes the widget
- `AlarmManager` exact alarms for notifications, plus a light 5-minute tick to keep the widget current

```
app/src/main/java/com/whytshadow/rootine/
├── data/      models, JSON repository, state actions
├── domain/    day planning: timeline, tasks, reminders, alarm events, 12h formatting
├── notify/    alarm scheduling, notifications, broadcast receivers
├── widget/    Glance widget + timeline renderer
└── ui/        Compose screens (~/root/ine day views, Blueprint, Settings), quick-add pop-up
```

Design mockups (widget styles, day views, swipe indicators, widget layout and strike styles) are in [`docs/design`](docs/design).

## License

[MIT](LICENSE)
