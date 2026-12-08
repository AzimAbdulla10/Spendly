package com.example.spendly.data

import android.content.Context
import android.content.SharedPreferences
import com.example.spendly.data.model.Category

class SpendlyPreferences(context: Context) {
    private val prefs: SharedPreferences = context.getSharedPreferences("spendly_prefs", Context.MODE_PRIVATE)

    var defaultCurrency: String
        get() = prefs.getString(KEY_DEFAULT_CURRENCY, "INR") ?: "INR"
        set(value) = prefs.edit().putString(KEY_DEFAULT_CURRENCY, value).apply()

    // The currency the last expense was added in; a new one starts there
    var spendingCurrency: String
        get() = prefs.getString(KEY_SPENDING_CURRENCY, null) ?: defaultCurrency
        set(value) = prefs.edit().putString(KEY_SPENDING_CURRENCY, value).apply()

    var isSmsAutoSaveEnabled: Boolean
        get() = prefs.getBoolean(KEY_SMS_AUTO_SAVE, true)
        set(value) = prefs.edit().putBoolean(KEY_SMS_AUTO_SAVE, value).apply()

    // Set when an incoming bank SMS couldn't be saved; the app scans the inbox when it next opens
    var needsSmsRescan: Boolean
        get() = prefs.getBoolean(KEY_SMS_RESCAN, false)
        set(value) = prefs.edit().putBoolean(KEY_SMS_RESCAN, value).apply()

    var themeMode: String
        get() = prefs.getString(KEY_THEME_MODE, "DARK") ?: "DARK"
        set(value) = prefs.edit().putString(KEY_THEME_MODE, value).apply()

    // Monthly spending target in the default currency; 0 means none is set
    var monthlyBudget: Double
        // Kept as text: a float rounds budgets past about 16 million (a yen budget, say).
        // Versions before v8 kept a float under the old key
        get() = prefs.getString(KEY_MONTHLY_BUDGET_TEXT, null)?.toDoubleOrNull()
            ?: runCatching { prefs.getFloat(KEY_MONTHLY_BUDGET, 0f).toDouble() }.getOrDefault(0.0)
        set(value) = prefs.edit().putString(KEY_MONTHLY_BUDGET_TEXT, value.toString()).remove(KEY_MONTHLY_BUDGET).apply()

    // The category the user last gave a payee, so its next SMS expense arrives already sorted
    fun learnedCategory(merchant: String): Category? =
        prefs.getString(KEY_MERCHANT_CATEGORY + merchant.trim().lowercase(), null)
            ?.let { name -> Category.entries.firstOrNull { it.name == name } }

    fun learnCategory(merchant: String, category: Category) {
        val name = merchant.trim().lowercase()
        if (name.isEmpty() || name == "unknown merchant") return
        prefs.edit().putString(KEY_MERCHANT_CATEGORY + name, category.name).apply()
    }

    /** A bank sender the user has confirmed an expense from, so its SMS are saved without review. */
    fun isTrustedSender(sender: String): Boolean = prefs.getBoolean(KEY_TRUSTED_SENDER + sender, false)

    fun trustSenders(senders: Collection<String>) {
        if (senders.isEmpty()) return
        prefs.edit().apply { senders.forEach { putBoolean(KEY_TRUSTED_SENDER + it, true) } }.apply()
    }

    /**
     * SMS whose expense the user deleted, so "Scan past SMS" doesn't bring them back. Kept by
     * key, which is the send time and a hash of the text, never the text itself; keys older than
     * a scan reaches are dropped as new ones come in.
     */
    val dismissedSms: Set<String>
        get() = prefs.getStringSet(KEY_DISMISSED_SMS, null)?.toSet().orEmpty()

    fun dismissSms(key: String) {
        val kept = com.example.spendly.sms.SmsReader.stillScannable(dismissedSms + key, System.currentTimeMillis())
        prefs.edit().putStringSet(KEY_DISMISSED_SMS, kept).apply()
    }

    fun undismissSms(key: String) {
        prefs.edit().putStringSet(KEY_DISMISSED_SMS, dismissedSms - key).apply()
    }

    fun clearDismissedSms() {
        prefs.edit().remove(KEY_DISMISSED_SMS).apply()
    }

    // Home screen widgets, shared by every Spendly widget
    var widgetLightBackground: Boolean
        get() = prefs.getBoolean(KEY_WIDGET_LIGHT, false)
        set(value) = prefs.edit().putBoolean(KEY_WIDGET_LIGHT, value).apply()

    var widgetTransparency: Int
        get() = prefs.getInt(KEY_WIDGET_TRANSPARENCY, 0)
        set(value) = prefs.edit().putInt(KEY_WIDGET_TRANSPARENCY, value).apply()

    // "TINTED", "DATA" or "FIGURES": how the widgets use colour (see WidgetColour)
    var widgetColour: String
        get() = prefs.getString(KEY_WIDGET_COLOUR, "TINTED") ?: "TINTED"
        set(value) = prefs.edit().putString(KEY_WIDGET_COLOUR, value).apply()

    var widgetHideAmounts: Boolean
        get() = prefs.getBoolean(KEY_WIDGET_HIDE_AMOUNTS, false)
        set(value) = prefs.edit().putBoolean(KEY_WIDGET_HIDE_AMOUNTS, value).apply()

    // SharedPreferences keeps listeners only weakly, so the one listener lives here
    private var changeListener: SharedPreferences.OnSharedPreferenceChangeListener? = null

    fun onChange(block: () -> Unit) {
        changeListener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> block() }
            .also(prefs::registerOnSharedPreferenceChangeListener)
    }

    companion object {
        private const val KEY_DEFAULT_CURRENCY = "key_default_currency"
        private const val KEY_SPENDING_CURRENCY = "key_spending_currency"
        private const val KEY_SMS_AUTO_SAVE = "key_sms_auto_save"
        private const val KEY_SMS_RESCAN = "key_sms_rescan"
        private const val KEY_THEME_MODE = "key_theme_mode"
        private const val KEY_MONTHLY_BUDGET = "key_monthly_budget"
        private const val KEY_MONTHLY_BUDGET_TEXT = "key_monthly_budget_text"
        private const val KEY_MERCHANT_CATEGORY = "merchant_category_"
        private const val KEY_TRUSTED_SENDER = "trusted_sender_"
        private const val KEY_DISMISSED_SMS = "key_dismissed_sms"
        private const val KEY_WIDGET_LIGHT = "key_widget_light"
        private const val KEY_WIDGET_TRANSPARENCY = "key_widget_transparency"
        private const val KEY_WIDGET_HIDE_AMOUNTS = "key_widget_hide_amounts"
        private const val KEY_WIDGET_COLOUR = "key_widget_colour"
    }
}
