package com.example.spendly.data

import com.example.spendly.data.model.Category
import com.example.spendly.data.model.Cycle
import com.example.spendly.data.model.PaidBy
import com.example.spendly.data.model.Subscription
import com.example.spendly.data.model.SubscriptionStatus
import com.example.spendly.data.model.Transaction
import com.example.spendly.data.model.TransactionSource
import com.example.spendly.data.model.TransactionStatus
import com.example.spendly.data.model.spend
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

class CsvBackupTest {

    private val expenses = listOf(
        Transaction(
            id = 7, amount = 450.5, currency = "INR", merchant = "", category = Category.FOOD,
            date = LocalDate.of(2026, 11, 10), time = LocalTime.of(8, 15), item = "Masala dosa, \"extra\" chutney"
        ),
        Transaction(
            id = 8, amount = 140.0, currency = "INR", merchant = "Arun K", category = Category.OTHER,
            date = LocalDate.of(2026, 11, 4), time = null, notes = "From SMS: Debited Rs 140.00\nvia UPI",
            source = TransactionSource.SMS, status = TransactionStatus.NEEDS_REVIEW
        ),
        Transaction(
            id = 9, amount = 2000.0, currency = "INR", merchant = "", category = Category.SHOPPING,
            date = LocalDate.of(2026, 11, 13), item = "For aunt", paidBack = true
        ),
        Transaction(
            id = 10, amount = 1500.0, currency = "INR", merchant = "", category = Category.FOOD,
            date = LocalDate.of(2026, 11, 13), item = "Dinner", owed = true, myShare = 400.0
        )
    )

    @Test
    fun spend_isZeroOnceAnExpenseIsPaidBack() {
        assertEquals(listOf(450.5, 140.0, 0.0, 400.0), expenses.map { it.spend })
        // The amount itself stays on record
        assertEquals(2000.0, expenses[2].amount, 0.001)
    }

    @Test
    fun read_treatsAFileWithoutThePaidBackColumnAsNotPaidBack() {
        val read = CsvBackup.read("date,amount,category\n2026-11-01,120,FOOD\n")!!
        assertEquals(false, read[0].paidBack)
        assertEquals(false, read[0].owed)
        assertEquals(null, read[0].myShare)
    }

    @Test
    fun writeThenRead_returnsTheSameExpenses() {
        val read = CsvBackup.read(CsvBackup.write(expenses))!!

        // Ids aren't exported, so an import never overwrites an existing expense
        assertEquals(expenses.map { it.copy(id = 0) }, read)
    }

    @Test
    fun read_skipsRowsWithoutADateOrAmount() {
        val csv = "date,amount,category\n2026-11-01,120,FOOD\nnot a date,50,FOOD\n2026-11-02,,FOOD\n2026-11-03,0,FOOD\n"

        val read = CsvBackup.read(csv)!!
        assertEquals(1, read.size)
        assertEquals(120.0, read[0].amount, 0.001)
        assertEquals(Category.FOOD, read[0].category)
    }

    @Test
    fun read_rejectsAFileThatIsNotAnExport() {
        assertNull(CsvBackup.read("hello,world\n1,2\n"))
        assertNull(CsvBackup.read(""))
    }

    @Test
    fun sameExpenseKey_matchesAnExportedCopy() {
        val copy = CsvBackup.read(CsvBackup.write(expenses))!!
        assertEquals(expenses.map(CsvBackup::sameExpenseKey), copy.map(CsvBackup::sameExpenseKey))
    }

    @Test
    fun writeThenRead_keepsTheCurrencyAndItsRate() {
        val abroad = expenses[0].copy(id = 0, currency = "AED", rate = 22.9, rateCurrency = "INR", rateSource = RateSource.FETCHED)
        assertEquals(listOf(abroad), CsvBackup.read(CsvBackup.write(listOf(abroad))))
    }

    @Test
    fun newOnes_keepsIdenticalExpensesFromTheSameFile() {
        // Two teas backdated to one day have no time, so nothing tells them apart
        val tea = Transaction(amount = 50.0, currency = "INR", merchant = "", category = Category.FOOD, date = LocalDate.of(2026, 11, 2), item = "Tea")
        val read = CsvBackup.read(CsvBackup.write(listOf(tea, tea)))!!

        assertEquals(2, CsvBackup.newOnes(read, stored = emptyList()).size)
    }

    @Test
    fun newOnes_addsOnlyWhatTheFileHasBeyondThePhone() {
        val tea = Transaction(amount = 50.0, currency = "INR", merchant = "", category = Category.FOOD, date = LocalDate.of(2026, 11, 2), item = "Tea")
        val read = CsvBackup.read(CsvBackup.write(listOf(tea, tea)))!!

        assertEquals(1, CsvBackup.newOnes(read, stored = listOf(tea.copy(id = 3))).size)
        assertEquals(0, CsvBackup.newOnes(read, stored = listOf(tea.copy(id = 3), tea.copy(id = 4))).size)
    }

