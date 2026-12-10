package com.example.data.model

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

data class BusinessConfig(
    val id: String = "business",
    val businessName: String = "Biro Marjuki",
    val address: String = "RT 11",
    val defaultTariff: Long = 50_000L,
    val targetCustomers: Long = 150L,
    val createdAt: Long? = null,
    val updatedAt: Long? = null
)

@Entity(
    tableName = "customers",
    indices = [Index(value = ["customerNumber"])]
)
data class Customer(
    @PrimaryKey val id: String = "",
    val customerNumber: String = "",
    val name: String = "",
    val address: String = "RT 11",
    val phone: String = "",
    val monthlyTariff: Long = 50_000L,
    val activeStatus: String = "ACTIVE",
    val createdAt: Long? = null,
    val updatedAt: Long? = null
) {
    fun isActive(): Boolean = activeStatus == "ACTIVE"
}

@Entity(
    tableName = "water_bills",
    indices = [
        Index(value = ["period"]),
        Index(value = ["customerId", "period"])
    ]
)
data class WaterBill(
    @PrimaryKey val id: String = "",
    val customerId: String = "",
    val customerNumber: String = "",
    val customerName: String = "",
    val customerAddress: String = "RT 11",
    val period: String = "",
    val periodLabel: String = "",
    val amount: Long = 50_000L,
    val paymentStatus: String = "UNPAID",
    val receiptNumber: String = "",
    val paymentMethod: String = "",
    val notes: String = "",
    val paidAt: Long? = null,
    val createdAt: Long? = null,
    val updatedAt: Long? = null
) {
    fun isPaid(): Boolean = paymentStatus == "PAID"
}

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

data class BillingPeriod(
    val key: String,   // e.g. "2026-12"
    val label: String  // e.g. "Desember 2026"
)

object BillingFormatter {
    private val indoLocale = Locale.forLanguageTag("id-ID")
    private val monthNames = listOf(
        "Januari", "Februari", "Maret", "April", "Mei", "Juni",
        "Juli", "Agustus", "September", "Oktober", "November", "Desember"
    )

    fun currentPeriod(): BillingPeriod {
        val cal = Calendar.getInstance()
        return fromYearMonth(cal.get(Calendar.YEAR), cal.get(Calendar.MONTH) + 1)
    }

    fun fromYearMonth(year: Int, month1Based: Int): BillingPeriod {
        val safeMonth = month1Based.coerceIn(1, 12)
        val key = String.format(Locale.US, "%04d-%02d", year, safeMonth)
        val label = "${monthNames[safeMonth - 1]} $year"
        return BillingPeriod(key = key, label = label)
    }

    fun shiftPeriod(periodKey: String, offsetMonths: Int): BillingPeriod {
        val parts = periodKey.split("-")
        val year = parts.getOrNull(0)?.toIntOrNull() ?: Calendar.getInstance().get(Calendar.YEAR)
        val month = parts.getOrNull(1)?.toIntOrNull() ?: (Calendar.getInstance().get(Calendar.MONTH) + 1)
        val cal = Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month - 1)
            set(Calendar.DAY_OF_MONTH, 1)
            add(Calendar.MONTH, offsetMonths)
        }
        return fromYearMonth(cal.get(Calendar.YEAR), cal.get(Calendar.MONTH) + 1)
    }

    fun recentPeriods(count: Int = 12): List<BillingPeriod> {
        val current = currentPeriod()
        return (0 until count).map { offset -> shiftPeriod(current.key, -offset) }
    }

    fun formatRupiah(amount: Long): String {
        val nf = NumberFormat.getIntegerInstance(indoLocale)
        return "Rp ${nf.format(amount)}"
    }

    fun formatTimestamp(timestampMillis: Long?): String {
        val millis = timestampMillis ?: return "-"
        val sdf = SimpleDateFormat("dd MMM yyyy, HH:mm", indoLocale)
        return sdf.format(Date(millis))
    }

    fun formatShortDate(timestampMillis: Long?): String {
        val millis = timestampMillis ?: return "-"
        val sdf = SimpleDateFormat("dd/MM/yyyy HH:mm", indoLocale)
        return sdf.format(Date(millis))
    }

    fun generateReceiptNumber(periodKey: String, customerNumber: String): String {
        val compactPeriod = periodKey.replace("-", "")
        val cleanNo = customerNumber.trim().ifBlank { "000" }
        return "BM-$compactPeriod-$cleanNo"
    }
}
