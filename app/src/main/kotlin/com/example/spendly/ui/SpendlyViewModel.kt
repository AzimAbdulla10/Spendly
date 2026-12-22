package com.example.spendly.ui

import com.example.spendly.data.sumMoney
import com.example.spendly.data.model.owedAmount
import com.example.spendly.data.model.Sharing
import com.example.spendly.data.model.spend
import com.example.spendly.data.model.isForeign
import com.example.spendly.data.model.ownSpend
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.spendly.data.Fx
import com.example.spendly.data.RateSource
import com.example.spendly.data.Rates
import com.example.spendly.data.SampleData
import com.example.spendly.data.SpendlyPreferences
import com.example.spendly.data.TransactionRepository
import com.example.spendly.data.model.Category
import com.example.spendly.data.model.Transaction
import com.example.spendly.data.model.TransactionSource
import com.example.spendly.data.model.TransactionStatus
import com.example.spendly.sms.SmsReader
import com.example.spendly.sms.SmsScanResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalDateTime
import kotlinx.coroutines.flow.combine
import java.time.YearMonth
import android.net.Uri
import com.example.spendly.data.CsvBackup
import com.example.spendly.data.ImportResult
import com.example.spendly.data.readAtMost
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.withContext

/** What was spent in one currency: in that currency, and what it comes to in the display currency. */
data class CurrencySpend(val currency: String, val own: Double, val converted: Double, val count: Int)