    @Test
    fun newOnes_tellsTheSameAmountInTwoCurrenciesApart() {
        val lunch = Transaction(amount = 100.0, currency = "INR", merchant = "", category = Category.FOOD, date = LocalDate.of(2026, 11, 2), item = "Lunch")
        val abroad = lunch.copy(currency = "AED")

        assertEquals(listOf(abroad), CsvBackup.newOnes(listOf(abroad), stored = listOf(lunch)))
    }

    @Test
    fun newOnes_skipsAnSmsAlreadyRecorded() {
        val sms = expenses[1].copy(id = 0, smsKey = "1762240000000:Debited Rs 140")
        val edited = sms.copy(id = 5, amount = 150.0)

        assertEquals(emptyList<Transaction>(), CsvBackup.newOnes(listOf(sms), stored = listOf(edited)))
    }

    @Test
    fun writeThenRead_keepsTheSmsKey() {
        val sms = expenses[1].copy(id = 0, smsKey = "1762240000000:Debited Rs 140")
        assertEquals(listOf(sms), CsvBackup.read(CsvBackup.write(listOf(sms))))
    }

    @Test
    fun read_skipsAmountsThatAreNotARealNumber() {
        val csv = "date,amount\n2026-11-01,Infinity\n2026-11-01,1e999\n2026-11-01,NaN\n2026-11-01,1e15\n2026-11-01,120\n"
        assertEquals(listOf(120.0), CsvBackup.read(csv)!!.map { it.amount })
    }

    @Test
    fun read_dropsAShareOrRateThatIsNotARealNumber() {
        val read = CsvBackup.read("date,amount,currency,my_share,rate,rate_currency\n2026-11-01,150,AED,NaN,Infinity,INR\n")!!
        assertNull(read[0].myShare)
        assertNull(read[0].rate)
    }

    @Test
    fun read_acceptsOnlyCurrenciesTheAppKnows() {
        val csv = "date,amount,currency,status\n2026-11-01,150,aed,CONFIRMED\n2026-11-01,150,../x,CONFIRMED\n2026-11-01,150,,CONFIRMED\n"
        val read = CsvBackup.read(csv, displayCurrency = "USD")!!

        assertEquals("AED", read[0].currency)
        assertEquals(TransactionStatus.CONFIRMED, read[0].status)
        // An unknown code is put in the display currency and left for the user to check
        assertEquals("USD", read[1].currency)
        assertEquals(TransactionStatus.NEEDS_REVIEW, read[1].status)
        // Files from before currencies were kept are in rupees
        assertEquals("INR", read[2].currency)
    }

    @Test
    fun read_dropsARateForAnUnknownCurrencyOrSource() {
        val read = CsvBackup.read("date,amount,currency,rate,rate_currency,rate_source\n2026-11-01,150,AED,22.9,../x,FETCHED\n2026-11-01,150,AED,22.9,INR,BOGUS\n")!!

        assertNull(read[0].rate)
        assertNull(read[0].rateCurrency)
        assertEquals(RateSource.NONE, read[0].rateSource)
        assertEquals(22.9, read[1].rate!!, 0.0)
        assertEquals(RateSource.NONE, read[1].rateSource)
    }

    @Test
    fun write_keepsTextFromRunningAsASpreadsheetFormula() {
        val risky = expenses[0].copy(id = 0, item = "=HYPERLINK(\"x\")", merchant = "@SUM(A1)", notes = "+1 -2")
        val cells = CsvBackup.write(listOf(risky)).lines()[1].split(",")

        assert(cells.none { it.startsWith("=") || it.startsWith("@") || it.startsWith("+") || it.startsWith("\"=") })
        assertEquals(listOf(risky), CsvBackup.read(CsvBackup.write(listOf(risky))))
    }

    @Test
    fun write_startsWithAByteOrderMarkSoExcelReadsTheRupeeSign() {
        assert(CsvBackup.write(expenses).startsWith("﻿date,"))
    }

    @Test
    fun readAtMost_givesUpOnAFileTooBigToImport() {
        assertEquals("abc", "abc".byteInputStream().readAtMost(3)?.decodeToString())
        assertNull("abcd".byteInputStream().readAtMost(3))
    }

    @Test
    fun readFile_countsRowsItCouldNotReadButNotBlankLines() {
        val file = CsvBackup.readFile("date,amount\n2026-11-01,120\nnot a date,50\n2026-11-02,\n\n2026-11-03,80\n")!!
        assertEquals(2, file.expenses.size)
        assertEquals(2, file.skipped)
    }

