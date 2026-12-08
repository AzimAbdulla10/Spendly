# ECC code review: Spendly

Date: 2026-12-08 · Branch: `unslop-ui` (aae649c) · Read-only: no code changed

Three ECC agents ran in parallel, each with a fresh context and the conventions in CLAUDE.md:

- **K**: `ecc:kotlin-reviewer` (Kotlin/Compose, coroutines/Flow, Room DAOs and migrations, lifecycle)
- **S**: `ecc:security-reviewer` (SMS pipeline, manifest, rates fetch, CSV, widgets)
- **D**: `ecc:database-reviewer` (Room schema, queries, money handling)

Every agent re-checked its own findings against the code. The coordinator then re-read the code behind every finding of medium severity or above. Paths are relative to `app/src/main/kotlin/com/example/spendly/` unless they say otherwise. No agent reported a critical issue.

| Severity | Count |
|---|---|
| Critical | 0 |
| High | 1 |
| Medium | 7 |
| Low | 11 |
| Info | 3 |

## Status: all fixed (2026-12-08)

Every finding below was fixed on `main`, with unit tests where the logic allows and a check on the emulator.

| Findings | Commits |
|---|---|
| H1, M4, M5, L4, the CSV part of M6 (`sms_key` exported and imported) | 58f2f6d |
| M1, M3, M7 (schemas in `app/schemas`, a device test for 7 to 8) | 68058f0 |
| M2, L2, L6 | 1e34b6b |
| L1, L5, the BOM part of L11 | b874c7c |
| L3 (kept as an accepted privacy exception, written into CLAUDE.md) | 919216e |
| L7 (Undo only puts back the stored copy) | 339cbdd |
| L11: skipped import rows are reported | 20503d5 |
| L11: export builds the file before opening it | 96fbd85 |
| The rescan part of M6 (deleted SMS stay deleted), L8 | 1daf474 |
| L9, L10 | 0153e41 |
| L11: the widget figure on comma-decimal phones; Info: export says it includes SMS snippets | a256edc |

What these fixes didn't fully cover:

- **M6:** a deleted SMS is remembered by its key for as long as a scan can reach it (90 days). Checked on the emulator: a deleted SMS expense stayed deleted after "Scan past SMS". SMS deleted before this fix aren't remembered, so a rescan can bring those back once.
- **M7:** the migration test covers 7 to 8 only. Schemas before v7 were never exported, so 1 to 7 can't be tested.
- **L11:** amounts still follow the phone's language for separators and use Western grouping (12,345,678 rather than 1,23,45,678). Activity search matches amounts as the phone writes them, which is how they're shown.
- **L11:** a failure partway through writing an export can still damage the file. Android's file picker offers no safe replace.
- **Info:** the release APK is still signed with the debug key. That's fine for installing it yourself, but don't distribute it.

---

## High

### H1. CSV import drops legitimate identical expenses, so a restore under-counts (K, D)
- **Where:** `data/CsvBackup.kt:61-62` (`sameExpenseKey`), `ui/SpendlyViewModel.kt:329-330`
- **What goes wrong:** the key is `date|time|amount|category|item|merchant`. `read.filter { have.add(key) }` puts the file's own rows into the same set, so duplicates within the file collapse as well as rows already in the database. The key also leaves out `currency`.
- **Scenario:** two ₹50 "Tea" expenses backdated to the same day (backdated rows have `time = null`), then export, delete all data, and import. Only one comes back and the month is ₹50 short. Separately, 100 INR "Lunch" and 100 AED "Lunch" on the same untimed day become one row.
- **Fix:** add `currency` to the key. Dedupe against the database as a multiset: count the keys already stored, and insert a file row only while that key's count in the file is above its count in the database. Add a test that exports two identical rows, imports them into an empty database and expects 2.

## Medium

### M1. A forged SMS is saved as a confirmed expense without review (S)
- **Where:** `sms/SmsParser.kt:238-242` (`isBankSender`), `sms/SmsParser.kt:34-35`, `sms/SmsReceiver.kt:34`
- **What goes wrong:** `isBankSender` rejects only senders made of 8 or more digits. Any alphanumeric sender passes, and an empty or null address returns `true`. The receiver passes `autoSave = true`, so a high-confidence parse is stored as `CONFIRMED` and posts a notification.
- **Scenario:** someone sends "Rs 99999 debited from a/c XX1234 at Amazon" under a spoofed sender ID such as "HDFCBK", or any word. It goes straight into totals, the budget and the widgets, and the sender can also backdate its timestamp. Sender IDs are spoofable, so this can be narrowed but not closed.
- **Fix:** match Indian header shapes (`^[A-Z]{2}-[A-Z0-9]{4,8}$`, or a 5-8 character uppercase ID), and stop accepting an empty sender. Send SMS from a sender not seen before, or never confirmed by the user, to `NEEDS_REVIEW`.

