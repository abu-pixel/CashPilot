package com.Abubeker.cashpilot.ui

import com.Abubeker.cashpilot.data.Customer
import com.Abubeker.cashpilot.data.Product
import com.Abubeker.cashpilot.data.Supplier
import com.Abubeker.cashpilot.data.Transaction
import com.Abubeker.cashpilot.data.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BusinessAnalyticsTest {
    @Test
    fun healthScore_rewardsProfitLowDebtAndHealthyStock() {
        val score = BusinessAnalytics.healthScore(
            income = 1000.0,
            expense = 400.0,
            customers = listOf(Customer(name = "Ada", totalDebt = 50.0)),
            suppliers = emptyList(),
            products = listOf(Product(name = "Rice", stock = 50))
        )

        assertEquals(0.95f, score, 0.0001f)
    }

    @Test
    fun healthScore_penalizesLossesDebtAndLowStock() {
        val score = BusinessAnalytics.healthScore(
            income = 100.0,
            expense = 200.0,
            customers = listOf(Customer(name = "Ada", totalDebt = 100.0)),
            suppliers = emptyList(),
            products = List(3) { Product(name = "Item $it", stock = 1) }
        )

        assertEquals(0.19f, score, 0.0001f)
    }

    @Test
    fun healthScore_staysWithinBounds() {
        val lowest = BusinessAnalytics.healthScore(
            income = 0.0,
            expense = 1000.0,
            customers = listOf(Customer(name = "Ada", totalDebt = 1000.0)),
            suppliers = emptyList(),
            products = List(50) { Product(name = "Item $it", stock = 0) }
        )
        val highest = BusinessAnalytics.healthScore(1000.0, 0.0, emptyList(), emptyList(), emptyList())

        assertEquals(0.1f, lowest, 0.0001f)
        assertEquals(0.95f, highest, 0.0001f)
    }

    @Test
    fun insights_warnWhenExpensesExceedThreeQuartersOfIncome() {
        val insights = BusinessAnalytics.insights(
            transactions = emptyList(),
            customers = emptyList(),
            suppliers = emptyList(),
            products = emptyList(),
            income = 1000.0,
            expense = 800.0,
            now = NOW
        )

        assertTrue(insights.any { it.title == "Spending Alert" && it.type == InsightType.WARNING })
        assertTrue(insights.first { it.title == "Spending Alert" }.description.contains("80%"))
    }

    @Test
    fun insights_surfaceDebtOpportunityAndLowStockWarning() {
        val insights = BusinessAnalytics.insights(
            transactions = emptyList(),
            customers = listOf(Customer(name = "Ada", totalDebt = 2000.0)),
            suppliers = listOf(Supplier(name = "Supplier", totalOwed = 100.0)),
            products = listOf(
                Product(name = "Rice", stock = 2),
                Product(name = "Beans", stock = 30)
            ),
            income = 1000.0,
            expense = 100.0,
            now = NOW
        )

        assertTrue(insights.any { it.title == "Cash Opportunity" && it.type == InsightType.INFO })
        assertTrue(insights.any { it.title == "Stock Warning" && it.description.startsWith("1 items are low") })
    }

    @Test
    fun insights_detectWeeklySalesGrowth() {
        val day = 24L * 60 * 60 * 1000
        val transactions = listOf(
            Transaction(amount = 200.0, type = TransactionType.CASH_SALE, date = NOW - day / 2),
            Transaction(amount = 100.0, type = TransactionType.DIGITAL_PAYMENT, date = NOW - 10 * day)
        )

        val insights = BusinessAnalytics.insights(
            transactions = transactions,
            customers = emptyList(),
            suppliers = emptyList(),
            products = emptyList(),
            income = 300.0,
            expense = 0.0,
            now = NOW
        )

        val growth = insights.single { it.title == "Growth Detected" }
        assertEquals(InsightType.SUCCESS, growth.type)
        assertTrue(growth.description.contains("100%"))
    }

    @Test
    fun insights_areEmptyForHealthyBusiness() {
        val insights = BusinessAnalytics.insights(
            transactions = emptyList(),
            customers = emptyList(),
            suppliers = emptyList(),
            products = emptyList(),
            income = 1000.0,
            expense = 100.0,
            now = NOW
        )

        assertFalse(insights.any { it.type == InsightType.WARNING })
        assertTrue(insights.isEmpty())
    }

    private companion object {
        const val NOW = 1_700_000_000_000L
    }
}