    @Test
    fun importMessage_namesWhatWentWrong() {
        assertEquals("That file is too big to import", ImportResult(failure = ImportResult.Failure.TooBig).message)
        assertEquals("Couldn't open that file", ImportResult(failure = ImportResult.Failure.CouldNotOpen).message)
        assertEquals("That isn't a Spendly CSV file", ImportResult(failure = ImportResult.Failure.NotSpendly).message)
        assertEquals("Imported 480 expenses · 2 to check · skipped 20 rows it couldn't read", ImportResult(480, skipped = 20, toReview = 2).message)
        assertEquals("Nothing new in that file", ImportResult(0).message)
    }

    @Test
    fun read_givesAFileFromBeforeRatesNoRate() {
        val read = CsvBackup.read("date,amount,currency\n2026-11-01,150,AED\n")!!
        assertEquals("AED", read[0].currency)
        assertEquals(null, read[0].rate)
        assertEquals(RateSource.NONE, read[0].rateSource)
    }

    private val plans = listOf(
        Subscription(id = 3, uid = "a1", name = "Netflix", amount = 649.0, currency = "INR", anchor = LocalDate.of(2026, 12, 20), paidBy = PaidBy.OTHER, lastRecorded = LocalDate.of(2026, 12, 20)),
        Subscription(
            id = 4, uid = "b2", name = "=Jio recharge", amount = 349.0, currency = "INR", category = Category.UTILITIES, cycle = Cycle.DAYS, cycleDays = 28,
            anchor = LocalDate.of(2026, 12, 1), freeTrial = true, paidBy = PaidBy.BANK, remindDays = 3,
            status = SubscriptionStatus.CANCELLED, cancelledOn = LocalDate.of(2026, 12, 10)
        ),
        Subscription(id = 5, uid = "c3", name = "ChatGPT Plus", amount = 20.0, currency = "USD", anchor = LocalDate.of(2026, 12, 18), paidBy = PaidBy.CREDIT_CARD, status = SubscriptionStatus.TO_CANCEL)
    )

    @Test
    fun writeThenRead_keepsSubscriptions() {
        val file = CsvBackup.readFile(CsvBackup.write(expenses, plans))!!
        assertEquals(expenses.map { it.copy(id = 0) }, file.expenses)
        // Reminder markers aren't exported: an import starts them afresh
        assertEquals(plans.map { it.copy(id = 0) }, file.subscriptions)
        assertEquals(0, file.skipped)
    }

    @Test
    fun aPlanRowHasNoDate_soOlderVersionsSkipIt() {
        val lines = CsvBackup.write(emptyList(), plans.take(1)).removePrefix("\uFEFF").lines()
        assertEquals(28, lines[0].split(',').size)
        assertEquals("", lines[1].split(',')[0])
        assertEquals("subscription", lines[1].split(',')[17])
    }

    @Test
    fun anOldFileWithout_theNewColumns_importsAsBefore() {
        val old = "date,time,amount,currency,category,item,merchant,notes,source,status,paid_back,owed,my_share,rate,rate_currency,rate_source,sms_key\n" +
            "2026-11-10,08:15,450.5,INR,FOOD,Dosa,,,MANUAL,CONFIRMED,false,false,,,,NONE,\n"
        val file = CsvBackup.readFile(old)!!
        assertEquals(1, file.expenses.size)
        assertEquals(emptyList<Subscription>(), file.subscriptions)
    }

    @Test
    fun planRowsItCannotRead_areCountedAsSkipped() {
        val text = CsvBackup.write(emptyList(), plans)
            .replace(",649.0,INR,", ",649.0,XYZ,")
            .replace(",DAYS,28,", ",DAYS,400,")
        val file = CsvBackup.readFile(text)!!
        assertEquals(listOf("c3"), file.subscriptions.map { it.uid })
        assertEquals(2, file.skipped)
    }

    @Test
    fun writeThenRead_keepsALatestRate() {
        val renewal = Transaction(amount = 20.0, currency = "USD", merchant = "", item = "ChatGPT Plus", category = Category.SUBSCRIPTIONS,
            date = LocalDate.of(2026, 12, 18), rate = 94.1106, rateCurrency = "INR", rateSource = RateSource.LATEST)
        assertEquals(RateSource.LATEST, CsvBackup.read(CsvBackup.write(listOf(renewal)))!!.single().rateSource)
    }

    @Test
    fun messagesNameExpensesAndSubscriptions() {
        assertEquals("Exported 412 expenses and 10 subscriptions", ExportResult(412, 10).message)
        assertEquals("Exported 1 expense", ExportResult(1, 0).message)
        assertEquals("Imported 12 expenses \u00B7 10 subscriptions", ImportResult(12, subscriptions = 10).message)
        assertEquals("Imported 1 subscription", ImportResult(0, subscriptions = 1).message)
        assertEquals("Imported 12 expenses \u00B7 1 subscription \u00B7 1 to check", ImportResult(12, subscriptions = 1, toReview = 1).message)
    }
}
