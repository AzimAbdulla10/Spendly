package com.example.spendly.ui.transaction

import com.example.spendly.data.model.Transaction

/**
 * Past expenses to offer while an item is typed, one per item with its latest amount and category.
 * [past] is newest first. With nothing typed yet, the items bought most often; otherwise those
 * with a word that starts with what's typed.
 */
internal fun suggestItems(past: List<Transaction>, typed: String, limit: Int = 4): List<Transaction> {
    val start = typed.trim().lowercase()
    val byItem = past.filter { it.item.isNotBlank() }.groupBy { it.item.trim().lowercase() }
    return byItem.entries
        .filter { (name, _) -> start.isEmpty() || name.startsWith(start) || name.contains(" $start") }
        // Ties keep the newest first
        .sortedByDescending { it.value.size }
        .take(limit)
        .map { it.value.first() }
}
