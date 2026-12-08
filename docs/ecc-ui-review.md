# ECC review 2: UI, error handling, accessibility

Date: 2026-12-08 · Branch: `unslop-ui` (919216e) · Read-only: no code changed

This second review covers what the first one ([ecc-review.md](ecc-review.md)) didn't. Three ECC agents ran in parallel, each with a fresh context and the CLAUDE.md conventions:

- **K**: `ecc:kotlin-reviewer` (Compose screens, navigation, widgets)
- **S**: `ecc:silent-failure-hunter` (every catch, runCatching and fallback in the app)
- **A**: `ecc:a11y-architect` (TalkBack, contrast, touch targets, font scaling, motion, widgets; WCAG 2.2 AA)

Each agent re-checked its own findings against the code. On top of that, the coordinator re-read the code behind every finding up to medium severity that touches a crash, lost state or a contrast figure. That covers C1, H3, H4, H5, H7, H8, H9, M1 to M5, M7, M8 and M9. The coordinator also recomputed the contrast ratios independently, blending colours in Oklab the way Compose's `lerp` does. Those figures are within about 0.2 of the agent's and give the same verdicts. The remaining findings rest on the agents' own verification. The a11y audit is from code only: nobody has run TalkBack on a device. Paths are relative to `app/src/main/kotlin/com/example/spendly/`.

| Severity | Count |
|---|---|
| Critical | 1 |
| High | 9 |
| Medium | 15 |
| Low | 11 |
| Info | 2 |

**Cross-cutting fact (A, verified):** `ui/`, `widget/` and `Navigation.kt` have no `semantics`, `Role`, `heading()`, `liveRegion`, `selectable` or `toggleable` calls at all. Icons have content descriptions, and clickable rows merge their children, but nothing else gives TalkBack structure. Most of the accessibility findings come from this one gap.

---

## Status: all fixed (2026-12-08)

Every finding below was fixed on `main`, batch by batch in the suggested order, with unit tests where the logic allows and a check on the emulator.

| Findings | Commits |
|---|---|
| H4, H5, M10, the contrast part of M11 | 7f2bcfd |
| M1 to M5, M9, the state part of H8 | 339cbdd |
| M6, M7, M8, L2, L6 | 20503d5 |
| C1, H1, H2, H3, H6, the announcement part of H8, M12, L7 to L11 | 168151f, 5644374, 1c6f46d, 6d98352 |
| H7, H9, M14, M15, the rest of M11 | 35e71ab, fd69be0 |
| M13 | 5441713 |
| L1, L3, L4, L5 | e6bb286, 96fbd85 |
| Both Info items | 73ea587 |

What these fixes didn't fully cover:

- **TalkBack:** checked with accessibility-tree dumps on the emulator, not a live TalkBack session.
- **M15:** the small icon buttons (month arrows, Settings, close, back, clear search) keep their size. Compose stretches a tap area to 48dp when nothing else is under the finger, which holds for these, but a near-miss was only tested on the row pills (H9), where it didn't hold and was fixed. Keypad keys on short phones stay at 36dp so Add expense fits one screen.
- **M13:** a widget under 150dp tall still shows the split bar without names. At full transparency every style keeps a 45% backing, which helps a lot but doesn't reach 4.5:1 over a very bright wallpaper.
- **L5:** a failure partway through writing can still damage the file. Android's file picker offers no safe replace.
- **Info, widget settings:** Done now always redraws the widgets. The Android 8 to 11 placement path it covers couldn't be reproduced on the API 36 emulator.

---

## Critical

### C1. Add expense: the amount being typed can't be read by TalkBack (A)
- **Where:** `ui/transaction/AddTransactionScreen.kt:439-500`, `ui/components/Animated.kt:240-264` (`RollingText`)
- **Problem:** `RollingText` draws one animated `Text` per character, so TalkBack reads "4", "5", "0" and the symbol as separate pieces. Nothing announces the running amount after a key press, and the keys have no button role.
- **Who it affects:** a blind user can't hear the amount they're entering on the app's main task, and may save a wrong amount.
- **WCAG:** 4.1.2, 1.3.1, 4.1.3
- **Fix (look unchanged):**
  - On the amount row, add `clearAndSetSemantics { contentDescription = "Amount, 450 rupees"; liveRegion = Polite }`.
  - Give the keys `Role.Button`, and read "." as "point".

