package com.example.data.local

import android.content.Context
import com.example.data.model.BillingFormatter
import com.example.data.model.BusinessConfig
import com.example.data.model.Customer
import com.example.data.model.WaterBill
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.Locale
import java.util.UUID

class BillingRepository(
    private val customerDao: CustomerDao,
    private val waterBillDao: WaterBillDao,
    private val configPreferences: BusinessConfigPreferences
) {
    constructor(context: Context) : this(
        customerDao = AppDatabase.getInstance(context).customerDao(),
        waterBillDao = AppDatabase.getInstance(context).waterBillDao(),
        configPreferences = BusinessConfigPreferences(context.applicationContext)
    )

    private fun sanitizeId(raw: String): String {
        val cleaned = raw.replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
        return cleaned.take(120).ifBlank { "item_${System.currentTimeMillis()}" }
    }

    fun observeBusinessConfig(): Flow<BusinessConfig> = configPreferences.config

    suspend fun ensureBusinessConfig(): Result<Unit> {
        return try {
            configPreferences.ensureDefaults()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun saveBusinessConfig(
        businessName: String,
        address: String,
        defaultTariff: Long,
        targetCustomers: Long
    ): Result<Unit> {
        return try {
            val cleanName = businessName.trim().take(80)
            val cleanAddr = address.trim().take(150)
            require(cleanName.isNotEmpty()) { "Nama biro wajib diisi" }
            require(cleanAddr.isNotEmpty()) { "Alamat biro wajib diisi" }
            val safeTariff = defaultTariff.coerceIn(0L, 10_000_000L)
            val safeTarget = targetCustomers.coerceIn(1L, 5_000L)

            configPreferences.saveConfig(
                businessName = cleanName,
                address = cleanAddr,
                defaultTariff = safeTariff,
                targetCustomers = safeTarget
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun observeCustomers(): Flow<List<Customer>> {
        return customerDao.observeAll().map { list ->
            list.sortedWith(
                compareBy<Customer> { it.customerNumber.toIntOrNull() ?: Int.MAX_VALUE }
                    .thenBy { it.customerNumber }
                    .thenBy { it.name }
            )
        }
    }

    suspend fun saveCustomer(customer: Customer): Result<Unit> {
        return try {
            val cleanNumber = customer.customerNumber.trim().take(20)
            val cleanName = customer.name.trim().take(100)
            val cleanAddress = customer.address.trim().ifBlank { "RT 11" }.take(150)
            val cleanPhone = customer.phone.trim().take(30)
            val safeTariff = customer.monthlyTariff.coerceIn(0L, 10_000_000L)
            val safeStatus = if (customer.activeStatus == "INACTIVE") "INACTIVE" else "ACTIVE"

            require(cleanNumber.isNotEmpty()) { "Nomor pelanggan wajib diisi" }
            require(cleanName.isNotEmpty()) { "Nama pelanggan wajib diisi" }

            val now = System.currentTimeMillis()
            val id = customer.id.ifBlank { UUID.randomUUID().toString() }
            val entity = Customer(
                id = id,
                customerNumber = cleanNumber,
                name = cleanName,
                address = cleanAddress,
                phone = cleanPhone,
                monthlyTariff = safeTariff,
                activeStatus = safeStatus,
                createdAt = customer.createdAt ?: now,
                updatedAt = now
            )
            customerDao.upsert(entity)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun deleteCustomer(customerId: String): Result<Unit> {
        return try {
            require(customerId.isNotBlank()) { "ID pelanggan kosong" }
            customerDao.deleteById(customerId)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun seedCustomersBatch(
        defaultAddress: String,
        defaultTariff: Long,
        targetCount: Int,
        existingCustomers: List<Customer>
    ): Result<Int> {
        return try {
            val existingNumbers = existingCustomers.map { it.customerNumber.trim() }.toSet()
            val cleanAddress = defaultAddress.trim().ifBlank { "RT 11" }.take(150)
            val safeTariff = defaultTariff.coerceIn(0L, 10_000_000L)
            val safeTarget = targetCount.coerceIn(1, 500)

            val toCreate = (1..safeTarget).mapNotNull { num ->
                val padded = String.format(Locale.US, "%03d", num)
                if (padded in existingNumbers || num.toString() in existingNumbers) null
                else padded
            }

            if (toCreate.isEmpty()) return Result.success(0)

            val now = System.currentTimeMillis()
            val newCustomers = toCreate.map { padded ->
                Customer(
                    id = "cust_$padded",
                    customerNumber = padded,
                    name = "Pelanggan $padded",
                    address = cleanAddress,
                    phone = "",
                    monthlyTariff = safeTariff,
                    activeStatus = "ACTIVE",
                    createdAt = now,
                    updatedAt = now
                )
            }
            customerDao.upsertAll(newCustomers)
            Result.success(newCustomers.size)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun observeBills(): Flow<List<WaterBill>> {
        return waterBillDao.observeAll().map { list ->
            list.sortedWith(
                compareByDescending<WaterBill> { it.period }
                    .thenBy { it.customerNumber.toIntOrNull() ?: Int.MAX_VALUE }
                    .thenBy { it.customerName }
            )
        }
    }

    suspend fun generateMonthlyBills(
        period: String,
        periodLabel: String,
        customers: List<Customer>,
        existingBills: List<WaterBill>,
        defaultTariff: Long
    ): Result<Int> {
        return try {
            val existingKeys = existingBills
                .filter { it.period == period }
                .map { it.customerId }
                .toSet()

            val activeMissing = customers.filter { it.isActive() && it.id !in existingKeys }
            if (activeMissing.isEmpty()) return Result.success(0)

            val now = System.currentTimeMillis()
            val newBills = activeMissing.map { customer ->
                val billDocId = sanitizeId("${customer.id}_$period")
                val amount = (if (customer.monthlyTariff > 0L) customer.monthlyTariff else defaultTariff)
                    .coerceIn(0L, 10_000_000L)
                WaterBill(
                    id = billDocId,
                    customerId = customer.id.take(128),
                    customerNumber = customer.customerNumber.take(20),
                    customerName = customer.name.take(100),
                    customerAddress = customer.address.ifBlank { "RT 11" }.take(150),
                    period = period.take(20),
                    periodLabel = periodLabel.take(40),
                    amount = amount,
                    paymentStatus = "UNPAID",
                    receiptNumber = "",
                    paymentMethod = "",
                    notes = "",
                    paidAt = null,
                    createdAt = now,
                    updatedAt = now
                )
            }
            waterBillDao.upsertAll(newBills)
            Result.success(newBills.size)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun payBill(
        customer: Customer,
        period: String,
        periodLabel: String,
        amount: Long,
        paymentMethod: String,
        notes: String,
        existingBill: WaterBill?
    ): Result<WaterBill> {
        return try {
            val docId = existingBill?.id?.takeIf { it.isNotBlank() }
                ?: sanitizeId("${customer.id}_$period")

            val safeMethod = if (paymentMethod == "TRANSFER") "TRANSFER" else "TUNAI"
            val safeAmount = amount.coerceIn(0L, 10_000_000L)
            val cleanNotes = notes.trim().take(200)
            val receiptNumber = BillingFormatter.generateReceiptNumber(period, customer.customerNumber)
                .take(50)

            val existingInDb = waterBillDao.getById(docId)
            if (existingInDb != null && existingInDb.isPaid()) {
                return Result.success(existingInDb)
            }

            val now = System.currentTimeMillis()
            val paidBill = if (existingInDb != null) {
                existingInDb.copy(
                    amount = safeAmount,
                    paymentStatus = "PAID",
                    receiptNumber = receiptNumber,
                    paymentMethod = safeMethod,
                    notes = cleanNotes,
                    paidAt = now,
                    updatedAt = now
                )
            } else {
                WaterBill(
                    id = docId,
                    customerId = customer.id.take(128),
                    customerNumber = customer.customerNumber.take(20),
                    customerName = customer.name.take(100),
                    customerAddress = customer.address.ifBlank { "RT 11" }.take(150),
                    period = period.take(20),
                    periodLabel = periodLabel.take(40),
                    amount = safeAmount,
                    paymentStatus = "PAID",
                    receiptNumber = receiptNumber,
                    paymentMethod = safeMethod,
                    notes = cleanNotes,
                    paidAt = now,
                    createdAt = now,
                    updatedAt = now
                )
            }
            waterBillDao.upsert(paidBill)
            Result.success(paidBill)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun deleteBill(billId: String): Result<Unit> {
        return try {
            require(billId.isNotBlank()) { "ID tagihan kosong" }
            waterBillDao.deleteById(billId)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