class SpendlyViewModel(
    private val repository: TransactionRepository,
    private val preferences: SpendlyPreferences,
    private val rates: Rates,
    // Refreshes rates and settles guessed ones in the background; safe to call offline
    private val syncRates: () -> Unit
) : ViewModel() {

    // The display currency: what every total is shown in
    private val _defaultCurrency = MutableStateFlow(preferences.defaultCurrency)
    val defaultCurrency: StateFlow<String> = _defaultCurrency.asStateFlow()

    // The currency a new expense starts in: the last one used, so it follows the user abroad
    private val _spendingCurrency = MutableStateFlow(preferences.spendingCurrency)
    val spendingCurrency: StateFlow<String> = _spendingCurrency.asStateFlow()

    val fx: StateFlow<Fx> = rates.fx

    private val _themeMode = MutableStateFlow(preferences.themeMode)
    val themeMode: StateFlow<String> = _themeMode.asStateFlow()

    private val _monthlyBudget = MutableStateFlow(preferences.monthlyBudget)
    val monthlyBudget: StateFlow<Double> = _monthlyBudget.asStateFlow()

    // Today's date, refreshed whenever the app comes back to the front, so "today" and the last
    // seven days don't go stale when the app is left open past midnight
    private val _today = MutableStateFlow(LocalDate.now())
    val today: StateFlow<LocalDate> = _today.asStateFlow()

    fun refreshToday() {
        val was = YearMonth.from(_today.value)
        _today.value = LocalDate.now()
        // Left on the current month, the screens move on with it into a new one
        val now = YearMonth.from(_today.value)
        if (now != was && _selectedMonth.value == was) _selectedMonth.value = now
    }

    private val _smsAutoSave = MutableStateFlow(preferences.isSmsAutoSaveEnabled)
    val smsAutoSave: StateFlow<Boolean> = _smsAutoSave.asStateFlow()

    private val _isScanningSms = MutableStateFlow(false)
    val isScanningSms: StateFlow<Boolean> = _isScanningSms.asStateFlow()

    // Month shown on Home, Calendar, Insights and Categories; changing it on one changes them all
    private val _selectedMonth = MutableStateFlow(YearMonth.now())
    val selectedMonth: StateFlow<YearMonth> = _selectedMonth.asStateFlow()

    // Null until the first read, so a slow start isn't mistaken for having no expenses
    private val loaded: StateFlow<List<Transaction>?> = repository.getAllTransactions()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = null
        )

    /** False only once it's known that nothing is recorded, which is when Home says how to start. */
    val hasAnyExpenses: StateFlow<Boolean> = loaded
        .map { it == null || it.isNotEmpty() }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = true
        )

    val transactions: StateFlow<List<Transaction>> = loaded
        .map { it.orEmpty() }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    // The shown month's latest expenses
    val recentTransactions: StateFlow<List<Transaction>> = combine(transactions, _selectedMonth) { list, month ->
            list.filter { YearMonth.from(it.date) == month }.take(5)
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    // Everything still to come back, whichever month it was spent in
    val owedTotal: StateFlow<Double> = transactions
        .map { list -> list.sumMoney { it.owedAmount } }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = 0.0
        )

    val reviewCount: StateFlow<Int> = transactions
        .map { list -> list.count { it.status == TransactionStatus.NEEDS_REVIEW } }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = 0
        )

    val monthlyTotal: StateFlow<Double> = combine(transactions, _selectedMonth) { list, month ->
            list.filter { YearMonth.from(it.date) == month }.sumMoney { it.spend }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = 0.0
        )

    // The shown month's spending in currencies other than the display one, biggest first
    val monthAbroad: StateFlow<List<CurrencySpend>> = combine(transactions, _selectedMonth) { list, month ->
            list.filter { YearMonth.from(it.date) == month && it.isForeign }
                .groupBy { it.currency }
                .map { (code, txs) -> CurrencySpend(code, txs.sumMoney { it.ownSpend }, txs.sumMoney { it.spend }, txs.count { it.spend > 0 }) }
                .filter { it.own > 0 }
                .sortedByDescending { it.converted }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    val categoryTotals: StateFlow<Map<Category, Double>> = combine(transactions, _selectedMonth) { list, month ->
            val inMonth = list.filter { YearMonth.from(it.date) == month }
            if (inMonth.isEmpty()) {
                emptyMap()
            } else {
                inMonth.groupBy { it.category }
                    .mapValues { (_, txs) -> txs.sumMoney { it.spend } }
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyMap()
        )

    val weeklySpending: StateFlow<List<Double>> = combine(transactions, _today) { list, today ->
            (6 downTo 0).map { daysAgo ->
                val date = today.minusDays(daysAgo.toLong())
                list.filter { it.date == date }.sumMoney { it.spend }
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = List(7) { 0.0 }
        )

    /**
     * Saves an expense on [date] in [currency]; one for today gets the time too, a backdated one
     * has none. [manualRate] is a rate the user typed, kept as it is.
     */
    fun addTransaction(
        amount: Double,
        category: Category,
        item: String,
        date: LocalDate,
        sharing: Sharing = Sharing(),
        currency: String = preferences.defaultCurrency,
        manualRate: Double? = null
    ) {
        val now = LocalDateTime.now()
        preferences.spendingCurrency = currency
        _spendingCurrency.value = currency
        viewModelScope.launch {
            repository.addTransaction(
                withRate(
                    Transaction(
                        amount = amount,
                        currency = currency,
                        merchant = "",
                        category = category,
                        date = date,
                        time = if (date == now.toLocalDate()) now.toLocalTime().withNano(0) else null,
                        item = item,
                        source = TransactionSource.MANUAL,
                        paidBack = sharing.paidBack,
                        owed = sharing.owed,
                        myShare = sharing.myShare
                    ),
                    manualRate,
                    stored = null
                )
            )
            syncRates()
        }
    }

    /** Saving an expense confirms it, and teaches Spendly that payee's category for next time. */
    fun updateTransaction(transaction: Transaction, manualRate: Double? = null) {
        preferences.learnCategory(transaction.merchant, transaction.category)
        transaction.sender?.let { preferences.trustSenders(listOf(it)) }
        viewModelScope.launch {
            repository.updateTransaction(withRate(transaction, manualRate, repository.getStored(transaction.id)))
            syncRates()
        }
    }

    /**
     * [t] with the rate it should be stored with. An edit that leaves the currency and the day
     * alone keeps the rate it was first saved with; otherwise the rate is the one the user typed,
     * or the latest known, marked as a guess until that day's rate can be fetched.
     */
    private fun withRate(t: Transaction, manualRate: Double?, stored: Transaction?): Transaction {
        val fx = rates.fx.value
        val estimate = fx.rate(t.currency)
        return when {
            manualRate != null && t.currency != fx.display ->
                t.copy(rate = manualRate, rateCurrency = fx.display, rateSource = RateSource.MANUAL)
            stored != null && stored.currency == t.currency && stored.date == t.date ->
                t.copy(rate = stored.rate, rateCurrency = stored.rateCurrency, rateSource = stored.rateSource)
            t.currency == fx.display || estimate == null ->
                t.copy(rate = null, rateCurrency = null, rateSource = RateSource.NONE)
            else -> t.copy(rate = estimate, rateCurrency = fx.display, rateSource = RateSource.ESTIMATED)
        }
    }

    // The row as it was stored, kept so Undo puts back exactly that
    private var lastDeleted: Transaction? = null

    private var deleting: Job? = null

    fun deleteTransaction(id: Long) {
        deleting = viewModelScope.launch {
            lastDeleted = repository.getStored(id)
            // A deleted SMS expense stays deleted when past SMS are scanned again
            lastDeleted?.smsKey?.let { preferences.dismissSms(it) }
            repository.deleteById(id)
        }
    }

    /**
     * Puts back the expense just deleted, as it was stored, under its old id. Waits for the delete
     * to finish, so an Undo tapped straight away still has the stored copy, never a converted one.
     */
    fun restoreTransaction(id: Long) {
        val pending = deleting
        viewModelScope.launch {
            pending?.join()
            lastDeleted?.takeIf { it.id == id }?.let { restored ->
                restored.smsKey?.let { preferences.undismissSms(it) }
                repository.addTransaction(restored)
            }
        }
    }

    fun confirmTransaction(id: Long) {
        viewModelScope.launch {
            // Confirming an SMS expense trusts its bank, so its next SMS need no review
            repository.getStored(id)?.sender?.let { preferences.trustSenders(listOf(it)) }
            repository.confirm(id)
        }
    }

    /** The money for an owed expense has come back. */
    fun markPaid(id: Long) {
        viewModelScope.launch { repository.markPaid(id) }
    }

    fun confirmAllReviews() {
        viewModelScope.launch {
            preferences.trustSenders(repository.sendersToReview())
            repository.confirmAll()
        }
    }

    fun setSelectedMonth(month: YearMonth) {
        _selectedMonth.value = month
    }

    fun setDefaultCurrency(currency: String) {
        preferences.defaultCurrency = currency
        _defaultCurrency.value = currency
        // Totals re-add in the new currency; no expense is rewritten
        rates.setDisplay(currency)
        syncRates()
    }

    fun setThemeMode(mode: String) {
        preferences.themeMode = mode
        _themeMode.value = mode
    }

    fun setMonthlyBudget(amount: Double) {
        preferences.monthlyBudget = amount
        _monthlyBudget.value = amount
    }

    fun setSmsAutoSave(enabled: Boolean) {
        preferences.isSmsAutoSaveEnabled = enabled
        _smsAutoSave.value = enabled
    }

    /** Whether an expense with this id is still saved. */
    suspend fun isStored(id: Long): Boolean = repository.getStored(id) != null

    /** Scans the inbox if an incoming bank SMS couldn't be saved while the app was away. */
    fun rescanSmsIfNeeded(context: android.content.Context) {
        if (!preferences.needsSmsRescan || _isScanningSms.value) return
        preferences.needsSmsRescan = false
        // A scan that stops early is tried again next time; one SMS that can't be saved isn't, or it would never end
        if (preferences.isSmsAutoSaveEnabled) scanSmsInbox(context) { if (it.stoppedEarly) preferences.needsSmsRescan = true }
    }

    fun scanSmsInbox(context: android.content.Context, onResult: (SmsScanResult) -> Unit = {}) {
        viewModelScope.launch {
            _isScanningSms.value = true
            try {
                val result = SmsReader.scanInbox(context, repository, preferences, rates.fx.value)
                syncRates()
                onResult(result)
            } finally {
                _isScanningSms.value = false
            }
        }
    }

    /** Writes every expense to [uri] as CSV; [onDone] gets how many, or null if it failed. */
    fun exportTo(context: android.content.Context, uri: Uri, onDone: (Int?) -> Unit) {
        viewModelScope.launch {
            val count = withContext(Dispatchers.IO) {
                runCatching {
                    val all = repository.getAllStored()
                    // Built in full before the file is opened, since opening it empties it: a failure
                    // while reading or formatting leaves an existing file as it was
                    val bytes = CsvBackup.write(all).toByteArray()
                    context.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(bytes) }
                    all.size
                }.rethrowCancellation().getOrNull()
            }
            onDone(count)
        }
    }

    /** Adds the expenses in the CSV at [uri] that aren't here already, and says how it went. */
    fun importFrom(context: android.content.Context, uri: Uri, onDone: (ImportResult) -> Unit) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                // 10 MB is about 100,000 expenses; a bigger file is refused rather than read into memory
                val opened = runCatching {
                    context.contentResolver.openInputStream(uri)?.use { Opened(it.readAtMost(10 * 1024 * 1024)) }
                }.rethrowCancellation().getOrNull()
                val bytes = opened?.bytes
                val file = bytes?.let { CsvBackup.readFile(it.decodeToString(), preferences.defaultCurrency) }
                when {
                    opened == null -> ImportResult(failure = ImportResult.Failure.CouldNotOpen)
                    bytes == null -> ImportResult(failure = ImportResult.Failure.TooBig)
                    file == null -> ImportResult(failure = ImportResult.Failure.NotSpendly)
                    else -> runCatching {
                        val fresh = CsvBackup.newOnes(file.expenses, repository.getAllStored())
                        repository.insertAll(fresh)
                        syncRates()
                        ImportResult(
                            added = fresh.size,
                            skipped = file.skipped,
                            toReview = fresh.count { it.status == TransactionStatus.NEEDS_REVIEW }
                        )
                    }.rethrowCancellation().getOrElse { ImportResult(failure = ImportResult.Failure.CouldNotSave) }
                }
            }
            onDone(result)
        }
    }

    // A file that opened, with its bytes, or null bytes when it was too big to read
    private class Opened(val bytes: ByteArray?)

    fun clearAllData() {
        viewModelScope.launch {
            repository.clearAll()
            // A fresh start: a scan may bring back any SMS, including ones deleted before
            preferences.clearDismissedSms()
        }
    }

    fun loadSampleData() {
        viewModelScope.launch {
            val freshData = SampleData.transactions.map { it.copy(id = 0) }
            repository.insertAll(freshData)
        }
    }

    companion object {
        fun provideFactory(
            repository: TransactionRepository,
            preferences: SpendlyPreferences,
            rates: Rates,
            syncRates: () -> Unit
        ): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return SpendlyViewModel(repository, preferences, rates, syncRates) as T
                }
            }
    }
}

/** A failure other than the screen going away; cancellation carries on as cancellation. */
private fun <T> Result<T>.rethrowCancellation(): Result<T> =
    onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }
