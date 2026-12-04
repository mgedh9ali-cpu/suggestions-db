package com.example

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.ui.components.AdaptiveNavRailBreakpoint
import com.example.ui.components.VpnFlowAdaptiveScaffold
import com.example.ui.components.buildTopLevelDestinations
import com.example.ui.i18n.AppStrings
import com.example.ui.i18n.ArabicStrings
import com.example.ui.i18n.EnglishStrings
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.VpnFlowTheme
import com.example.ui.screens.RuleEditorScreen
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class NavigationShellComposeTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun compactWidth_usesBottomNavigationBar_andSwitchesTabs() {
        assertTrue(390.dp < AdaptiveNavRailBreakpoint)

        composeRule.setContent {
            TestAdaptiveShellHarness(
                width = 390.dp,
                strings = ArabicStrings,
                layoutDirection = LayoutDirection.Rtl,
                darkTheme = false
            )
        }

        composeRule.onNodeWithTag("vpnflow_bottom_nav_bar").assertIsDisplayed()
        composeRule.onNodeWithTag("vpnflow_nav_rail").assertDoesNotExist()

        composeRule.onNodeWithTag("nav_home")
            .assertIsDisplayed()
            .assertIsSelected()
            .assertHasClickAction()
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)

        composeRule.onNodeWithTag("nav_ai")
            .assertIsDisplayed()
            .assertIsNotSelected()
            .assertHasClickAction()
            .performClick()

        composeRule.onNodeWithTag("nav_ai").assertIsSelected()
        composeRule.onNodeWithTag("nav_home").assertIsNotSelected()

        composeRule.onNodeWithTag("nav_doctor")
            .assertIsDisplayed()
            .performClick()

        composeRule.onNodeWithTag("nav_doctor").assertIsSelected()
    }

    @Test
    fun expandedWidth_usesNavigationRail_andSwitchesTabs() {
        assertTrue(720.dp >= AdaptiveNavRailBreakpoint)

        composeRule.setContent {
            TestAdaptiveShellHarness(
                width = 720.dp,
                strings = EnglishStrings,
                layoutDirection = LayoutDirection.Ltr,
                darkTheme = true
            )
        }

        composeRule.onNodeWithTag("vpnflow_nav_rail").assertIsDisplayed()
        composeRule.onNodeWithTag("vpnflow_bottom_nav_bar").assertDoesNotExist()

        composeRule.onNodeWithTag("nav_home")
            .assertIsDisplayed()
            .assertIsSelected()
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)

        composeRule.onNodeWithTag("nav_ai")
            .assertIsDisplayed()
            .performClick()

        composeRule.onNodeWithTag("nav_ai").assertIsSelected()

        composeRule.onNodeWithTag("nav_doctor")
            .assertIsDisplayed()
            .performClick()

        composeRule.onNodeWithTag("nav_doctor").assertIsSelected()
    }

    @Test
    fun nonTopLevelRoute_hidesNavigationChrome() {
        composeRule.setContent {
            TestAdaptiveShellHarness(
                width = 390.dp,
                initialRoute = VpnFlowRoutes.RULE_EDITOR,
                isTopLevelRoute = false
            )
        }

        composeRule.onNodeWithTag("vpnflow_bottom_nav_bar").assertDoesNotExist()
        composeRule.onNodeWithTag("vpnflow_nav_rail").assertDoesNotExist()
    }

    @Test
    fun arabicRtl_rendersLocalizedLabelsAndAccessibilitySemantics() {
        composeRule.setContent {
            TestAdaptiveShellHarness(
                width = 400.dp,
                strings = ArabicStrings,
                layoutDirection = LayoutDirection.Rtl,
                darkTheme = false
            )
        }

        composeRule.onNodeWithText(ArabicStrings.navDashboard).assertIsDisplayed()
        composeRule.onNodeWithText(ArabicStrings.navAiStudio).assertIsDisplayed()
        composeRule.onNodeWithText(ArabicStrings.navDoctor).assertIsDisplayed()

        composeRule.onNodeWithTag("nav_home")
            .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Selected))
            .assertHasClickAction()
    }

    @Test
    fun englishLtr_darkTheme_rendersBadgeWhenDoctorAttentionNeeded() {
        composeRule.setContent {
            TestAdaptiveShellHarness(
                width = 400.dp,
                strings = EnglishStrings,
                layoutDirection = LayoutDirection.Ltr,
                darkTheme = true,
                needsDoctorAttention = true
            )
        }

        composeRule.onNodeWithText(EnglishStrings.navDashboard).assertIsDisplayed()
        composeRule.onNodeWithText(EnglishStrings.navAiStudio).assertIsDisplayed()
        composeRule.onNodeWithText(EnglishStrings.navDoctor).assertIsDisplayed()
        composeRule.onNodeWithTag("nav_doctor_badge", useUnmergedTree = true)
            .assertIsDisplayed()
    }

    @Test
    fun lightTheme_hidesDoctorBadgeWhenHealthy() {
        composeRule.setContent {
            TestAdaptiveShellHarness(
                width = 700.dp,
                strings = ArabicStrings,
                layoutDirection = LayoutDirection.Rtl,
                darkTheme = false,
                needsDoctorAttention = false
            )
        }

        composeRule.onNodeWithTag("vpnflow_nav_rail").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_doctor_badge", useUnmergedTree = true)
            .assertDoesNotExist()
    }

    @Test
    fun editorSaveIsVisibleAndReportsMissingNameWithoutScrolling() {
        var saveCalled = false
        composeRule.setContent {
            CompositionLocalProvider(LocalAppStrings provides ArabicStrings) {
                VpnFlowTheme(darkTheme = false) {
                    RuleEditorScreen(
                        existingRule = null,
                        installedApps = emptyList(),
                        onSave = { saveCalled = true },
                        onBack = {}
                    )
                }
            }
        }

        composeRule.onNodeWithTag("save_rule_button").assertIsDisplayed().performClick()
        composeRule.onNodeWithText("اكتب اسم الروتين.").assertIsDisplayed()
        composeRule.runOnIdle { assertTrue(!saveCalled) }
    }

    @Composable
    private fun TestAdaptiveShellHarness(
        width: Dp,
        strings: AppStrings = ArabicStrings,
        layoutDirection: LayoutDirection = LayoutDirection.Rtl,
        darkTheme: Boolean = false,
        needsDoctorAttention: Boolean = false,
        initialRoute: String = VpnFlowRoutes.HOME,
        isTopLevelRoute: Boolean = true
    ) {
        var currentRoute by remember { mutableStateOf(initialRoute) }
        val destinations = remember(strings, needsDoctorAttention) {
            buildTopLevelDestinations(
                strings = strings,
                needsDoctorAttention = needsDoctorAttention
            )
        }

        CompositionLocalProvider(
            LocalAppStrings provides strings,
            LocalLayoutDirection provides layoutDirection
        ) {
            VpnFlowTheme(darkTheme = darkTheme) {
                Box(
                    modifier = Modifier
                        .width(width)
                        .height(800.dp)
                ) {
                    VpnFlowAdaptiveScaffold(
                        currentRoute = currentRoute,
                        isTopLevelRoute = isTopLevelRoute,
                        destinations = destinations,
                        onSelectDestination = { currentRoute = it }
                    ) {
                        Text(
                            text = currentRoute,
                            modifier = Modifier
                        )
                    }
                }
            }
        }
    }
}