### M2. `settleRates` can overwrite a manual rate, or apply a rate for the wrong currency or day (K, D)
- **Where:** `data/TransactionRepository.kt:34-43`, `data/db/TransactionDao.kt:27-28`
- **What goes wrong:** the function reads a snapshot, filters out `MANUAL` in memory, then makes up to 15 sequential network fetches (6s timeouts each) before running `UPDATE … WHERE id = :id`. That update has no guard.
- **Scenario:** a sync starts after a save. While it is fetching, the user edits that expense and types a rate (now `MANUAL`), or changes its currency or date. The stale update then writes `FETCHED` with the old currency's or day's rate, and `FETCHED` is never revisited. This breaks the "MANUAL never overwritten" rule in CLAUDE.md.
- **Fix:** guard the update in SQL, for example `WHERE id = :id AND rateSource IN ('ESTIMATED','NONE') AND currency = :currency AND date = :date`, and pass those values through.

### M3. One SMS can be recorded twice (K, S, D)
- **Where:** `sms/SmsReceiver.kt:46-47`, `sms/SmsReader.kt:59-66`, `data/db/TransactionDao.kt:16-17`, `data/model/Transaction.kt` (no index)
- **What goes wrong:**
  - The receiver and "Scan past SMS" each check `isSmsRecorded` and then insert, as two separate calls. `smsKey` has no unique index.
  - The receiver keys on the SMS timestamp, while the scanner uses `DATE_SENT` and falls back to `DATE` when that is 0, which some dual-SIM devices report. So one message can get two different keys. The payee/amount/day fallback check only applies to rows with `smsKey IS NULL`, so it doesn't catch this.
- **Scenario:** a bank SMS arrives while the user is scanning, or a device reports `DATE_SENT = 0`. The expense is counted twice and two notifications are posted.
- **Fix:** add a unique index on `smsKey` in a 7→8 migration that removes existing duplicates first. Insert SMS rows with `OnConflictStrategy.IGNORE`. The current insert uses REPLACE according to D, which would overwrite. Alternatively, do check-and-insert in one `@Transaction` DAO method.

### M4. CSV import accepts `Infinity` as an amount or rate (S)
- **Where:** `data/CsvBackup.kt:38, 52-53`
- **What goes wrong:** `toDoubleOrNull()` parses "Infinity" and "1e999", and both pass `takeIf { it > 0 }`.
- **Scenario:** a hand-edited or hostile CSV is imported. Every sum, percentage, ring and widget then shows Infinity or NaN until the user finds and deletes the row.
- **Fix:** require `isFinite()` and a sensible upper bound on `amount`, `my_share` and `rate`. Cap the length of text cells.

### M5. An imported currency isn't validated: unknown codes count 1:1, and the code goes into the rates URL (S, D)
- **Where:** `data/CsvBackup.kt:41, 54-55`, `data/Rates.kt:33-37, 100-103`, `data/TransactionRepository.kt:34-43`
- **What goes wrong:**
  - `currency` takes any string. If the code is unknown or lowercase (for example "aed"), `Fx.rate` returns null and `inDisplay` leaves `rate` null. `spend` then equals `amount`, so AED 150 is counted as ₹150 instead of about ₹3,437, and it never appears on the "other currency" line.
  - A blank currency defaults to "INR" rather than the display currency.
  - `onDate` puts `from.lowercase()` straight into the jsDelivr URL path, so characters like `/`, `?`, `#` and `..` in a CSV value redirect the request to another path on that host. If that path returns matching JSON, the value is stored as `FETCHED` for good. This needs attacker-controlled npm content, so exploiting it is unlikely, but the input is still injected into the URL.
- **Fix:** on import, `uppercase()` the code and accept only `supportedCurrencies`. Otherwise use the display currency and send the row to review. Restrict `rate_source` and `rate_currency` to known values. Add an `^[A-Z]{3}$` guard inside `onDate` too.

### M6. Deleted SMS expenses come back on rescan, and restored SMS rows lose their key (D)
- **Where:** `sms/SmsReader.kt:63`, `data/CsvBackup.kt:19-24` (no `sms_key` column), `data/db/TransactionDao.kt:16`
- **What goes wrong:** deleting an SMS expense removes the only record that the message was handled. CSV doesn't carry `smsKey`, so restored SMS rows fall back to the payee/amount/day match.
- **Scenario:** the user deletes a wrongly parsed SMS expense, and the next "Scan past SMS" (90 days) adds it again. Or the user restores from CSV and edits the amount of an SMS row, and a rescan inserts the original again.
- **Fix:** export and import `sms_key`. Optionally keep a small table of dismissed keys that the scan skips.

