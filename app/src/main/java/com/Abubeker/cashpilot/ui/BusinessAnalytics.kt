package com.Abubeker.cashpilot.ui

import com.Abubeker.cashpilot.data.Customer
import com.Abubeker.cashpilot.data.Product
import com.Abubeker.cashpilot.data.Supplier
import com.Abubeker.cashpilot.data.Transaction
import com.Abubeker.cashpilot.data.TransactionType

object BusinessAnalytics {
    private const val DAY_MILLIS = 24L * 60 * 60 * 1000

    fun healthScore(
        income: Double,
        expense: Double,
        customers: List<Customer>,
        suppliers: List<Supplier>,
        products: List<Product>
    ): Float {
        var score = 0.6f

        if (income > expense && income > 0) score += 0.2f
        else if (expense > income) score -= 0.2f

        val totalDebt = customers.sumOf { it.totalDebt }
        val totalOwed = suppliers.sumOf { it.totalOwed }
        val debtRatio = if (income > 0) totalDebt / income else if (totalDebt > 0) 1.0 else 0.0

        if (debtRatio < 0.2) score += 0.15f
        else if (debtRatio > 0.5) score -= 0.15f

        val lowStock = products.count { it.stock <= it.lowStockThreshold }
        if (lowStock > 0) score -= (lowStock * 0.02f)

        return score.coerceIn(0.1f, 1.0f)
    }

    fun insights(
        transactions: List<Transaction>,
        customers: List<Customer>,
        suppliers: List<Supplier>,
        products: List<Product>,
        income: Double,
        expense: Double,
        now: Long = System.currentTimeMillis()
    ): List<BusinessInsight> {
        val list = mutableListOf<BusinessInsight>()
        val totalDebt = customers.sumOf { it.totalDebt }
        val totalOwed = suppliers.sumOf { it.totalOwed }

        if (income > 0.0 && expense > income * 0.75) {
            list.add(
                BusinessInsight(
                    "Spending Alert",
                    "Expenses are ${(expense / income * 100).toInt()}% of your income. Check non-essential costs.",
                    InsightType.WARNING
                )
            )
        }

        if (transactions.size > 15) {
            val fourWeeksAgo = now - (28 * DAY_MILLIS)
            val monthTx = transactions.filter { it.date > fourWeeksAgo }
            val avgWeeklyExp = monthTx.filter { it.type.name.contains("EXPENSE") || it.type == TransactionType.STOCK_PURCHASE }.sumOf { it.amount } / 4.0
            val thisWeekExp = transactions.filter { it.date > now - (7 * DAY_MILLIS) && (it.type.name.contains("EXPENSE") || it.type == TransactionType.STOCK_PURCHASE) }.sumOf { it.amount }

            if (thisWeekExp > avgWeeklyExp * 1.22 && avgWeeklyExp > 0) {
                list.add(BusinessInsight("Efficiency Alert", "Expenses are 22% higher than your normal weekly average.", InsightType.WARNING))
            }
        }

        if (totalDebt > totalOwed && totalDebt > 1000.0) {
            list.add(BusinessInsight("Cash Opportunity", "You have ${totalDebt.toInt()} ETB in customer debt. Collecting half would pay all your supplier bills.", InsightType.INFO))
        }

        val lowStockItems = products.filter { it.stock <= it.lowStockThreshold }
        if (lowStockItems.isNotEmpty()) {
            list.add(BusinessInsight("Stock Warning", "${lowStockItems.size} items are low. Replenish now to prevent lost sales.", InsightType.WARNING))
        }

        val thisWeekSales = transactions.filter { it.date > now - (7 * DAY_MILLIS) && (it.type == TransactionType.CASH_SALE || it.type == TransactionType.DIGITAL_PAYMENT) }.sumOf { it.amount }
        val lastWeekSales = transactions.filter { it.date in (now - (14 * DAY_MILLIS)) until (now - (7 * DAY_MILLIS)) && (it.type == TransactionType.CASH_SALE || it.type == TransactionType.DIGITAL_PAYMENT) }.sumOf { it.amount }
        if (thisWeekSales > lastWeekSales && lastWeekSales > 0.0) {
            val growth = ((thisWeekSales - lastWeekSales) / lastWeekSales * 100).toInt()
            list.add(BusinessInsight("Growth Detected", "Sales increased by $growth% compared to last week. Keep it up!", InsightType.SUCCESS))
        }

        return list.toList()
    }
}
