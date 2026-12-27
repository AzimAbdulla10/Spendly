package com.example.spendly

import java.time.format.DateTimeFormatter
import com.example.spendly.data.model.spend
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.ui.NavDisplay
import com.example.spendly.ui.SpendlyViewModel
import com.example.spendly.ui.activity.ActivityScreen
import com.example.spendly.ui.calendar.CalendarScreen
import com.example.spendly.ui.categories.CategoriesScreen
import com.example.spendly.ui.categories.CategoryDetailScreen
import com.example.spendly.data.model.Category
import java.time.YearMonth
import com.example.spendly.ui.components.GlassWallpaper
import com.example.spendly.ui.components.LocalGlassBackdrop
import androidx.compose.ui.geometry.Offset
import com.example.spendly.ui.components.CircleReveal
import com.example.spendly.ui.theme.SpendlyTheme
import com.example.spendly.ui.components.StitchBottomDock
import com.example.spendly.ui.components.glassBackdropSource
import com.example.spendly.ui.components.rememberGlassBackdrop
import com.example.spendly.ui.components.StitchNavDestination
import com.example.spendly.ui.home.HomeScreen
import com.example.spendly.ui.insights.InsightsScreen
import com.example.spendly.ui.settings.SettingsScreen
import com.example.spendly.ui.transaction.AddTransactionScreen
import com.example.spendly.ui.theme.Motion
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.example.spendly.data.currencySymbol
import com.example.spendly.data.model.Transaction
import com.example.spendly.data.model.TransactionStatus
import com.example.spendly.ui.components.DockClearance
import java.time.LocalDate
import kotlinx.coroutines.delay
import android.widget.Toast
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.animation.scaleIn
import androidx.navigation3.runtime.NavEntryDecorator
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.compose.runtime.mutableIntStateOf
import com.example.spendly.ui.activity.ActivityFilter
import com.example.spendly.widget.WidgetLaunch
import com.example.spendly.widget.WidgetTarget
import com.example.spendly.ui.components.LocalShownMemory
import com.example.spendly.ui.components.LocalToday
import com.example.spendly.ui.components.ShownMemory
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.Role
import android.Manifest
import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.key
import com.example.spendly.data.RecordResult
import com.example.spendly.data.formatMoney
import com.example.spendly.data.model.SubscriptionStatus
import com.example.spendly.subscriptions.SubscriptionDraft
import com.example.spendly.subscriptions.SubscriptionNotifier
import com.example.spendly.subscriptions.fromExpense
import com.example.spendly.subscriptions.namesMatch
import com.example.spendly.subscriptions.toDraft
import com.example.spendly.ui.subscriptions.ReminderTrouble
import com.example.spendly.ui.subscriptions.SheetActions
import com.example.spendly.ui.subscriptions.SubscriptionSheet
import com.example.spendly.ui.subscriptions.SubscriptionsScreen

// Screen motion. Screens are transparent over one wallpaper, so every transition fades
// as it moves, which keeps two screens from visibly overlapping.
private fun slideForward() =
    (slideInHorizontally(Motion.enter(delayMillis = Motion.HandOff)) { it / 6 } + fadeIn(Motion.fadeInAfter())) togetherWith
        (slideOutHorizontally(Motion.exit()) { -it / 12 } + fadeOut(Motion.fadeOutFirst()))

private fun slideBack() =
    (slideInHorizontally(Motion.enter(delayMillis = Motion.HandOff)) { -it / 12 } + fadeIn(Motion.fadeInAfter())) togetherWith
        (slideOutHorizontally(Motion.exit()) { it / 6 } + fadeOut(Motion.fadeOutFirst()))


// Tabs sit side by side rather than on top of each other, so switching them fades through
private val TabMotion = NavDisplay.transitionSpec {
    (fadeIn(Motion.fadeInAfter()) + scaleIn(Motion.enter(delayMillis = Motion.HandOff), initialScale = 0.98f)) togetherWith
        fadeOut(Motion.fadeOutFirst())
}

// Add expense grows out of the + button and shrinks back into it (CircleReveal does the motion);
// the screen underneath stays put, and on the way back it waits beneath the shrinking circle
private val RevealMotion = NavDisplay.transitionSpec {
    EnterTransition.None togetherWith ExitTransition.KeepUntilTransitionsFinished
} + NavDisplay.popTransitionSpec {
    (EnterTransition.None togetherWith ExitTransition.KeepUntilTransitionsFinished).apply { targetContentZIndex = -1f }
} + NavDisplay.predictivePopTransitionSpec { _ ->
    (EnterTransition.None togetherWith ExitTransition.KeepUntilTransitionsFinished).apply { targetContentZIndex = -1f }
}

