package com.Abubeker.cashpilot.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.Abubeker.cashpilot.MainActivity
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AppNavigationTest {
    @get:Rule
    val composeTestRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun bottomNavigation_listsEveryPrimaryDestination() {
        listOf("Home", "People", "Suppliers", "Stock", "Ledger", "Insights").forEach { label ->
            composeTestRule.onNodeWithText(label).assertIsDisplayed()
        }
    }

    @Test
    fun navigation_toInventoryOpensProductManagement() {
        composeTestRule.onNodeWithText("Stock").performClick()

        composeTestRule.onNodeWithText("Add Product").assertIsDisplayed()
    }

    @Test
    fun navigation_toCustomersOpensCustomerManagement() {
        composeTestRule.onNodeWithText("People").performClick()

        composeTestRule.onNodeWithText("Add Customer").assertIsDisplayed()
    }

    @Test
    fun navigation_toReportsOpensBusinessPerformance() {
        composeTestRule.onNodeWithText("Insights").performClick()

        composeTestRule.onNodeWithText("Business Performance").assertIsDisplayed()
    }
}