## High

### H1. Selected state is shown by colour only (A)
- **Where:**
  - Add expense category tiles: `AddTransactionScreen.kt:527-583`
  - Activity filter pills: `ui/activity/ActivityScreen.kt:307-319`
  - `GlassSegmentedControl`, used on Insights, Settings and widget settings: `ui/components/Glass.kt:233-248`
  - Dock tabs: `StitchBottomDock.kt:248-291`
  - Currency chips: `SettingsScreen.kt:273-291`, `AddTransactionScreen.kt:876-889`
  - Month grid cells: `PeriodPicker.kt:106-125`
- **Problem:** TalkBack never says "selected" for any of these. The category tile reads its name twice: once from the icon, once from the label. The `ShareOption` row gives two focus stops, because both the row and its `RadioButton` are clickable (`AddTransactionScreen.kt:1138-1159`).
- **WCAG:** 4.1.2, 1.3.1, 1.4.1
- **Fix:**
  - Use `Modifier.selectable(selected, role = Role.RadioButton/Tab)` on each item, inside a `selectableGroup()`.
  - Set the icon description to null where a label already shows the name.
  - On `ShareOption`, use `RadioButton(onClick = null)`.

### H2. Charts, week bars, heatmap and ring can't be read without a pointer (A)
- **Where:**
  - Home week bars: `ui/home/HomeScreen.kt:659-705`
  - Home ring: `HomeScreen.kt:577-601`
  - Insights trend chart: `ui/insights/InsightsScreen.kt:447-512`
  - Insights heatmap: `InsightsScreen.kt:615-660`
- **Problem:** these only respond to `pointerInput`, so TalkBack and switch users can't select a bar or a cell. Six of the seven daily amounts on Home can't be reached. The heatmap's details (count and largest expense) only appear while a finger is held down. Pointer users can tap instead of dragging, so 2.5.7 is met for them.
- **WCAG:** 1.1.1, 1.3.1, 4.1.2, 2.1.1
- **Fix:**
  - Give each bar and cell a semantics node with its label and amount, `selected`, and an `onClick` that selects it.
  - Put the heatmap popup's text into the cell's description.
  - Merge the ring tile into one node: "Food leads, 20% of this month".

### H3. Calendar day cells read as a bare number (A)
- **Where:** `ui/calendar/CalendarScreen.kt:240-283`
- **Problem:** TalkBack says "14, double tap to activate", with no month, no spend, no "today" and no selected state. The heat level is shown by colour only. Days from the previous and next month are read out as well.
- **WCAG:** 1.3.1, 1.4.1, 4.1.2
- **Fix:**
  - Add `semantics { contentDescription = "14 December, ₹1,200 spent"; selected = … }` to each day.
  - Add `clearAndSetSemantics {}` to the overflow days.
  - Mark the month title with `heading()`.

### H4. Muted text fails contrast in every theme (A, ratios recomputed)
- **Where:** the `textMuted` token: dark `#6E737C` (`ui/theme/Color.kt:20`), light `#8A909C` (`ui/theme/Theme.kt:68`). It's used for real text at 11 to 13sp:
  - Home: "this week" and the weekday letters
  - Insights: category %, trend labels, heatmap labels, "Less/More"
  - Calendar: future dates
- **Ratios:**

| Theme and surface | Ratio | Needed |
|---|---|---|
| Dark tile `#141416` | 3.86:1 | 4.5:1 |
| Dark background | 4.27:1 | 4.5:1 |
| Light white tile | 3.21:1 | 4.5:1 |
| Light background `#ECEEF3` | 2.76:1 | 4.5:1 |

