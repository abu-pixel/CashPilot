package com.Abubeker.cashpilot.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.Abubeker.cashpilot.data.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.util.*

data class BusinessInsight(
    val title: String,
    val description: String,
    val type: InsightType
)

enum class InsightType { WARNING, INFO, SUCCESS, TIP }

class BusinessViewModel(application: Application) : AndroidViewModel(application) {
    private val repository: BusinessRepository

    val allTransactions: StateFlow<List<Transaction>>
    val allCustomers: StateFlow<List<Customer>>
    val allSuppliers: StateFlow<List<Supplier>>
    val allProducts: StateFlow<List<Product>>
    val businessProfile: StateFlow<BusinessProfile?>
    val totalIncome: StateFlow<Double>
    val totalExpense: StateFlow<Double>

    init {
        val database = AppDatabase.getDatabase(application)
        repository = BusinessRepository(database.businessDao())

        allTransactions = repository.allTransactions
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
        allCustomers = repository.allCustomers
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
        allSuppliers = repository.allSuppliers
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
        allProducts = repository.allProducts
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
        businessProfile = repository.businessProfile
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)
        
        totalIncome = repository.totalIncome
            .map { it ?: 0.0 }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0.0)

        totalExpense = repository.totalExpense
            .map { it ?: 0.0 }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0.0)
    }

    // High-end Business Health Score (0.0 to 1.0)
    val healthScore: StateFlow<Float> = combine(totalIncome, totalExpense, allCustomers, allSuppliers, allProducts) { inc, exp, cust, supp, prod ->
        BusinessAnalytics.healthScore(inc, exp, cust, supp, prod)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0.6f)

    // Using explicit combination to avoid inference issues with many flows
    val insights: StateFlow<List<BusinessInsight>> = combine(
        listOf(allTransactions, allCustomers, allSuppliers, allProducts, totalIncome, totalExpense)
    ) { args ->
        @Suppress("UNCHECKED_CAST") val transactions = args[0] as List<Transaction>
        @Suppress("UNCHECKED_CAST") val customers = args[1] as List<Customer>
        @Suppress("UNCHECKED_CAST") val suppliers = args[2] as List<Supplier>
        @Suppress("UNCHECKED_CAST") val products = args[3] as List<Product>
        val income = args[4] as Double
        val expense = args[5] as Double

        BusinessAnalytics.insights(transactions, customers, suppliers, products, income, expense)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Pro-Level Transaction & Stock Automation
    fun addTransaction(amount: Double, type: TransactionType, note: String = "", customerId: Long? = null, supplierId: Long? = null, isCredit: Boolean = false, productId: Long? = null) {
        viewModelScope.launch {
            repository.addTransaction(
                Transaction(
                    amount = amount, type = type, note = note, 
                    customerId = customerId, supplierId = supplierId, 
                    productId = productId, isCredit = isCredit
                )
            )
            // Automatic inventory adjustment for sales
            if (productId != null) {
                allProducts.value.find { it.id == productId }?.let { prod ->
                    when (type) {
                        TransactionType.CASH_SALE, TransactionType.DIGITAL_PAYMENT -> {
                            updateProduct(prod.copy(stock = (prod.stock - 1).coerceAtLeast(0)))
                        }
                        TransactionType.STOCK_PURCHASE -> {
                            updateProduct(prod.copy(stock = prod.stock + 1))
                        }
                        else -> {}
                    }
                }
            }
        }
    }

    fun deleteTransaction(transaction: Transaction) {
        viewModelScope.launch {
            val database = AppDatabase.getDatabase(getApplication())
            val dao = database.businessDao()
            // Reverse account balance logic
            if (transaction.isCredit) {
                transaction.customerId?.let { dao.updateCustomerDebt(it, -transaction.amount) }
                transaction.supplierId?.let { dao.updateSupplierOwed(it, -transaction.amount) }
            } else if (transaction.type == TransactionType.CUSTOMER_DEBT_PAYMENT) {
                transaction.customerId?.let { dao.updateCustomerDebt(it, transaction.amount) }
            } else if (transaction.type == TransactionType.SUPPLIER_DEBT_PAYMENT) {
                transaction.supplierId?.let { dao.updateSupplierOwed(it, transaction.amount) }
            }
            
            repository.deleteTransaction(transaction)
            
            // Pro-Level Automation: Reverse stock impact
            transaction.productId?.let { pid ->
                allProducts.value.find { it.id == pid }?.let { prod ->
                    when (transaction.type) {
                        TransactionType.CASH_SALE, TransactionType.DIGITAL_PAYMENT -> {
                            updateProduct(prod.copy(stock = prod.stock + 1))
                        }
                        TransactionType.STOCK_PURCHASE -> {
                            updateProduct(prod.copy(stock = (prod.stock - 1).coerceAtLeast(0)))
                        }
                        else -> {}
                    }
                }
            }
        }
    }

    // Entity Management
    fun addCustomer(name: String, phone: String = "") = viewModelScope.launch { repository.addCustomer(Customer(name = name, phone = phone)) }
    fun deleteCustomer(customer: Customer) = viewModelScope.launch { repository.deleteCustomer(customer) }
    
    fun addSupplier(name: String, phone: String = "", paymentDate: Long? = null) = viewModelScope.launch { 
        repository.addSupplier(Supplier(name = name, phone = phone, nextPaymentDate = paymentDate)) 
    }
    fun deleteSupplier(supplier: Supplier) = viewModelScope.launch { repository.deleteSupplier(supplier) }
    
    fun addProduct(name: String, stock: Int, threshold: Int, price: Double) = viewModelScope.launch { 
        repository.addProduct(Product(name = name, stock = stock, lowStockThreshold = threshold, price = price)) 
    }
    fun updateProduct(product: Product) = viewModelScope.launch { repository.updateProduct(product) }
    fun deleteProduct(product: Product) = viewModelScope.launch { repository.deleteProduct(product) }

    fun updateBusinessProfile(shopName: String, ownerName: String, currency: String) = viewModelScope.launch {
        repository.updateBusinessProfile(BusinessProfile(shopName = shopName, ownerName = ownerName, currency = currency))
    }
}
