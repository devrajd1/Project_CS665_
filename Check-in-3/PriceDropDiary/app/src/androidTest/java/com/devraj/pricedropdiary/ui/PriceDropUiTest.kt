package com.devraj.pricedropdiary.ui

import android.Manifest
import android.os.Build
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.rule.GrantPermissionRule
import com.devraj.pricedropdiary.MainActivity
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.TestRule
import org.junit.runner.RunWith

/**
 * End-to-end UI tests that mirror the Check-in 3 test cases (TC-xx) used in the demo video.
 * The orchestrator clears app data before each test, so the app starts with the seeded
 * Check-in 1/2 data every time. Run with: ./gradlew connectedAndroidTest
 */
@RunWith(AndroidJUnit4::class)
class PriceDropUiTest {

    private val permissionRule: TestRule =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            GrantPermissionRule.grant(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            GrantPermissionRule.grant()
        }

    private val composeRule = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val rules: RuleChain = RuleChain.outerRule(permissionRule).around(composeRule)

    private fun count(tag: String): Int =
        composeRule.onAllNodes(hasTestTag(tag)).fetchSemanticsNodes().size

    private fun waitForTag(tag: String) = composeRule.waitUntil(5_000) { count(tag) > 0 }

    // TC-01 seeded data visible on launch
    @Test fun tc01_seededProductsShown() {
        waitForTag("product-Running Shoes")
        composeRule.onNodeWithTag("product-Noise-Cancelling Headphones").assertIsDisplayed()
        composeRule.onNodeWithTag("product-Espresso Grinder").assertIsDisplayed()
    }

    // TC-02 category filter
    @Test fun tc02_filterByElectronics() {
        waitForTag("filter-Electronics")
        composeRule.onNodeWithTag("filter-Electronics").performClick()
        composeRule.waitUntil(5_000) { count("product-Running Shoes") == 0 }
        composeRule.onNodeWithTag("product-Noise-Cancelling Headphones").assertIsDisplayed()
    }

    // TC-07a empty product name is caught before the database
    @Test fun tc07_emptyProductName_showsError() {
        composeRule.onNodeWithTag("add-product").performClick()
        composeRule.onNodeWithTag("save-product").performClick()
        composeRule.onNodeWithTag("product-name-error").assertTextContains("Product name is required")
    }

    // TC-07b invalid target price
    @Test fun tc07_badTargetPrice_showsError() {
        composeRule.onNodeWithTag("add-product").performClick()
        composeRule.onNodeWithTag("product-name").performTextInput("Air Fryer")
        composeRule.onNodeWithTag("product-target").performTextInput("12.345")
        composeRule.onNodeWithTag("save-product").performClick()
        composeRule.onNodeWithTag("product-target-error").assertTextContains("at most 2 decimals", substring = true)
    }

    // TC-08 valid product is saved and listed
    @Test fun tc08_addValidProduct_appearsInList() {
        composeRule.onNodeWithTag("add-product").performClick()
        composeRule.onNodeWithTag("product-name").performTextInput("Air Fryer")
        composeRule.onNodeWithTag("product-target").performTextInput("79.99")
        composeRule.onNodeWithTag("save-product").performClick()
        waitForTag("product-Air Fryer")
        composeRule.onNodeWithTag("product-Air Fryer").assertIsDisplayed()
    }

    // TC-09 log-price validation: missing store, bad price, impossible date
    @Test fun tc09_logPrice_invalidInputs_showErrors() {
        waitForTag("product-Running Shoes")
        composeRule.onNodeWithTag("product-Running Shoes").performClick()
        composeRule.onNodeWithTag("log-price").performClick()

        composeRule.onNodeWithTag("log-price-value").performTextInput("abc")
        composeRule.onNodeWithTag("log-date").performTextClearance()
        composeRule.onNodeWithTag("log-date").performTextInput("2026-02-30")
        composeRule.onNodeWithTag("save-price").performClick()

        composeRule.onNodeWithTag("log-store-error").assertTextContains("Choose a store")
        composeRule.onNodeWithTag("log-price-value-error").assertTextContains("at most 2 decimals", substring = true)
        composeRule.onNodeWithTag("log-date-error").assertTextContains("not a real calendar date", substring = true)
    }

    // TC-10 duplicate product/store/date is explained, not silently replaced
    @Test fun tc10_duplicateSameDay_showsMessage() {
        waitForTag("product-Running Shoes")
        composeRule.onNodeWithTag("product-Running Shoes").performClick()
        composeRule.onNodeWithTag("log-price").performClick()

        composeRule.onNodeWithTag("log-store").performClick()
        composeRule.onNodeWithTag("log-store-option-Target").performClick()
        composeRule.onNodeWithTag("log-price-value").performTextInput("85.00")
        composeRule.onNodeWithTag("log-date").performTextClearance()
        composeRule.onNodeWithTag("log-date").performTextInput("2026-10-02")
        composeRule.onNodeWithTag("save-price").performClick()

        composeRule.waitUntil(5_000) {
            composeRule.onAllNodes(hasText("already logged", substring = true))
                .fetchSemanticsNodes().isNotEmpty()
        }
    }

    // TC-05 buy-now signals screen shows the two Check-in deals
    @Test fun tc05_buySignalsScreen() {
        waitForTag("nav-signals")
        composeRule.onNodeWithTag("nav-signals").performClick()
        waitForTag("buy-Running Shoes-Target")
        composeRule.onNodeWithTag("buy-Noise-Cancelling Headphones-Amazon").assertIsDisplayed()
    }
}
