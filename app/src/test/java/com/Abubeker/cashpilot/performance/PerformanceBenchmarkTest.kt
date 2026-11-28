package com.Abubeker.cashpilot.performance

import androidx.room.Room
import com.Abubeker.cashpilot.data.AppDatabase
import com.Abubeker.cashpilot.data.Customer
import com.Abubeker.cashpilot.data.Product
import com.Abubeker.cashpilot.data.Supplier
import com.Abubeker.cashpilot.data.Transaction
import com.Abubeker.cashpilot.data.TransactionType
import com.Abubeker.cashpilot.ui.BusinessAnalytics
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File
import java.time.Instant
import java.util.Locale
import kotlin.math.roundToInt

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class PerformanceBenchmarkTest {
    private val dayMillis = 24L * 60 * 60 * 1000
    private val now = 1_700_000_000_000L

    @Test
    fun measureAnalyticsAndDatabaseWorkloads() = runBlocking {
        val database = Room.inMemoryDatabaseBuilder(
            RuntimeEnvironment.getApplication(),
            AppDatabase::class.java
        ).allowMainThreadQueries().build()
        val dao = database.businessDao()

        val transactions = List(2_000) { index ->
            Transaction(
                amount = (index % 100 + 1).toDouble(),
                type = if (index % 5 == 0) TransactionType.EXPENSE else TransactionType.CASH_SALE,
                date = now - (index % 28) * dayMillis,
                isCredit = index % 17 == 0
            )
        }
        val customers = List(50) { Customer(name = "Customer $it", totalDebt = it * 10.0) }
        val suppliers = List(20) { Supplier(name = "Supplier $it", totalOwed = it * 20.0) }
        val products = List(100) { Product(name = "Product $it", stock = it % 30, lowStockThreshold = 5) }

        val insightMetric = measure(
            name = "analytics.insights",
            description = "Build all business insights from 2000 transactions, 50 customers, 20 suppliers and 100 products",
            operationsPerIteration = 1,
            warmups = 3,
            iterations = 40
        ) {
            BusinessAnalytics.insights(transactions, customers, suppliers, products, 50_000.0, 30_000.0, now)
        }

        val healthMetric = measure(
            name = "analytics.healthScore",
            description = "Calculate the business health score for 50 customers, 20 suppliers and 100 products",
            operationsPerIteration = 1,
            warmups = 5,
            iterations = 100
        ) {
            BusinessAnalytics.healthScore(50_000.0, 30_000.0, customers, suppliers, products)
        }

        repeat(20) { dao.insertCustomer(Customer(name = "Debt Customer $it")) }
        val debtCustomerIds = dao.getAllCustomers().first().map { it.id }

        val insertMetric = measure(
            name = "database.insertTransactions",
            description = "Insert 500 ledger transactions into an in-memory Room database per iteration",
            operationsPerIteration = 500,
            warmups = 1,
            iterations = 5
        ) {
            repeat(500) { index ->
                dao.insertTransaction(
                    Transaction(amount = index + 1.0, type = TransactionType.CASH_SALE, date = now - index)
                )
            }
        }

        val debtMetric = measure(
            name = "database.debtUpdates",
            description = "Apply 500 customer debt balance updates per iteration",
            operationsPerIteration = 500,
            warmups = 1,
            iterations = 5
        ) {
            repeat(500) { index -> dao.updateCustomerDebt(debtCustomerIds[index % debtCustomerIds.size], 1.0) }
        }

        val readMetric = measure(
            name = "database.readAggregates",
            description = "Read ordered transactions plus income and expense aggregates per iteration",
            operationsPerIteration = 1,
            warmups = 3,
            iterations = 30
        ) {
            dao.getAllTransactions().first()
            dao.getTotalIncome().first()
            dao.getTotalExpense().first()
        }

        val storedTransactions = dao.getAllTransactions().first().size
        val metrics = listOf(insightMetric, healthMetric, insertMetric, debtMetric, readMetric)
        writeReport(metrics)
        database.close()

        assertTrue(storedTransactions >= 500)
        assertTrue(metrics.all { it.avgMs.isFinite() && it.avgMs >= 0.0 })
    }

    private suspend fun measure(
        name: String,
        description: String,
        operationsPerIteration: Int,
        warmups: Int,
        iterations: Int,
        block: suspend () -> Unit
    ): Metric {
        repeat(warmups) { block() }
        val durations = mutableListOf<Double>()
        repeat(iterations) {
            val start = System.nanoTime()
            block()
            durations.add((System.nanoTime() - start) / 1_000_000.0)
        }
        val totalMs = durations.sum()
        val sorted = durations.sorted()
        val p95 = sorted[minOf(sorted.lastIndex, (sorted.size * 0.95).roundToInt())]
        return Metric(
            name = name,
            description = description,
            iterations = iterations,
            operationsPerIteration = operationsPerIteration,
            totalMs = totalMs,
            avgMs = totalMs / iterations,
            p95Ms = p95,
            opsPerSecond = (operationsPerIteration.toDouble() * iterations) / (totalMs / 1_000.0)
        )
    }

    private fun writeReport(metrics: List<Metric>) {
        val reportDir = System.getProperty("cashpilot.performance.reportDir") ?: "build/reports/performance"
        val reportFile = File(reportDir, "performance.json")
        reportFile.parentFile.mkdirs()
        reportFile.writeText(buildString {
            appendLine("{")
            appendLine("  \"generatedAt\": \"${Instant.now()}\",")
            appendLine("  \"environment\": {")
            appendLine("    \"os\": \"${System.getProperty("os.name")}\",")
            appendLine("    \"java\": \"${System.getProperty("java.version")}\",")
            appendLine("    \"maxMemoryMb\": ${Runtime.getRuntime().maxMemory() / (1024 * 1024)}")
            appendLine("  },")
            appendLine("  \"metrics\": [")
            metrics.forEachIndexed { index, metric ->
                appendLine("    {")
                appendLine("      \"name\": \"${metric.name}\",")
                appendLine("      \"description\": \"${metric.description}\",")
                appendLine("      \"iterations\": ${metric.iterations},")
                appendLine("      \"operationsPerIteration\": ${metric.operationsPerIteration},")
                appendLine("      \"totalMs\": ${format(metric.totalMs)},")
                appendLine("      \"avgMs\": ${format(metric.avgMs)},")
                appendLine("      \"p95Ms\": ${format(metric.p95Ms)},")
                appendLine("      \"opsPerSecond\": ${format(metric.opsPerSecond)}")
                appendLine("    }${if (index < metrics.lastIndex) "," else ""}")
            }
            appendLine("  ]")
            appendLine("}")
        })
    }

    private fun format(value: Double): String = String.format(Locale.US, "%.4f", value)

    private data class Metric(
        val name: String,
        val description: String,
        val iterations: Int,
        val operationsPerIteration: Int,
        val totalMs: Double,
        val avgMs: Double,
        val p95Ms: Double,
        val opsPerSecond: Double
    )
}