@Composable
fun MainNavigation(
    viewModel: SpendlyViewModel? = null,
    openTransactionId: Long? = null,
    onTransactionOpened: () -> Unit = {},
    openSubscriptionId: Long? = null,
    onSubscriptionOpened: () -> Unit = {},
    widgetTarget: WidgetTarget? = null,
    onWidgetTargetOpened: () -> Unit = {}
) {
    val context = LocalContext.current.applicationContext as SpendlyApplication
    val vm: SpendlyViewModel = viewModel ?: viewModel(
        factory = SpendlyViewModel.provideFactory(context.repository, context.subscriptions, context.preferences, context.rates, context::syncRates)
    )

    val transactions by vm.transactions.collectAsStateWithLifecycle()
    val hasAnyExpenses by vm.hasAnyExpenses.collectAsStateWithLifecycle()
    val recentTransactions by vm.recentTransactions.collectAsStateWithLifecycle()
    val monthlyTotal by vm.monthlyTotal.collectAsStateWithLifecycle()
    val monthAbroad by vm.monthAbroad.collectAsStateWithLifecycle()
    val reviewCount by vm.reviewCount.collectAsStateWithLifecycle()
    val owedTotal by vm.owedTotal.collectAsStateWithLifecycle()
    val categoryTotals by vm.categoryTotals.collectAsStateWithLifecycle()
    val weeklySpending by vm.weeklySpending.collectAsStateWithLifecycle()
    val defaultCurrency by vm.defaultCurrency.collectAsStateWithLifecycle()
    val spendingCurrency by vm.spendingCurrency.collectAsStateWithLifecycle()
    val fx by vm.fx.collectAsStateWithLifecycle()
    val smsAutoSave by vm.smsAutoSave.collectAsStateWithLifecycle()
    val isScanningSms by vm.isScanningSms.collectAsStateWithLifecycle()
    val themeMode by vm.themeMode.collectAsStateWithLifecycle()
    val selectedMonth by vm.selectedMonth.collectAsStateWithLifecycle()
    val monthlyBudget by vm.monthlyBudget.collectAsStateWithLifecycle()
    val today by vm.today.collectAsStateWithLifecycle()
    val subscriptions by vm.subscriptions.collectAsStateWithLifecycle()
    val subscriptionSummary by vm.subscriptionSummary.collectAsStateWithLifecycle()
    val subscriptionChips by vm.subscriptionChips.collectAsStateWithLifecycle()
    val subscriptionUndo by vm.subscriptionUndo.collectAsStateWithLifecycle()
    // Bumped on every return to the app, so "Reminders are off" follows a change made in Settings
    var resumed by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) {
        vm.refreshToday()
        vm.rescanSmsIfNeeded(context)
        resumed++
        onPauseOrDispose { }
    }

    // The subscription sheet, over whatever screen opened it: "new", "plan:<id>", "expense:<id>" or "suggest:<payee>"
    var sheet by rememberSaveable { mutableStateOf<String?>(null) }

    // Subscription reminders need notifications: asked the first time a plan is saved in a launch
    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { resumed++ }
    var askedForReminders by rememberSaveable { mutableStateOf(false) }
    val askForReminders = {
        if (!askedForReminders && SubscriptionNotifier.needsPermission(context)) {
            askedForReminders = true
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    val backStack = rememberNavBackStack(HomeDestination)

    // From an SMS expense notification for an expense since deleted: say so, and forget it, so it
    // can't open later
    LaunchedEffect(openTransactionId) {
        val id = openTransactionId ?: return@LaunchedEffect
        if (!vm.isStored(id)) {
            onTransactionOpened()
            Toast.makeText(context, "That expense was deleted", Toast.LENGTH_SHORT).show()
        }
    }

    // From an SMS expense notification: open it once it's loaded
    LaunchedEffect(openTransactionId, transactions) {
        val id = openTransactionId ?: return@LaunchedEffect
        if (transactions.any { it.id == id }) {
            backStack.add(EditTransactionDestination(id))
            onTransactionOpened()
        }
    }

    // From a subscription reminder: open that plan, or say it's gone
    LaunchedEffect(openSubscriptionId) {
        val id = openSubscriptionId ?: return@LaunchedEffect
        if (vm.isSubscriptionStored(id)) backStack.add(SubscriptionsDestination(openId = id))
        else Toast.makeText(context, "That subscription was deleted", Toast.LENGTH_SHORT).show()
        onSubscriptionOpened()
    }

    // From a home screen widget: start from Home, then open what was tapped
    // Set by a This week widget tap, cleared once Insights has switched to weekly
    var insightsWeekly by remember { mutableStateOf(false) }
    LaunchedEffect(widgetTarget) {
        val target = widgetTarget ?: return@LaunchedEffect
        backStack.add(HomeDestination)
        while (backStack.size > 1) backStack.removeAt(0)
        when (target.screen) {
            WidgetLaunch.WEEK -> {
                backStack.add(InsightsDestination)
                insightsWeekly = true
            }
            WidgetLaunch.REVIEW -> backStack.add(ActivityDestination(reviewOnly = true))
            WidgetLaunch.ACTIVITY -> backStack.add(ActivityDestination())
            WidgetLaunch.ADD -> backStack.add(AddTransactionDestination(category = target.category))
        }
        onWidgetTargetOpened()
    }

    val currencySymbol = currencySymbol(defaultCurrency)

    val currentKey = backStack.lastOrNull()
    val showDock = currentKey !is EditTransactionDestination && currentKey !is AddTransactionDestination

    // The dock marks the tab the current screen was opened from
    val currentDest = when (backStack.firstOrNull()) {
        is ActivityDestination -> StitchNavDestination.ACTIVITY
        CalendarDestination -> StitchNavDestination.CALENDAR
        InsightsDestination -> StitchNavDestination.INSIGHTS
        else -> StitchNavDestination.HOME
    }
    val goToTab: (NavKey) -> Unit = { tab ->
        while (backStack.size > 1) backStack.removeLastOrNull()
        if (backStack.lastOrNull() != tab) {
            backStack.removeLastOrNull()
            backStack.add(tab)
        }
    }

    // The expense just deleted, offered back for a few seconds; kept through a rotation
    var deleted by rememberSaveable { mutableStateOf<Long?>(null) }
    // 5 seconds, or longer when the phone's accessibility settings ask for more time to act
    val accessibility = LocalAccessibilityManager.current
    LaunchedEffect(deleted) {
        if (deleted != null) {
            delay(accessibility?.calculateRecommendedTimeoutMillis(5_000, containsText = true, containsControls = true) ?: 5_000)
            deleted = null
        }
    }

    val backdrop = rememberGlassBackdrop()

    // Where the + button was tapped, so Add expense grows out of it (opened another way, from the
    // bottom centre or wherever the + last was)
    var addFrom by remember { mutableStateOf(Offset.Unspecified) }

    // Each screen's animation memory lives while the screen is in the back stack. Tabs keep
    // theirs when you switch away, so charts don't replay their entrance on every tab change.
    // (A NavEntry's contentKey defaults to its key's toString().)
    val shownMemories = remember { HashMap<Any, ShownMemory>() }
    val tabContentKeys = remember {
        setOf<NavKey>(HomeDestination, ActivityDestination(), ActivityDestination(reviewOnly = true), ActivityDestination(owedOnly = true), CalendarDestination, InsightsDestination)
            .map { it.toString() }
            .toSet()
    }
    val shownMemoryDecorator = remember {
        NavEntryDecorator<NavKey>(
            onPop = { contentKey -> if (contentKey !in tabContentKeys) shownMemories.remove(contentKey) },
            decorate = { entry ->
                val memory = shownMemories.getOrPut(entry.contentKey) { ShownMemory() }
                CompositionLocalProvider(LocalShownMemory provides memory) { entry.Content() }
            }
        )
    }

    CompositionLocalProvider(LocalGlassBackdrop provides backdrop, LocalToday provides today) {
        Box(modifier = Modifier.fillMaxSize()) {
            // Wallpaper + screens are recorded so the floating dock can blur them
            Box(modifier = Modifier.fillMaxSize().glassBackdropSource(backdrop)) {
                GlassWallpaper(modifier = Modifier.fillMaxSize())
                NavDisplay(
                    backStack = backStack,
                    onBack = {
                        if (backStack.size > 1) {
                            backStack.removeLastOrNull()
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                    entryDecorators = listOf(rememberSaveableStateHolderNavEntryDecorator(), shownMemoryDecorator),
                    // Everything else drills in from the right and follows the back gesture out
                    transitionSpec = { slideForward() },
                    popTransitionSpec = { slideBack() },
                    predictivePopTransitionSpec = { _ -> slideBack() },
                    entryProvider = entryProvider {
                        entry<HomeDestination>(metadata = TabMotion) {
                            HomeScreen(
                                onTransactionClick = { id -> backStack.add(EditTransactionDestination(id)) },
                                onReviewClick = { goToTab(ActivityDestination(reviewOnly = true)) },
                                onViewAllClick = { goToTab(ActivityDestination()) },
                                owedTotal = owedTotal,
                                onOwedClick = { goToTab(ActivityDestination(owedOnly = true)) },
                                onCategoriesClick = { backStack.add(CategoriesDestination) },
                                onCategoryClick = { backStack.add(CategoryDetailDestination(it.name, selectedMonth.toString())) },
                                onSettingsClick = { backStack.add(SettingsDestination) },
                                monthlyTotal = monthlyTotal,
                                monthAbroad = monthAbroad,
                                monthlyBudget = monthlyBudget,
                                transactionCount = remember(transactions, selectedMonth) { transactions.count { YearMonth.from(it.date) == selectedMonth && it.spend > 0 } },
                                hasAnyExpenses = hasAnyExpenses,
                                recentTransactions = recentTransactions,
                                reviewCount = reviewCount,
                                weeklySpending = weeklySpending,
                                today = today,
                                categoryTotals = categoryTotals,
                                defaultCurrency = defaultCurrency,
                                selectedMonth = selectedMonth,
                                onMonthSelected = { vm.setSelectedMonth(it) },
                                subscriptionSummary = subscriptionSummary,
                                subscriptionChips = subscriptionChips,
                                onSubscriptionsClick = { backStack.add(SubscriptionsDestination()) },
                                onSubscriptionClick = { backStack.add(SubscriptionsDestination(openId = it)) },
                                onAddSubscription = { backStack.add(SubscriptionsDestination(addNew = true)) }
                            )
                        }
                        entry<SubscriptionsDestination> { key ->
                            // Opened on a plan or on a new one: once, not again on the way back
                            var opened by rememberSaveable { mutableStateOf(false) }
                            LaunchedEffect(Unit) {
                                if (!opened) {
                                    opened = true
                                    if (key.addNew) sheet = "new" else if (key.openId > 0) sheet = "plan:${key.openId}"
                                }
                            }
                            val trouble = remember(resumed, subscriptions) {
                                val live = subscriptions.any { it.status != SubscriptionStatus.CANCELLED }
                                val lastCheck = vm.subscriptionLastCheck()
                                when {
                                    !live -> null
                                    !SubscriptionNotifier.canPost(context) -> ReminderTrouble.OFF
                                    lastCheck != null && System.currentTimeMillis() - lastCheck > 36 * 60 * 60 * 1000L -> ReminderTrouble.LATE
                                    else -> null
                                }
                            }
                            SubscriptionsScreen(
                                summary = subscriptionSummary,
                                today = today,
                                fx = fx,
                                trouble = trouble,
                                lastCheck = vm.subscriptionLastCheck(),
                                onBack = { if (backStack.lastOrNull() == key) backStack.removeLastOrNull() },
                                onAdd = { sheet = "new" },
                                onOpen = { sheet = "plan:$it" },
                                onAddRenewal = { row ->
                                    row.addCharge?.let { charge ->
                                        vm.recordRenewal(row.plan.id, charge) { result ->
                                            if (result is RecordResult.Found) Toast.makeText(context, "${row.plan.name} is already in your expenses", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                },
                                onTrackSuggestion = { sheet = "suggest:${it.key}" },
                                onDismissSuggestion = { vm.dismissSuggestion(it.key) },
                                onAllowNotifications = {
                                    if (!askedForReminders && SubscriptionNotifier.needsPermission(context)) askForReminders()
                                    else context.startActivity(
                                        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                                            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    )
                                }
                            )
                        }
                        entry<ActivityDestination>(metadata = TabMotion) { key ->
                            ActivityScreen(
                                transactions = transactions,
                                initialFilter = when {
                                    key.reviewOnly -> ActivityFilter.REVIEW
                                    key.owedOnly -> ActivityFilter.OWED
                                    else -> ActivityFilter.ALL
                                },
                                onPaid = { vm.markPaid(it) },
                                onTransactionClick = { id -> backStack.add(EditTransactionDestination(id)) },
                                onConfirm = { vm.confirmTransaction(it) },
                                onConfirmAll = { vm.confirmAllReviews() },
                                currencySymbol = currencySymbol
                            )
                        }
                        entry<CalendarDestination>(metadata = TabMotion) {
                            CalendarScreen(
                                transactions = transactions,
                                selectedMonth = selectedMonth,
                                onMonthSelected = { vm.setSelectedMonth(it) },
                                today = today,
                                onTransactionClick = { id -> backStack.add(EditTransactionDestination(id)) },
                                onAddForDate = { date -> backStack.add(AddTransactionDestination(date = date.toString())) },
                                currencySymbol = currencySymbol
                            )
                        }
                        entry<InsightsDestination>(metadata = TabMotion) {
                            InsightsScreen(
                                transactions = transactions,
                                currencySymbol = currencySymbol,
                                defaultCurrency = defaultCurrency,
                                selectedMonth = selectedMonth,
                                onMonthSelected = { vm.setSelectedMonth(it) },
                                onCategoryClick = { backStack.add(CategoryDetailDestination(it.name, selectedMonth.toString())) },
                                weeklyRequest = insightsWeekly,
                                onWeeklyShown = { insightsWeekly = false }
                            )
                        }
                        entry<SettingsDestination> {
                            SettingsScreen(
                                onBack = { backStack.removeLastOrNull() },
                                defaultCurrency = defaultCurrency,
                                currencyNote = listOfNotNull(
                                    fx.updated?.let { "rates from ${it.format(DateTimeFormatter.ofPattern("d MMM"))}" } ?: "built-in rates",
                                    transactions.groupingBy { it.currency }.eachCount().takeIf { it.size > 1 }
                                        ?.entries?.sortedByDescending { it.value }?.joinToString(", ") { "${it.value} ${it.key}" }
                                ).joinToString(" \u00B7 "),
                                onCurrencySelected = { vm.setDefaultCurrency(it) },
                                monthlyBudget = monthlyBudget,
                                onMonthlyBudgetChanged = { vm.setMonthlyBudget(it) },
                                smsAutoSave = smsAutoSave,
                                onSmsAutoSaveChanged = { vm.setSmsAutoSave(it) },
                                isScanningSms = isScanningSms,
                                onScanSms = { onResult -> vm.scanSmsInbox(context, onResult) },
                                reviewCount = reviewCount,
                                onReviewInboxClick = { goToTab(ActivityDestination(reviewOnly = true)) },
                                expenseCount = transactions.size,
                                subscriptionCount = subscriptions.size,
                                activeSubscriptions = subscriptionSummary.activeCount,
                                subscriptionsMonthly = formatMoney(currencySymbol, subscriptionSummary.monthly),
                                onSubscriptionsClick = { backStack.add(SubscriptionsDestination()) },
                                onExport = { uri, onDone -> vm.exportTo(context, uri, onDone) },
                                onImport = { uri, onDone -> vm.importFrom(context, uri, onDone) },
                                onClearAllData = { vm.clearAllData() },
                                onLoadSampleData = { vm.loadSampleData() },
                                themeMode = themeMode,
                                onThemeModeSelected = { vm.setThemeMode(it) }
                            )
                        }
                        entry<CategoriesDestination> {
                            CategoriesScreen(
                                transactions = transactions,
                                month = selectedMonth,
                                onMonthChange = { vm.setSelectedMonth(it) },
                                onCategoryClick = { cat, month ->
                                    backStack.add(CategoryDetailDestination(cat.name, month.toString()))
                                },
                                onBack = { backStack.removeLastOrNull() },
                                currencySymbol = currencySymbol
                            )
                        }
                        entry<CategoryDetailDestination> { key ->
                            CategoryDetailScreen(
                                category = Category.valueOf(key.categoryName),
                                initialMonth = YearMonth.parse(key.yearMonth),
                                transactions = transactions,
                                onTransactionClick = { id -> backStack.add(EditTransactionDestination(id)) },
                                onBack = { backStack.removeLastOrNull() },
                                currencySymbol = currencySymbol
                            )
                        }
                        entry<AddTransactionDestination>(metadata = RevealMotion) { key ->
                            CircleReveal(origin = addFrom, flash = SpendlyTheme.colors.dockAction) {
                                AddTransactionScreen(
                                    prefillAmount = key.prefillAmount,
                                    prefillCategory = key.category?.let { name -> Category.entries.firstOrNull { it.name == name } },
                                    past = transactions,
                                    initialDate = key.date?.let { LocalDate.parse(it) } ?: today,
                                    defaultCurrency = defaultCurrency,
                                    spendingCurrency = spendingCurrency,
                                    fx = fx,
                                    onSaved = { amount, category, item, date, sharing, currency, manualRate ->
                                        vm.addTransaction(amount, category, item, date, sharing, currency, manualRate)
                                    },
                                    // Also called a moment after saving, when back may already have closed it
                                    onCancel = { if (backStack.lastOrNull() is AddTransactionDestination) backStack.removeLastOrNull() }
                                )
                            }
                        }
                        // Editing is the Add expense screen, opened on an existing expense
                        entry<EditTransactionDestination> { key ->
                            val close = { if (backStack.lastOrNull() == key) backStack.removeLastOrNull() }
                            // Kept while the screen slides away after a delete, when the row is gone
                            var shown by remember { mutableStateOf<Transaction?>(null) }
                            transactions.find { it.id == key.transactionId }?.let { shown = it }
                            val tx = shown
                            if (tx != null) {
                                AddTransactionScreen(
                                    editing = tx,
                                    defaultCurrency = defaultCurrency,
                                    fx = fx,
                                    onSaved = { amount, category, item, date, sharing, currency, manualRate ->
                                        vm.updateTransaction(
                                            tx.copy(
                                                amount = amount,
                                                currency = currency,
                                                category = category,
                                                item = item,
                                                date = date,
                                                paidBack = sharing.paidBack,
                                                owed = sharing.owed,
                                                myShare = sharing.myShare,
                                                status = TransactionStatus.CONFIRMED
                                            ),
                                            manualRate
                                        )
                                    },
                                    onDelete = {
                                        vm.deleteTransaction(tx.id)
                                        deleted = tx.id
                                        close()
                                    },
                                    // The plan this expense pays for, if one is tracked: the repeat button opens it
                                    trackedAs = trackedPlan(tx, subscriptions)?.name,
                                    onTrack = {
                                        val plan = trackedPlan(tx, subscriptions)
                                        if (plan != null) backStack.add(SubscriptionsDestination(openId = plan.id)) else sheet = "expense:${tx.id}"
                                    },
                                    onCancel = { close() }
                                )
                            }
                        }
                    }
                )
            }

            // Undo for a delete: a pill above the dock (or the bottom edge) for a few seconds
            AnimatedVisibility(
                visible = deleted != null,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = if (showDock) DockClearance else 16.dp),
                enter = fadeIn(Motion.enter()) + slideInVertically(Motion.enter()) { it / 2 },
                exit = fadeOut(Motion.exit())
            ) {
                val colors = SpendlyTheme.colors
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(colors.popup)
                        .border(1.dp, colors.border, CircleShape)
                        .padding(start = 16.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Announced as it appears, so TalkBack users know Undo is there
                    Text(
                        "Expense deleted",
                        fontSize = 14.sp,
                        color = colors.textPrimary,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                    )
                    Text(
                        text = "Undo",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        color = colors.onPrimary,
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable(role = Role.Button) {
                                deleted?.let { vm.restoreTransaction(it) }
                                deleted = null
                            }
                            .background(colors.primary)
                            .padding(horizontal = 14.dp, vertical = 8.dp)
                    )
                }
            }

            // Undo for a subscription just cancelled, added or skipped
            LaunchedEffect(subscriptionUndo) {
                if (subscriptionUndo != null) {
                    delay(accessibility?.calculateRecommendedTimeoutMillis(5_000, containsText = true, containsControls = true) ?: 5_000)
                    vm.clearSubscriptionUndo()
                }
            }
            AnimatedVisibility(
                visible = subscriptionUndo != null && deleted == null,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = if (showDock) DockClearance else 16.dp),
                enter = fadeIn(Motion.enter()) + slideInVertically(Motion.enter()) { it / 2 },
                exit = fadeOut(Motion.exit())
            ) {
                val colors = SpendlyTheme.colors
                var shownMessage by remember { mutableStateOf("") }
                subscriptionUndo?.let { shownMessage = it.message }
                Row(
                    modifier = Modifier
                        .padding(horizontal = 24.dp)
                        .clip(CircleShape)
                        .background(colors.popup)
                        .border(1.dp, colors.border, CircleShape)
                        .padding(start = 16.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        shownMessage,
                        fontSize = 14.sp,
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false).semantics { liveRegion = LiveRegionMode.Polite }
                    )
                    Text(
                        text = "Undo",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        color = colors.onPrimary,
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable(role = Role.Button) { vm.undoSubscription() }
                            .background(colors.primary)
                            .padding(horizontal = 14.dp, vertical = 8.dp)
                    )
                }
            }

            // The subscription sheet, over whichever screen opened it
            sheet?.let { request ->
                val kind = request.substringBefore(':')
                val arg = request.substringAfter(':', "")
                val close = { sheet = null }
                val onSaved: (com.example.spendly.data.model.Subscription, LocalDate?) -> Unit = { plan, recordedUpTo ->
                    vm.saveSubscription(plan, recordedUpTo)
                    if (plan.id == 0L) Toast.makeText(context, "${plan.name} added to subscriptions", Toast.LENGTH_SHORT).show()
                    close()
                    askForReminders()
                }
                key(request) {
                    when (kind) {
                        "plan" -> {
                            val plan = subscriptions.find { it.id == arg.toLongOrNull() }
                            if (plan != null) {
                                val row = (subscriptionSummary.rows + subscriptionSummary.cancelled).find { it.plan.id == plan.id }
                                SubscriptionSheet(
                                    plan = plan,
                                    draft = remember { plan.toDraft(today) },
                                    row = row,
                                    today = today,
                                    fx = fx,
                                    actions = SheetActions(
                                        onSave = onSaved,
                                        onAddRenewal = { charge ->
                                            vm.recordRenewal(plan.id, charge) { result ->
                                                if (result is RecordResult.Found) Toast.makeText(context, "${plan.name} is already in your expenses", Toast.LENGTH_SHORT).show()
                                            }
                                            close()
                                        },
                                        onSkipRenewal = { vm.skipRenewal(plan.id, it); close() },
                                        onRemindToCancel = { vm.remindToCancel(plan.id); askForReminders() },
                                        onKeep = { vm.keepSubscription(plan.id); close() },
                                        onCancelled = { vm.markSubscriptionCancelled(plan.id); close() },
                                        onDelete = { vm.deleteSubscription(plan.id); close() }
                                    ),
                                    onDismiss = close
                                )
                            }
                        }
                        "expense" -> transactions.find { it.id == arg.toLongOrNull() }?.let { tx ->
                            SubscriptionSheet(null, remember { fromExpense(tx, today) }, null, today, fx, SheetActions(onSave = onSaved), onDismiss = close)
                        }
                        "suggest" -> subscriptionSummary.suggestions.find { it.key == arg }?.let { s ->
                            SubscriptionSheet(null, remember { s.toDraft(today) }, null, today, fx, SheetActions(onSave = onSaved), onDismiss = close)
                        }
                        else -> SubscriptionSheet(null, remember { SubscriptionDraft(currency = defaultCurrency) }, null, today, fx, SheetActions(onSave = onSaved), onDismiss = close)
                    }
                }
            }

            // Floating Bottom Dock: slides away while adding or editing
            AnimatedVisibility(
                visible = showDock,
                modifier = Modifier.align(Alignment.BottomCenter),
                enter = slideInVertically(Motion.enter()) { it } + fadeIn(Motion.enter()),
                exit = slideOutVertically(Motion.exit(Motion.Medium)) { it } + fadeOut(Motion.exit())
            ) {
                StitchBottomDock(
                    currentDestination = currentDest,
                    onNavigate = { dest ->
                        goToTab(
                            when (dest) {
                                StitchNavDestination.HOME -> HomeDestination
                                StitchNavDestination.ACTIVITY -> ActivityDestination()
                                StitchNavDestination.CALENDAR -> CalendarDestination
                                StitchNavDestination.INSIGHTS -> InsightsDestination
                            }
                        )
                    },
                    onFabClick = { center ->
                        addFrom = center
                        backStack.add(AddTransactionDestination())
                    }
                )
            }
        }
    }
}

/** The live plan an expense pays for, matched by name, if one is tracked. */
private fun trackedPlan(t: Transaction, plans: List<com.example.spendly.data.model.Subscription>) =
    plans.firstOrNull { it.status != SubscriptionStatus.CANCELLED && (namesMatch(it.name, t.item) || namesMatch(it.name, t.merchant)) }
