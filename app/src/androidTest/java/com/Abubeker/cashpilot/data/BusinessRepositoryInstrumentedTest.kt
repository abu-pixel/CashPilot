package com.Abubeker.cashpilot.data

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class BusinessRepositoryInstrumentedTest {
    private lateinit var database: AppDatabase
    private lateinit var repository: BusinessRepository

    @Before
    fun setUp() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = BusinessRepository(database.businessDao())
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun creditSaleAndDebtPayment_keepCustomerBalanceConsistent() = runBlocking {
        repository.addCustomer(Customer(name = "Ada", totalDebt = 100.0))
        val customerId = database.businessDao().getAllCustomers().first().single().id

        repository.addTransaction(
            Transaction(amount = 200.0, type = TransactionType.CASH_SALE, customerId = customerId, isCredit = true)
        )
        assertEquals(300.0, database.businessDao().getAllCustomers().first().single().totalDebt, 0.0)

        repository.addTransaction(
            Transaction(amount = 75.0, type = TransactionType.CUSTOMER_DEBT_PAYMENT, customerId = customerId)
        )
        assertEquals(225.0, database.businessDao().getAllCustomers().first().single().totalDebt, 0.0)
    }

    @Test
    fun incomeAndExpenseTotals_areComputedByTheDatabase() = runBlocking {
        repository.addTransaction(Transaction(amount = 120.0, type = TransactionType.DIGITAL_PAYMENT))
        repository.addTransaction(Transaction(amount = 30.0, type = TransactionType.UTILITIES))
        repository.addTransaction(Transaction(amount = 999.0, type = TransactionType.CASH_SALE, isCredit = true))

        assertEquals(120.0, repository.totalIncome.first() ?: 0.0, 0.0)
        assertEquals(30.0, repository.totalExpense.first() ?: 0.0, 0.0)
    }

    @Test
    fun typeConverter_roundTripsEveryTransactionType() {
        TransactionType.entries.forEach { type ->
            val converters = Converters()
            assertEquals(type, converters.toTransactionType(converters.fromTransactionType(type)))
        }
    }
}
