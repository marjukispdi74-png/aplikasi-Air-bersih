package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.local.BillingRepository
import com.example.data.local.BusinessConfigPreferences
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private lateinit var repository: BillingRepository

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = BillingRepository(
            customerDao = db.customerDao(),
            waterBillDao = db.waterBillDao(),
            configPreferences = BusinessConfigPreferences(context)
        )
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `read string from context`() {
        val appName = context.getString(R.string.app_name)
        assertEquals("Biro Marjuki", appName)
    }

    @Test
    fun `seed customers generate monthly bills and pay bill`() = runTest {
        val seeded = repository.seedCustomersBatch(
            defaultAddress = "RT 11",
            defaultTariff = 50_000L,
            targetCount = 150,
            existingCustomers = emptyList()
        )
        assertEquals(150, seeded.getOrThrow())

        val customers = repository.observeCustomers().first()
        assertEquals(150, customers.size)
        assertEquals("001", customers.first().customerNumber)
        assertEquals("150", customers.last().customerNumber)

        val generated = repository.generateMonthlyBills(
            period = "2026-12",
            periodLabel = "Desember 2026",
            customers = customers,
            existingBills = emptyList(),
            defaultTariff = 50_000L
        )
        assertEquals(150, generated.getOrThrow())

        val billsBeforePay = repository.observeBills().first()
        assertEquals(150, billsBeforePay.size)
        assertTrue(billsBeforePay.all { !it.isPaid() })

        val targetCustomer = customers.first()
        val targetBill = billsBeforePay.first { it.customerId == targetCustomer.id }
        val paidResult = repository.payBill(
            customer = targetCustomer,
            period = "2026-12",
            periodLabel = "Desember 2026",
            amount = 50_000L,
            paymentMethod = "TUNAI",
            notes = "Lunas di tempat",
            existingBill = targetBill
        )
        val paidBill = paidResult.getOrThrow()
        assertTrue(paidBill.isPaid())
        assertEquals("BM-202612-001", paidBill.receiptNumber)

        val billsAfterPay = repository.observeBills().first()
        assertEquals(149, billsAfterPay.count { !it.isPaid() })
        assertEquals(1, billsAfterPay.count { it.isPaid() })
    }
}
