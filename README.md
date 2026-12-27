# Spendly

Spendly is a native Android expense tracker that keeps everything on your phone. There are no accounts, no cloud sync and no analytics. The only thing it ever goes online for is a public exchange-rates file, used to add up spending in different currencies; nothing about you or your expenses is sent, and the app works the same with no connection.

It is built with Kotlin, Jetpack Compose and Room. It can read debit alerts from bank SMS messages on the device and turn them into expenses, exports to CSV, and ships five home screen widgets.

https://github.com/user-attachments/assets/2452b959-6baa-410a-b77b-9c195d9d205b

<p align="center">
  <a href="https://github.com/AzimAbdulla10/Spendly/releases/latest/download/Spendly.apk"><img src="https://img.shields.io/badge/Download-APK-3FBF85?style=for-the-badge&logo=android&logoColor=white" alt="Download the APK" height="44"></a>
</p>

<p align="center"><sub>Android 8 or later. Open the APK on your phone and allow your browser to install unknown apps when asked. Every version is on the <a href="https://github.com/AzimAbdulla10/Spendly/releases">Releases</a> page.</sub></p>

## Contents

- [Features](#features)
- [Screenshots](#screenshots)
- [Privacy](#privacy)
- [Tech stack](#tech-stack)
- [Project structure](#project-structure)
- [Getting started](#getting-started)
- [Testing](#testing)
- [Design notes](#design-notes)

## Features

**Tracking**
- Add an expense in one screen: an item name, a date, an amount keypad and a category. The same screen edits or deletes an expense later, and a delete can be undone for a few seconds.
- Start typing an item and Spendly suggests ones you have bought before; a tap fills in the item, its category and its last amount. For anything new, the category follows the words ("Uber" is Transport) until you choose one.
- Say who an expense is for: just you, a split bill where only your share counts, something someone will pay you back for, or something already paid back. Home shows how much is still owed to you, and Activity marks it paid in one tap.
- Every expense keeps the currency it was paid in. Add expense remembers the last currency you used, so it follows you when you travel, and totals are shown in one display currency chosen in Settings. Each expense in another currency stores the exchange rate of its own day, so past totals don't move when rates do.
- An optional monthly budget, with what is left of it shown on Home.

**Seeing where the money goes**
- Home opens on the current month, with arrows to step through months and a month picker for longer jumps. It shows the month's total against the budget, a ring for the leading category that opens its expenses, a tappable tile for the last seven days, the three biggest categories and recent expenses.
- Activity lists every expense by day, newest first, with day totals, a total for each earlier month, search and filters for category and for expenses that need review. A search or filter shows how many expenses it found and what they come to.
- Calendar shows a month grid with each day shaded by how much was spent, a dot on today, and the expenses for the selected date. An expense can be added straight onto a past day.
- Insights has a six-month or seven-day trend chart with the category breakdown, and says how much more or less you have spent than by the same day last month. Tapping a category there or on Home opens its expenses. In Weekly mode a grid in the style of GitHub's contribution graph shows the week by day and time of day.

**Subscriptions**
- Keep a list of the plans you pay for (Netflix, a gym, a yearly Amazon Prime) with what they cost each month and each year. A plan never adds to Spent on its own: each renewal counts once, as an expense, through your bank's SMS, your credit card bill, or one tap on Add for anything paid another way.
- Turn any expense into a plan with the repeat button on Edit expense. Spendly also notices payees that charge about the same amount at a steady interval and offers "Looks like a subscription"; nothing is tracked until you tap Track.
- Reminders before a free trial ends, before each charge of a plan you mean to cancel, and a week before yearly renewals. Their buttons (I've cancelled, Keep it, Add expense) work without opening the app.
- When your bank's AutoPay notice names a plan you meant to cancel, or already cancelled, Spendly warns you before the money goes.

**Bank SMS**
- Incoming SMS, and the last 90 days of the inbox on request, are parsed on the device with regular expressions. Only debits that name an account (`a/c`, `acct` or `account`) are recorded. Payments that failed, were reversed or are only due later, credits, card and wallet alerts, FASTag messages and texts from ordinary phone numbers are skipped.
- Common Indian merchants are categorised automatically, and changing a payee's category is remembered for its next SMS.
- Expenses Spendly is unsure about are marked for review and can be confirmed with one tap, or all at once.
- A notification confirms each recorded expense, and tapping it opens that expense.

**Your data**
- Export every expense and subscription to a CSV file, and import it back on this or another phone. Importing the same file twice adds nothing.

**Home screen widgets**

Five widgets, all sized to fill their space on launchers such as One UI:

| Widget | Shows |
| --- | --- |
| Overview | The month's total, a category split bar and its legend with amounts |
| This week | Spend for each of the last seven days, with a badge against the week before |
| Recent | Latest expenses with amounts and times, a review count and payees from SMS |
| Today | Today's spend against your daily average, with a bar that turns amber and then red as you near and pass it |
| Quick add | Shortcuts that open Add expense with a category chosen |

Widget settings apply instantly and cover a dark or light base, transparency, three colour styles (Tinted, Data and Figures) and an option to hide amounts.

**Appearance and motion**
- Themes: Auto, Light, Dark and Black (true black for OLED screens).
- Add expense grows out of the + button, the total counts up to its new value, a saved expense folds the Save button into a tick, and a new row slides into the list. All of it follows the system animation setting.

## Screenshots

<table>
  <tr>
    <td align="center"><img src="docs/screenshots/home.png" width="230"><br>Home</td>
    <td align="center"><img src="docs/screenshots/activity.png" width="230"><br>Activity</td>
    <td align="center"><img src="docs/screenshots/add-expense.png" width="230"><br>Add expense</td>
  </tr>
  <tr>
    <td align="center"><img src="docs/screenshots/insights-monthly.png" width="230"><br>Insights, monthly</td>
    <td align="center"><img src="docs/screenshots/insights-weekly.png" width="230"><br>Insights, weekly</td>
    <td align="center"><img src="docs/screenshots/calendar.png" width="230"><br>Calendar</td>
  </tr>
  <tr>
    <td align="center"><img src="docs/screenshots/settings.png" width="230"><br>Settings</td>
    <td align="center"><img src="docs/screenshots/widget-settings.png" width="230"><br>Widget settings</td>
    <td align="center"><img src="docs/screenshots/widgets.png" width="230"><br>Overview and Today widgets</td>
  </tr>
</table>

The screenshots use the demo expenses from Settings, Load sample data.

## Privacy

- No analytics, no accounts and no remote services. The internet permission is used for one thing: downloading a public exchange-rates file. No request carries anything about you or your expenses.
- Expenses live in a local Room database and preferences in the app's private storage. Android backup and device transfer are switched off for the app, so nothing is copied to a cloud account.
- The only permissions are `READ_SMS` and `RECEIVE_SMS`, used to parse bank debit alerts locally, and `POST_NOTIFICATIONS`, used only for the alert shown when an SMS expense is recorded and for subscription reminders. Reminders come from a WorkManager job that reads the local database every few hours; it makes no network requests. SMS is read only after you grant the permission in Settings, and a switch there turns it off again. Message text is never written to the system log.
- Expenses can be exported to a CSV file from Settings, and all data can be deleted there too.

## Tech stack

| Area | Choice |
| --- | --- |
| Language | Kotlin 2.3 (JVM toolchain 17) |
| UI | Jetpack Compose, Material 3 |
| Widgets | Jetpack Glance |
| Reminders | WorkManager 2.7 |
| Architecture | MVVM with a repository, Kotlin Coroutines and Flow |
| Storage | Room 2.7 and SharedPreferences |
| Navigation | Navigation 3 with typed `NavKey` destinations |
| Build | Gradle 9, Kotlin DSL and a version catalog |
| Android | `minSdk` 26, `targetSdk` 35, `compileSdk` 36 |

## Project structure

```
app/src/main/kotlin/com/example/spendly/
  MainActivity.kt, Navigation.kt      Single activity, screen routing and transitions
  SpendlyApplication.kt               Database, repository, preferences and widget refresh
  data/                               Room entities, DAO, repository, preferences, sample data
  sms/                                SMS parser, AutoPay notices, reader, receiver and notifier
  subscriptions/                      Renewal dates, reminders, suggestions, the reminder job and its notifications
  widget/                             Glance widgets, their data and the widget settings screen
  ui/
    home/  calendar/  insights/       Main screens
    activity/  categories/  settings/ Lists and preferences
    transaction/                      Add and edit expense screens
    subscriptions/                    Subscriptions screen and the add / edit sheet
    components/                       Dock, charts, rows, reveal and motion helpers
    theme/                            Colours, typography, theme tokens and motion
```

## Getting started

### Requirements

- Android Studio (current stable) or the command line
- JDK 17
- Android SDK Platform 36

### Build and run

```bash
# Debug build, for an emulator
./gradlew assembleDebug
./gradlew installDebug
adb shell am start -n com.example.spendly/.MainActivity

# Release build for a phone (signed with the debug key, so it installs over a debug build)
./gradlew assembleRelease
```

Output:

- `app/build/outputs/apk/debug/app-debug.apk`
- `app/build/outputs/apk/release/app-release.apk`

The release build starts faster and animates more smoothly than debug, so use it to judge performance.

## Testing

```bash
./gradlew testDebugUnitTest
```

The unit tests cover the SMS parser (including bank alert formats that must be skipped, sender filtering and categories), AutoPay notices, renewal dates, reminders and subscription suggestions, CSV export and import, the sample data and the period picker. Room migrations and the subscription DAO run on a device or emulator with `./gradlew connectedDebugAndroidTest`.

## Design notes

- A dark bento layout: a near-black background with opaque tiles, 24 dp corners and no borders. One emerald green carries the colour: each screen's main tile, the + button and Add expense. Every other tile is charcoal, and categories keep their own colour on small dots and icons.
- Space Grotesk for figures, Geist for text, sentence case throughout, and vector icons instead of emoji.
- A floating pill navigation bar with a green add button. Content fades out above it, and every scrolling screen ends with enough room to clear it.
- Motion is short and calm: arrivals slow into place, exits speed away, and only touch feedback springs.
