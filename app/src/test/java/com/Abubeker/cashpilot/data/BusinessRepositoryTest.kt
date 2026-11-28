package com.Abubeker.cashpilot.data

import androidx.room.Room
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class BusinessRepositoryTest {
    private lateinit var database: AppDatabase
    private lateinit var repository: BusinessRepository

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder(
            RuntimeEnvironment.getApplication(),
            AppDatabase::class.java
        ).allowMainThreadQueries().build()
        repository = BusinessRepository(database.businessDao())
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun creditSale_increasesCustomerDebt() = runBlocking {
        repository.addCustomer(Customer(name = "Ada"))
        val customerId = database.businessDao().getAllCustomers().first().single().id

        repository.addTransaction(
            Transaction(amount = 250.0, type = TransactionType.CASH_SALE, customerId = customerId, isCredit = true)
        )

        assertEquals(250.0, database.businessDao().getAllCustomers().first().single().totalDebt, 0.0)
    }

    @Test
    fun creditPurchase_increasesSupplierDebt() = runBlocking {
        repository.addSupplier(Supplier(name = "Bekas"))
        val supplierId = database.businessDao().getAllSuppliers().first().single().id

        repository.addTransaction(
            Transaction(amount = 400.0, type = TransactionType.STOCK_PURCHASE, supplierId = supplierId, isCredit = true)
        )

        assertEquals(400.0, database.businessDao().getAllSuppliers().first().single().totalOwed, 0.0)
    }

    @Test
    fun debtPayments_reduceOutstandingBalances() = runBlocking {
        repository.addCustomer(Customer(name = "Ada", totalDebt = 200.0))
        repository.addSupplier(Supplier(name = "Bekas", totalOwed = 300.0))
        val dao = database.businessDao()
        val customerId = dao.getAllCustomers().first().single().id
        val supplierId = dao.getAllSuppliers().first().single().id

        repository.addTransaction(
            Transaction(amount = 50.0, type = TransactionType.CUSTOMER_DEBT_PAYMENT, customerId = customerId)
        )
        repository.addTransaction(
            Transaction(amount = 100.0, type = TransactionType.SUPPLIER_DEBT_PAYMENT, supplierId = supplierId)
        )

        assertEquals(150.0, dao.getAllCustomers().first().single().totalDebt, 0.0)
        assertEquals(200.0, dao.getAllSuppliers().first().single().totalOwed, 0.0)
    }

    @Test
    fun totals_excludeCreditSalesIncludeAllIncomeAndExpenseTypes() = runBlocking {
        repository.addTransaction(Transaction(amount = 100.0, type = TransactionType.CASH_SALE))
        repository.addTransaction(Transaction(amount = 50.0, type = TransactionType.OPENING_CASH))
        repository.addTransaction(Transaction(amount = 40.0, type = TransactionType.RENT))
        repository.addTransaction(Transaction(amount = 25.0, type = TransactionType.TRANSPORT))
        repository.addTransaction(Transaction(amount = 500.0, type = TransactionType.CASH_SALE, isCredit = true))
        repository.addTransaction(Transaction(amount = 300.0, type = TransactionType.EXPENSE, isCredit = true))

        assertEquals(150.0, repository.totalIncome.first() ?: 0.0, 0.0)
        assertEquals(65.0, repository.totalExpense.first() ?: 0.0, 0.0)
    }

    @Test
    fun transactions_areReturnedNewestFirst() = runBlocking {
        repository.addTransaction(Transaction(amount = 10.0, type = TransactionType.CASH_SALE, date = 100L))
        repository.addTransaction(Transaction(amount = 20.0, type = TransactionType.EXPENSE, date = 300L))
        repository.addTransaction(Transaction(amount = 30.0, type = TransactionType.CASH_SALE, date = 200L))

        val amounts = repository.allTransactions.first().map { it.amount }

        assertEquals(listOf(20.0, 30.0, 10.0), amounts)
    }

    @Test
    fun productsAndProfile_arePersisted() = runBlocking {
        repository.addProduct(Product(name = "Rice", stock = 5, lowStockThreshold = 10, price = 120.0))
        repository.updateBusinessProfile(
            BusinessProfile(id = 1, shopName = "Ada Mart", ownerName = "Ada", currency = "ETB")
        )

        val product = repository.allProducts.first().single()
        val profile = repository.businessProfile.first()

        assertEquals("Rice", product.name)
        assertEquals(5, product.stock)
        assertEquals("Ada Mart", profile?.shopName)
        assertEquals("ETB", profile?.currency)

        repository.updateProduct(product.copy(stock = 20))
        assertEquals(20, repository.allProducts.first().single().stock)
        assertTrue(product.stock <= product.lowStockThreshold)
    }
}