- **WCAG:** 1.4.3
- **Fix:** change the two tokens only. Dark `#7C808A` gives 4.65:1 on tiles. Light `#656B77` gives 4.61:1 on the background and 5.35:1 on white. Muted text stays muted, just readable.

### H5. Light theme: coloured text on tiles fails contrast (A, ratios recomputed)
- **Problems:**
  - **Calendar day numbers on the two strongest heat steps:** `CalendarScreen.kt:258-262` uses `tileBackground`, which is pale in Light. That gives about 2.1:1 on step 3 and 2.8:1 on step 4.
  - **Emerald tile:** muted text (the `inTile` alpha 0.7, `Theme.kt:177`) is about 3.2:1. "Under pace" in the accent green is about 2.8:1 (`HomeScreen.kt:364`). "Over budget" in `BudgetOver` is about 3.1:1.
  - **Elsewhere in Light:** the Add expense item placeholder is about 2.75:1. The SMS scan result (`SettingsScreen.kt:696`) is about 3.4:1. The 11sp category labels on Add expense are about 2.4:1.
  - **Light widgets:** the green and amber badge, the pace line and "View all" are about 2.1 to 2.6:1 (`widget/SpendlyWidgets.kt:391-394, 505, 547-551`).
- **WCAG:** 1.4.3
- **Fix (look unchanged):**
  - **Calendar:** use `OnTintSafe` for heat steps 3 and up in both themes. That gives about 8:1 and 6.1:1 in Light, and 5.2:1 in Dark, up from 4.6:1.
  - **Emerald tile:** set the `inTile` muted alpha to 0.9 in Light only. Use a text-only darker green for "under pace", and `colors.error` for "over budget".
  - **Other Light text:** add a darker text accent for Light, `lerp(hue, Black, 0.45)`, and use it on Add expense and the widgets.

### H6. Settings switches have no label (A)
- **Where:** "Read bank SMS" (`ui/settings/SettingsScreen.kt:458-508`), "Hide amounts" (`widget/WidgetSettingsActivity.kt:180-205`)
- **Problem:**
  - TalkBack lands on "Switch, on" with no name, and only the small switch can be tapped.
  - In Light, the unchecked thumb (white on `#E7E9EE`) is about 1.2:1, so its position is the only cue to its state.
- **WCAG:** 4.1.2, 1.3.1, 1.4.11
- **Fix:**
  - Put `Modifier.toggleable(value, role = Role.Switch)` on the whole row, and use `Switch(onCheckedChange = null)`.
  - In Light, add a border to the unchecked switch or darken its thumb.

### H7. Large text clips list rows (A, verified)
- **Where:** `ui/components/TransactionItem.kt:63`, which sets a fixed `.height(56.dp)` and then `.clip`
- **Problem:** at about 1.4x font size, a row with an amount, a caption and a "Confirm" or "Paid" pill no longer fits, so the pills lose their bottom edge. At about 2x the title clips too. This affects every list in the app.
- **WCAG:** 1.4.4, 1.4.10
- **Fix:** replace the fixed height with `heightIn(min = 56.dp)`.

### H8. Undo after a delete: not announced, too short, and fragile (A, K, S)
- **Where:** `Navigation.kt:196` (state), `:199` (5s timer), `:416-451` (pill); `ui/SpendlyViewModel.kt:239-252` (restore)
- **Problems:**
  - **Accessibility (A):**
    - The pill has no `liveRegion`, so TalkBack never says the expense was deleted.
    - After 5 seconds the pill is gone, which is too short to reach by swiping.
    - "Undo" has no button role.
  - **Rotation (K):** the pill is plain `remember`, so rotating the phone drops the Undo option while the expense stays deleted.
  - **Wrong copy restored (S):** the stored row is captured inside a coroutine. If Undo is tapped before it's captured, or after a second delete, the display-converted copy is restored, and its stored rate changes. This is the old L7, which is still open.
- **WCAG:** 4.1.3, 2.2.1
- **Fix:**
  - Add a polite `liveRegion`, and give "Undo" `Role.Button`.
  - Use `AccessibilityManager.getRecommendedTimeoutMillis(5000, …)` for the timeout.
  - Make the pill state `rememberSaveable`.
  - Capture the stored row before launching the delete.

### H9. "Paid" and "Confirm" pills are about 20dp tall (A, verified)
- **Where:** `ui/components/TransactionItem.kt:198-227`. They're 12sp text with `vertical = 2.dp` padding.
- **Problem:** they're below the 24dp minimum, and they sit inside the row's own tap area. A near-miss opens the editor instead of confirming the expense.
- **WCAG:** 2.5.8
- **Fix:** keep the visible pill and enlarge the touch area with `minimumInteractiveComponentSize()` or outer padding. Add `Role.Button`.

## Medium

### M1. A failed widget redraw crashes the whole app (S, verified)
- **Where:** `SpendlyApplication.kt:31-33` (the transactions collector), `:68-71` (`refreshWidgets`)
- **Problem:** both run in `appScope`, which has no exception handler. If `updateAll` throws, for example when the widget host has died, the app crashes. That can even happen in the background after an SMS arrives. The expense itself is already saved.
- **Fix:** wrap both bodies in try/catch, rethrowing cancellation, or give `appScope` a `CoroutineExceptionHandler`. A widget that fails to redraw should never take the app down.

### M2. The Overview widget errors when the month's total is 0 (K, verified)
- **Where:** `widget/SpendlyWidgets.kt:264, 272`; `widget/WidgetData.kt:182-185`
- **Problem:** `split` includes categories whose spend adds up to 0, such as an expense that was fully paid back. With `monthTotal = 0`, the share is 0/0 = NaN, and `roundToInt()` throws. The widget then shows an error at widths of 280dp and up, which includes the default 6x2.
- **Fix:** filter `split` to values above 0 in `loadWidget`, or guard the ring with `monthTotal > 0`.

### M3. The Add or Edit expense form is cleared by a rotation, a theme change or Android closing the app in the background (K, verified)
- **Where:** `ui/transaction/AddTransactionScreen.kt:156-209`, plus the sheet state at `:854` and `:943`
- **Problem:** amount, category, date, sharing, item, currency and manual rate are all plain `remember`. The screen comes back after the change, but empty.
- **Fix:** use `rememberSaveable`: strings as they are, the category by name, the date as an ISO string, and `Sharing` through a small `Saver`.

### M4. Calendar's selected day and the category screen's month reset after opening an expense (K, verified)
- **Where:** `ui/calendar/CalendarScreen.kt:84-86`, `ui/categories/CategoriesScreen.kt:182`
- **Problem:** pick 14 December, tap "Add an expense for this day" and save. You land back on today, so the expense you just added isn't on screen.
- **Fix:** use `rememberSaveable` for the selected date (as epoch day) and the month (as a string), keeping the `selectedMonth` key.

### M5. The app doesn't move on at midnight or into a new month (K, verified)
- **Where:**
  - Month: `ui/SpendlyViewModel.kt:72-83`
  - Day labels: `TransactionItem.kt:100`, `ActivityScreen.kt:107`, `InsightsScreen.kt:110, 114, 541`
- **Problem:**
  - **New month:** `refreshToday()` updates `today` but not `selectedMonth`. Left on 30 November and reopened on 2 December, Home still shows November. A new expense is then dated December and doesn't appear in the total.
  - **New day:** row labels ("Today", "Yesterday"), Activity's day headers and Insights' week window all read `LocalDate.now()` once while drawing, so they stay on the old day.
- **Fix:**
  - In `refreshToday()`, move `selectedMonth` forward if it was on the old current month.
  - Pass `today` from the view model down to those screens.
  - Add `weekStart` to the `remember` keys at `InsightsScreen.kt:114`.