### M7. Room migrations can't be verified (K, D)
- **Where:** `data/db/SpendlyDatabase.kt:12` (`exportSchema = false`); there is no `app/schemas` and `androidTest` is empty
- **What goes wrong:** there are six hand-written migrations (1→7). D read them and found them additive and consistent. But nothing checks that each `@ColumnInfo(defaultValue = …)` matches the SQL default in its migration, and a mismatch makes Room throw on open for users who upgrade. The next migration (for example the M3 index) will be the first one with real risk.
- **Fix:** set `exportSchema = true` with `room.schemaLocation`, commit the schema JSONs, and add a `MigrationTestHelper` test from v1 to v7.

## Low

### L1. `CancellationException` is swallowed (K)
- **Where:** `sms/SmsReader.kt:81` (`catch (e: Exception)`), `ui/SpendlyViewModel.kt:311-316, 326-334` (`runCatching`)
- **What goes wrong:** if the ViewModel is cleared mid-scan, the scan reports "Couldn't read SMS", and the export/import callbacks run against Compose state that has gone.
- **Fix:** rethrow `CancellationException`.

### L2. Rate syncs run more often than they need to (K, D)
- **Where:** `data/Rates.kt:88-97`, `data/TransactionRepository.kt:34`
- **What goes wrong:** `syncRates()` runs on every save, SMS and import, with nothing stopping two runs at once. Concurrent runs fetch the same day twice. On each run, `settleRates` also retries up to 15 fetches that always fail, such as dates before the API's coverage or today before its file is published.
- **Fix:** allow one run at a time (a `Mutex` or a single job in the application). Remember (currency, date) pairs that failed for a day.

### L3. The per-day rate request reveals an expense's currency and date (S)
- **Where:** `data/Rates.kt:100-103`
- **What goes wrong:** the URL `…/currency-api@2026-11-20/v1/currencies/aed.min.json` tells jsDelivr that this IP spent in AED on that day. The request is HTTPS, but the host sees the path. That is arguably at odds with "no request may ever carry user data". The latest-rates request carries nothing.
- **Fix:** this is the owner's call. Options: fetch a fixed window of recent days whatever was spent, use only the latest table, or record the exception in CLAUDE.md.
- **Decision (2026-12-08):** kept as it is and recorded as a known exception in CLAUDE.md.

### L4. CSV export allows formula injection (S)
- **Where:** `data/CsvBackup.kt:17-28, 64-65`
- **What goes wrong:** an item, merchant or note that starts with `=`, `+`, `-` or `@` becomes a formula in Excel or Sheets. SMS merchants are stripped to alphanumerics, so this can only happen through user-typed text or a re-exported imported CSV.
- **Fix:** prefix `'` to text cells that start with one of those characters (text columns only).

### L5. Untrusted input is read without size limits (S)
- **Where:** `ui/SpendlyViewModel.kt:327` (`readBytes()`), `data/Rates.kt:123` (`readText()`), `sms/SmsParser.kt:80`
- **What goes wrong:**
  - A very large CSV throws `OutOfMemoryError`, which `runCatching` doesn't catch, so the app crashes.
  - The rates response is read without a limit.
  - The unanchored `[0-9]+` in the amount regex is O(n²) on a long run of digits. It runs on the main thread before `goAsync`, but real SMS lengths keep it trivial.
- **Fix:** cap the import size, read the rates response up to about 256 KB, and truncate the SMS body to about 1,000 characters before parsing.

### L6. Money-related values are stored as Float (K, S, D)
- **Where:** `data/Rates.kt:78, 93, 114` (`putFloat` for the rates table), `data/SpendlyPreferences.kt:29-30` (`monthlyBudget`)
- **What goes wrong:**
  - Rates lose precision, which is negligible. A finite but extreme upstream rate such as 1e40 becomes `Infinity` after `toFloat()`, and the `> 0` check on read accepts it.
  - A budget above about 16.7 million (for example ¥20,000,000) is silently rounded.
- **Fix:** store doubles as strings or with `toRawBits`/`putLong`. Reject a rate far from the previous or bundled value (for example outside 0.5x to 2x).

