package com.example.spendly.data.db

import androidx.room.TypeConverter
import com.example.spendly.data.model.Category
import com.example.spendly.data.model.TransactionSource
import com.example.spendly.data.model.TransactionStatus
import java.time.LocalDate
import java.time.LocalTime

class Converters {
    @TypeConverter fun fromLocalDate(value: String?): LocalDate? = value?.let { LocalDate.parse(it) }
    @TypeConverter fun toLocalDate(date: LocalDate?): String? = date?.toString()
    @TypeConverter fun fromLocalTime(value: String?): LocalTime? = value?.let { LocalTime.parse(it) }
    @TypeConverter fun toLocalTime(time: LocalTime?): String? = time?.toString()
    // A name this version doesn't know (an entry renamed or removed in a later version, then the
    // app rolled back) falls back instead of crashing every read: Other, typed by hand, and left
    // for the user to check
    @TypeConverter fun fromCategory(value: String?): Category? =
        value?.let { name -> Category.entries.firstOrNull { it.name == name } ?: Category.OTHER }
    @TypeConverter fun toCategory(cat: Category?): String? = cat?.name
    @TypeConverter fun fromSource(value: String?): TransactionSource? =
        value?.let { name -> TransactionSource.entries.firstOrNull { it.name == name } ?: TransactionSource.MANUAL }
    @TypeConverter fun toSource(src: TransactionSource?): String? = src?.name
    @TypeConverter fun fromStatus(value: String?): TransactionStatus? =
        value?.let { name -> TransactionStatus.entries.firstOrNull { it.name == name } ?: TransactionStatus.NEEDS_REVIEW }
    @TypeConverter fun toStatus(s: TransactionStatus?): String? = s?.name
}