### M6. A failed SMS save is lost silently (S)
- **Where:** `sms/SmsReceiver.kt:55-57`, with the parsing at `:24-43` outside the try
- **Problem:** a database error, or a notification error after the save, is swallowed. The comment says "the next inbox scan picks it up", but nothing runs that scan automatically. Also, the parsing runs on the main thread outside the try, so a throw there would crash the receiver, which CLAUDE.md says must never happen.
- **Fix:**
  - Set a "needs rescan" flag and scan on the next app open.
  - Wrap the notification call separately.
  - Put all of `onReceive` inside the try.
  - Log the exception class only, never the message text.

### M7. "Scan past SMS" blames the permission for every failure (S, verified)
- **Where:** `sms/SmsReader.kt:83-87`; the message is at `ui/settings/SettingsScreen.kt:670`
- **Problem:**
  - Any error, including a database error or one bad row, sets `readable = false`, so the screen says "Allow the SMS permission first" even when it's granted.
  - The count of expenses already imported is dropped.
  - One bad row stops the rest of the scan.
- **Fix:**
  - Set `readable = false` only for `SecurityException`.
  - Catch errors per row and count the failures.
  - Show "stopped early after N added" for anything else.

### M8. Every import failure says "That isn't a Spendly CSV file", and skipped rows go unreported (S, verified)
- **Where:** `ui/SpendlyViewModel.kt:333-345`, `ui/settings/SettingsScreen.kt:142-146`, `data/CsvBackup.kt:54-58`
- **Problem:**
  - A valid backup over 10 MB, a file that couldn't be opened, and a database error all show the same wrong message.
  - In a good file, rows that can't be read are dropped and the success message doesn't mention them.
  - Rows moved to review because their currency was unknown aren't mentioned either.
  - This was skipped from the first review as L11. The silent-failure hunter rates it medium.
- **Fix:** return an `ImportResult(imported, skipped, reason)`. Messages: "File too large", "Couldn't open that file", "Imported 480, skipped 20 rows it couldn't read".

### M9. Insights always reopens in Weekly after one "This week" widget tap (K, verified)
- **Where:** `ui/insights/InsightsScreen.kt:100-104`, `Navigation.kt:158-166`
- **Problem:** `weeklyRequest` is a counter that is never consumed, and Insights is redrawn from scratch on every tab switch. After one widget tap, a Monthly choice never sticks.
- **Fix:** remember the last request handled (`rememberSaveable`), or reset the request once Insights has acted on it.

### M10. Unselected chart bars are nearly invisible (A)
- **Where:** `HomeScreen.kt:682`, `InsightsScreen.kt:468`
- **Problem:** the bars are drawn at 1.1 to 1.7:1 against the tile, so only the selected bar is readable.
- **WCAG:** 1.4.11
- **Fix:** draw the bars in `textSecondary` at alpha 0.6 in Dark and 0.75 in Light, about 3.2 to 3.5:1. The emerald selected bar stays as it is.

### M11. Dock: duplicate names, contrast, focus and font scale (A)
- **Where:** `ui/components/StitchBottomDock.kt:163, 248-291`
- **Problems:**
  - TalkBack reads "Home, Home", because the icon repeats the label.
  - The Light label is `#7D828B` on white, 3.86:1.
  - In Dark, selected versus unselected is 2.96:1, with the same font weight.
  - `indication = null` removes the focus ring for keyboard and switch users.
  - At about 2x font size, the 11sp labels wrap mid-word.
- **WCAG:** 1.4.3, 1.4.11, 2.4.7, 1.4.4
- **Fix:**
  - Set the icon descriptions to null.
  - Use `#6B7079` for the Light label (4.98:1), and a bolder selected weight.
  - Add a focus-only outline.
  - Use `maxLines = 1` with an ellipsis on the labels.

### M12. No headings (A)
- **Problem:** no screen or section title is a heading ("Activity", "By category", "Recent expenses", Settings groups, month titles), so TalkBack's heading navigation does nothing.
- **WCAG:** 1.3.1, 2.4.6
- **Fix:** add `semantics { heading() }` to those titles.

### M13. Widgets for screen readers and at full transparency (A)
- **Where:** `widget/SpendlyWidgets.kt`
- **Problems:**
  - No widget has a summary description, so TalkBack reads fragments.
  - Below 150dp the legend is dropped, so the split bar and week bars are colour only.
  - Week amounts are 10sp.
  - At 100% transparency, the Data and Figures styles put text straight on the wallpaper. Tinted keeps a 45% wash.
- **WCAG:** 1.1.1, 1.3.1, 1.4.1, 1.4.3
- **Fix:**
  - Add a root `GlanceModifier.semantics { contentDescription = "Spendly this month, ₹4,200, Food leads at 32%" }`.
  - Give Data and Figures a minimum wash, as Tinted has.

### M14. Text clipped at large font sizes (A)
- **Where:**
  - Insights "Spent" figure, 32sp, `maxLines = 1`: `InsightsScreen.kt:271`
  - Home ring caption: `HomeScreen.kt:596-601`
  - Home week header: `HomeScreen.kt:643-650`
  - Add expense category labels: `AddTransactionScreen.kt:574-580`
  - Row title and date: `TransactionItem.kt:93-99, 144-150`
  - Heatmap row labels: `InsightsScreen.kt:611`
- **WCAG:** 1.4.4, 1.4.10
- **Fix:** add `overflow = Ellipsis`. On the big figures, shrink to fit, as Add expense already does with `amountScale`.

### M15. Touch targets below Android's 48dp guidance (A)
- **Where:**
  - Month arrows: 32dp
  - Home Settings button: 36dp
  - Add expense close and delete: 36dp
  - Back button: 40dp
  - Share step buttons: 34dp
  - Clear search: 28dp
  - Segmented control items: about 26dp
  - Filter pills: about 34dp
  - Keypad keys on short phones: 36dp
  - "View all" links: about 20dp tall
- **Problem:** all of these pass the 24dp minimum, except the pills in H9. The two "View all" links also read the same out of context.
- **WCAG:** 2.5.8, 2.5.5 (AAA), 2.4.4
- **Fix:**
  - Keep the visuals and use `minimumInteractiveComponentSize()`.
  - Use `onClickLabel = "View all categories"` and `"View all expenses"`.

## Low

- **L1. Avoidable recomputation (K).**
  - Activity filters and groups every row on every recomposition, and formats each amount for search (`ActivityScreen.kt:87-106`). Fine at hundreds of rows, slow after a big import.
  - `Navigation.kt:260` counts the month's rows on every root recomposition.
  - Home's animated values are read during composition, so whole tiles redraw for about 400ms (`HomeScreen.kt:266, 287, 334-340, 689`).
  - `TransactionItem` builds date formatters per row (`:106-115`).
  - `Navigation.kt:379` writes state during composition.
  - **Fix:** wrap the work in `remember` with keys, move the count into the view model, read the animated values in draw or layout lambdas, and hoist the formatters.
- **L2. A notification tap for a deleted expense does nothing (S).** The pending id is never cleared, so it could open the editor later (`Navigation.kt:149-155`).
  - **Fix:** clear the id once the list has loaded without it. Optionally say "That expense was deleted".
- **L3. Rates can go stale without any sign (S).**
  - The whole table is rejected if one currency is missing or implausible (`data/Rates.kt:91-98, 136-140`). That is deliberately silent, but nothing shows how old the rates are.
  - **Fix:** accept the currencies that are valid, and show "Rates from <date>" in Settings or on the currency sheet.
- **L4. Sync errors leave no trace even for the developer (S).** The rate sync loop (`SpendlyApplication.kt:41-44`) and `Rates.get` swallow everything, including a changed feed format.
  - **Fix:** add a debug-build-only `Log.w`. Users still see nothing.
- **L5. Export truncates before writing (S).** With mode `"wt"` (`SpendlyViewModel.kt:323`), a failed write leaves an existing file empty. The file picker normally hands back a new file, so this rarely matters. It was L11 in the first review and was skipped there.
- **L6. No feedback when a permission is denied (S).**
  - **SMS permission:** a denied request shows nothing (`SettingsScreen.kt:159-168`).
  - **Notification permission:** if only notifications are denied, SMS expense alerts stop with no explanation (`sms/SmsNotifier.kt:30-33`).
- **L7. Buttons built from `Text` + `clickable` have no button role (A).** Affected: "Done", "They've paid me back", "Set up bank SMS", "Add an expense for this day", "Confirm all". Fix: add `role = Role.Button`.
- **L8. Duplicate or missing announcements (A).**
  - The category icon repeats the row's category (`TransactionItem.kt:78-83`).
  - The search fields have only a placeholder, no label (`ActivityScreen.kt:144-149`, `AddTransactionScreen.kt:349-359`).
- **L9. Activity's day header and day total are read as two unrelated pieces (A).** At `ActivityScreen.kt:256-281`. Merge them into "Today, ₹1,234 spent".
- **L10. Settings results aren't announced (A).** The scan, import and export result messages at `SettingsScreen.kt:692-699` need a polite `liveRegion`.
- **L11. Weekday headers are single letters (A).** Calendar (`CalendarScreen.kt:189-199`) and the heatmap (`InsightsScreen.kt:596`). Give them full-day descriptions.

## Info

- **Room converters throw on an unknown stored value (S).** `data/db/Converters.kt` can't hit this today, because only the app writes these columns and CSV import validates them. Renaming or removing an enum entry later would crash every read. Add a comment on the enums saying stored names must never be removed, or fall back to `OTHER` in the converters.
- **Unverified (K):** pressing Done in widget settings without changing anything saves nothing. A newly placed widget might then wait for the hourly update. This needs a device check.

## Checked and found sound

- **Navigation and lifecycle:**
  - Back-stack handling and widget targets.
  - `ShownMemory` cleanup and the `LaunchGate` timeout.
  - Every `LaunchedEffect` has an end, and there are no listener leaks.
  - The goo effects are guarded below Android 12.
- **Charts:**
  - No divide-by-zero or empty-list index crashes.
  - Chart indices are coerced.
  - The trend bars are never empty.
- **Glance limits:** the 10-children limit holds in every widget.
- **Time and order:**
  - No clock patterns are used on `LocalDate`.
  - Lists aren't re-sorted.
  - Activity's filter state is already `rememberSaveable`.
- **Deliberate silences:** these are silent by design, and the silent-failure hunter agrees:
  - rate fetching
  - the receiver never logs SMS text
  - lenient CSV fallbacks
  - the budget field's empty value meaning "none"
  - the `addSms` -1 result
- **View model writes:** a database error on add, edit or delete crashes loudly rather than hiding, which is correct.
- **Accessibility basics:**
  - Icon-only buttons have descriptions.
  - Clickable rows merge their children.
  - Disabled states are announced.
  - Primary and secondary text pass contrast in all themes.
  - Every chart has a tap alternative to dragging for pointer users.
  - Status uses words as well as colour.
  - Animations follow the system's "remove animations" setting.
  - Quick add widget buttons are 48dp or larger.

## Suggested fix order

1. **Colour tokens (H4, H5, M10, the contrast part of M11):** mostly `Color.kt` and `Theme.kt`, plus one line in Calendar. These are small changes that fix many screens at once, without changing the look.
2. **Crashes and lost state (M1, M2, M3, M4, M5, M9, the state part of H8):** these are bugs every user can hit.
3. **Error messages (M6, M7, M8, L2, L6):** honest messages for scan, import and permissions.
4. **TalkBack semantics (C1, H1, H2, H3, H6, the announcement part of H8, M12, L7 to L11):** one pass through each screen.
5. **Touch and font scale (H7, H9, M14, M15, the rest of M11), then widgets (M13).**
6. **The remaining lows (L1, L3 to L5).**