### L7. Undo can store the display-converted copy (D)
- **Where:** `ui/SpendlyViewModel.kt:239-252`
- **What goes wrong:** `lastDeleted` holds only one row. If the user deletes A and then B and undoes A while A's pill is still showing, the fallback inserts the `Fx.inDisplay` copy. If the display currency has changed since A was saved, the carried rate is saved with `rateCurrency = display` and keeps its `FETCHED` label. This is only reachable if A's Undo can still be tapped after B is deleted.
- **Fix:** keep stored rows in a map by id, or re-read the stored row on undo.

### L8. Whole-unit totals can round the wrong way at .5 (D)
- **Where:** every `sumOf { it.spend }` formatted with `"%,.0f"`, for example `ui/home/HomeScreen.kt:287` and `widget/WidgetData.kt:163`
- **What goes wrong:** `10.1 + 10.2 + 10.2 = 30.499999999999996` (verified), so "30" is shown where 30.50 should round to "31". The error is at most one unit, and only at exact half-unit boundaries.
- **Fix:** snap the sum before formatting, for example `(x * 1e6).roundToLong() / 1e6`. Long minor units aren't worth it, because converted amounts are inexact anyway.

### L9. `getDatabase` doesn't check again inside `synchronized` (K)
- **Where:** `data/db/SpendlyDatabase.kt:66-70`
- **What goes wrong:** two first callers at the same moment could each build a database. Today it is only reached through `by lazy`, so this can't happen yet.
- **Fix:** `INSTANCE ?: synchronized(this) { INSTANCE ?: build().also { INSTANCE = it } }`.

### L10. Widget refresh state is shared across threads without protection (K)
- **Where:** `SpendlyApplication.kt:47-56` (`widgetRefresh` var), `widget/SpendlyWidgets.kt` (`widgetTick.value++`)
- **What goes wrong:** the main thread and `appScope` can interleave, causing a redundant refresh. It corrects itself.
- **Fix:** use `@Volatile` or a `Mutex`, and `widgetTick.update { it + 1 }`.

### L11. Locale formatting and CSV file handling (D)
- **Where:** about 25 `String.format` calls without a `Locale`; `ui/activity/ActivityScreen.kt:103`; `ui/SpendlyViewModel.kt:314`
- **What goes wrong:**
  - Separators follow the device locale, and grouping is always Western (1,234,567 rather than 12,34,567).
  - Activity search matches against `"%.2f"`, which gives "12,50" in comma-decimal locales.
  - Export opens the file with `"wt"`, so a failure mid-write destroys the previous backup.
  - There is no UTF-8 BOM, so Excel garbles "₹".
  - Import skips rows like `1,234.50` without saying so.
- **Fix:** use an explicit `Locale` or an Indian-grouping formatter, write the BOM, write to a temporary buffer before truncating, and report the number of skipped rows.

## Info

- **Exported components can only navigate (S).** `MainActivity` accepts `EXTRA_TRANSACTION_ID`, `EXTRA_SCREEN` and `EXTRA_CATEGORY` from any app, but only to open screens. `WidgetSettingsActivity` has to be exported for `APPWIDGET_CONFIGURE`. Widget receivers accept `APPWIDGET_UPDATE` from anyone, which only causes redraws. Widget PendingIntents are explicit, and the `spendly://widget/…` URI is just a uniqueness key. No change needed.
- **SMS snippets end up in exports (S).** `notes = "From SMS: …"` keeps the first 60 characters of the SMS, which can include masked account digits or a balance. It goes into every CSV export. Consider saying so in the export UI, or leaving it out of the export.
- **Release is signed with the debug key (S).** This is fine for personal sideloading. Don't distribute that APK, because anyone with the machine's `debug.keystore` could ship an update that installs over it.

## Checked and found sound

- No `GlobalScope` or `runBlocking`.
- The ViewModel holds the application context.
- Every `stateIn` uses `WhileSubscribed(5000)`, and screens collect with `collectAsStateWithLifecycle`.
- `SmsReceiver` uses `goAsync` with `finish()` in a `finally`, and does its work on IO.
- `SmsReceiver` is protected by `BROADCAST_SMS`, and SMS text is never logged.
- Notifications are `VISIBILITY_PRIVATE` with a generic public version, and use an immutable, explicit PendingIntent.
- Rates are fetched over HTTPS only, with no cleartext override. A fetched rate must be finite and greater than 0.
- Backup and device transfer exclude everything.
- CSV files are chosen through the system file picker (SAF), with no broad URI grants.
- `Fx.inDisplay` converts in the right direction and carries rates across correctly.
- Totals sum `spend` everywhere. Percentages use `roundToInt`.
- `insertAll` is atomic.
- Migrations 1→7 only add columns, and every new non-null column has a default.
