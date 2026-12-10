package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.data.model.Customer
import com.example.data.model.WaterBill
import kotlinx.coroutines.flow.Flow

@Dao
interface CustomerDao {
    @Query("SELECT * FROM customers")
    fun observeAll(): Flow<List<Customer>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(customer: Customer)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(customers: List<Customer>)

    @Query("DELETE FROM customers WHERE id = :customerId")
    suspend fun deleteById(customerId: String)
}

@Dao
interface WaterBillDao {
    @Query("SELECT * FROM water_bills")
    fun observeAll(): Flow<List<WaterBill>>

    @Query("SELECT * FROM water_bills WHERE id = :billId LIMIT 1")
    suspend fun getById(billId: String): WaterBill?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(bill: WaterBill)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(bills: List<WaterBill>)

    @Query("DELETE FROM water_bills WHERE id = :billId")
    suspend fun deleteById(billId: String)
}
