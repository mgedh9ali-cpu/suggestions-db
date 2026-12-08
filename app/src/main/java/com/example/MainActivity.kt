package com.example

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.ai.configureAppCheck
import com.example.data.local.AutomationRule
import com.example.ui.components.VpnFlowAdaptiveScaffold
import com.example.ui.components.buildTopLevelDestinations
import com.example.ui.i18n.ArabicStrings
import com.example.ui.i18n.EnglishStrings
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.screens.AiStudioScreen
import com.example.ui.screens.AnalyticsDashboardScreen
import com.example.ui.screens.BatteryDoctorScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.PermissionsDoctorScreen
import com.example.ui.screens.RuleEditorScreen
import com.example.ui.screens.TemplatesAndLogsScreen
import com.example.ui.theme.VpnFlowTheme
import com.example.ui.viewmodel.AiStudioViewModel
import com.example.ui.viewmodel.DashboardViewModel
import dagger.hilt.android.AndroidEntryPoint

object VpnFlowRoutes {
    const val HOME = "home"
    const val AI_STUDIO = "ai_studio"
    const val DOCTOR = "doctor"
    const val BATTERY_DOCTOR = "battery_doctor"
    const val ANALYTICS = "analytics"
    const val HUB = "hub"
    const val ROUTINES = "routines"
    const val CARE = "care"
    const val ROUTINE_EDITOR = "routine_editor?routineId={routineId}"
    fun routineEditor(routineId: String? = null) =
        if (routineId == null) "routine_editor" else "routine_editor?routineId=$routineId"
    const val RULE_EDITOR = "rule_editor?ruleId={ruleId}"
    fun ruleEditor(ruleId: Long = -1L) = "rule_editor?ruleId=$ruleId"
}

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure App Check with launch intent before any UI or Firebase operations
        configureAppCheck(this, intent)

        enableEdgeToEdge()
        // Protect sensitive VPN & automation controls against tapjacking overlays
        window.decorView.filterTouchesWhenObscured = true

        val initialDeepLinkAi = intent?.data?.host == "ai"

        setContent {
            val dashboardVm: DashboardViewModel = hiltViewModel()
            val aiVm: AiStudioViewModel = hiltViewModel()
            val prefs by dashboardVm.preferences.collectAsStateWithLifecycle()

            val strings = if (prefs.isArabic) ArabicStrings else EnglishStrings
            val layoutDir = if (prefs.isArabic) LayoutDirection.Rtl else LayoutDirection.Ltr

            CompositionLocalProvider(
                LocalAppStrings provides strings,
                LocalLayoutDirection provides layoutDir
            ) {
                VpnFlowTheme(
                    darkTheme = prefs.darkThemeOverride ?: androidx.compose.foundation.isSystemInDarkTheme()
                ) {
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = MaterialTheme.colorScheme.background
                    ) {
                        VpnFlowAppShell(
                            dashboardVm = dashboardVm,
                            aiVm = aiVm,
                            openAiOnLaunch = initialDeepLinkAi
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun VpnFlowAppShell(
    dashboardVm: DashboardViewModel,
    aiVm: AiStudioViewModel,
    openAiOnLaunch: Boolean
) {
    val strings = LocalAppStrings.current
    val context = LocalContext.current
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: VpnFlowRoutes.HOME

    val rules by dashboardVm.rules.collectAsStateWithLifecycle()
    val isLoadingRules by dashboardVm.isLoadingRules.collectAsStateWithLifecycle()
    val executionLogs by dashboardVm.executionLogs.collectAsStateWithLifecycle()
    val notificationRules by dashboardVm.notificationRules.collectAsStateWithLifecycle()
    val prefs by dashboardVm.preferences.collectAsStateWithLifecycle()
    val engineStatus by dashboardVm.engineStatus.collectAsStateWithLifecycle()
    val installedApps by dashboardVm.installedApps.collectAsStateWithLifecycle()
    val isLoadingApps by dashboardVm.isLoadingApps.collectAsStateWithLifecycle()
    val deviceHealth by dashboardVm.deviceHealth.collectAsStateWithLifecycle()
    val batteryTelemetry by dashboardVm.batteryTelemetry.collectAsStateWithLifecycle()
    val analyticsSummary by dashboardVm.analyticsSummary.collectAsStateWithLifecycle()
    val homeVoiceState by dashboardVm.homeVoiceState.collectAsStateWithLifecycle()

    LaunchedEffect(openAiOnLaunch) {
        if (openAiOnLaunch) {
            navController.navigate(VpnFlowRoutes.AI_STUDIO) {
                launchSingleTop = true
            }
        }
    }

    val careText = remember(strings.isArabic) { com.example.ui.i18n.CareText(strings.isArabic) }
    val isTopLevelRoute = currentRoute == VpnFlowRoutes.HOME ||
        currentRoute == VpnFlowRoutes.ROUTINES ||
        currentRoute == VpnFlowRoutes.CARE ||
        currentRoute == VpnFlowRoutes.AI_STUDIO ||
        currentRoute == VpnFlowRoutes.DOCTOR

    val needsDoctorAttention = !deviceHealth.isAccessibilityEnabled ||
        !deviceHealth.isIgnoringBatteryOptimization
    val topLevelDestinations = remember(strings, needsDoctorAttention, careText) {
        buildTopLevelDestinations(
            strings = strings,
            needsDoctorAttention = needsDoctorAttention,
            care = careText
        )
    }

    VpnFlowAdaptiveScaffold(
        currentRoute = currentRoute,
        isTopLevelRoute = isTopLevelRoute,
        destinations = topLevelDestinations,
        onSelectDestination = { targetRoute ->
            navController.navigate(targetRoute) {
                popUpTo(VpnFlowRoutes.HOME) { saveState = true }
                launchSingleTop = true
                restoreState = true
            }
        },
        topBar = {
            if (isTopLevelRoute) {
                TopAppBar(
                    title = {
                        Text(
                            text = when (currentRoute) {
                                VpnFlowRoutes.AI_STUDIO -> strings.aiStudioTitle
                                VpnFlowRoutes.DOCTOR -> strings.doctorTitle
                                VpnFlowRoutes.ROUTINES -> careText.routinesTitle
                                VpnFlowRoutes.CARE -> careText.careTitle
                                else -> strings.appTitle
                            },
                            fontWeight = FontWeight.Bold
                        )
                    },
                    actions = {
                        TextButton(
                            onClick = dashboardVm::toggleLanguage,
                            modifier = Modifier.testTag("language_toggle_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Translate,
                                contentDescription = strings.languageToggleLabel
                            )
                            Text(
                                text = " ${strings.languageToggleLabel}",
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }
                )
            }
        },
        floatingActionButton = {
            if (currentRoute == VpnFlowRoutes.HOME) {
                FloatingActionButton(
                    onClick = { navController.navigate(VpnFlowRoutes.ruleEditor()) },
                    modifier = Modifier.testTag("fab_new_rule")
                ) {
                    Icon(Icons.Default.Add, contentDescription = strings.newRuleButton)
                }
            }
        }
    ) {
        NavHost(
            navController = navController,
            startDestination = VpnFlowRoutes.HOME
        ) {
                        composable(VpnFlowRoutes.HOME) {
                            HomeScreen(
                                rules = rules,
                                isLoadingRules = isLoadingRules,
                                masterEnabled = prefs.masterAutomationEnabled,
                                lastActionSummary = prefs.lastActionSummary,
                                engineStatus = engineStatus,
                                deviceHealth = deviceHealth,
                                batteryTelemetry = batteryTelemetry,
                                analyticsSummary = analyticsSummary,
                                voiceState = homeVoiceState,
                                resolveAppLabel = dashboardVm::resolveAppLabel,
                                onToggleMaster = dashboardVm::toggleMasterAutomation,
                                onToggleRule = dashboardVm::toggleRuleEnabled,
                                onEditRule = { id -> navController.navigate(VpnFlowRoutes.ruleEditor(id)) },
                                onDeleteRule = dashboardVm::deleteRule,
                                onBulkDeleteRules = dashboardVm::deleteRulesByIds,
                                onTestRule = { rule, state ->
                                    dashboardVm.testRuleExecution(rule, state) {
                                        Toast.makeText(
                                            context,
                                            strings.accessibilityInactive,
                                            Toast.LENGTH_SHORT
                                        ).show()
                                        navController.navigate(VpnFlowRoutes.DOCTOR)
                                    }
                                },
                                onPinShortcut = { rule ->
                                    dashboardVm.pinShortcut(rule, prefs.isArabic)
                                },
                                onCreateRule = { navController.navigate(VpnFlowRoutes.ruleEditor()) },
                                onOpenAiCreator = { navController.navigate(VpnFlowRoutes.AI_STUDIO) },
                                onOpenDoctor = { navController.navigate(VpnFlowRoutes.DOCTOR) },
                                onOpenBatteryDoctor = { navController.navigate(VpnFlowRoutes.BATTERY_DOCTOR) },
                                onOpenAnalytics = { navController.navigate(VpnFlowRoutes.ANALYTICS) },
                                onOpenTemplatesAndLogs = { navController.navigate(VpnFlowRoutes.HUB) },
                                onTriggerPanicMode = { clearLogs ->
                                    dashboardVm.activatePanicMode(clearLogs, prefs.isArabic)
                                },
                                onStartVoiceCommand = dashboardVm::startHomeVoiceCommand,
                                onStopVoiceCommand = {
                                    dashboardVm.stopAndExecuteHomeVoiceCommand(
                                        isArabic = prefs.isArabic,
                                        onAccessibilityNeeded = {
                                            Toast.makeText(
                                                context,
                                                strings.voiceCommandAccessibilityNeeded,
                                                Toast.LENGTH_SHORT
                                            ).show()
                                            navController.navigate(VpnFlowRoutes.DOCTOR)
                                        }
                                    )
                                },
                                onCancelVoiceCommand = dashboardVm::cancelHomeVoiceCommand,
                                onDismissVoiceState = dashboardVm::dismissHomeVoiceState
                            )
                        }

                        composable(VpnFlowRoutes.HUB) {
                            TemplatesAndLogsScreen(
                                executionLogs = executionLogs,
                                notificationRules = notificationRules,
                                onInstallTemplate = { tpl ->
                                    dashboardVm.installStarterTemplate(tpl, prefs.isArabic)
                                },
                                onImportJson = { raw, password, onDone ->
                                    dashboardVm.importWorkflowJson(raw, password, onDone)
                                },
                                onSaveNotificationRule = dashboardVm::saveNotificationRule,
                                onToggleNotificationRule = dashboardVm::toggleNotificationRule,
                                onDeleteNotificationRule = dashboardVm::deleteNotificationRule,
                                onClearLogs = dashboardVm::clearExecutionLogs,
                                onFixPermission = { reason ->
                                    dashboardVm.fixPermission(reason)
                                },
                                onBack = { navController.popBackStack() }
                            )
                        }

                        composable(VpnFlowRoutes.AI_STUDIO) {
                            AiStudioScreen(
                                viewModel = aiVm,
                                installedApps = installedApps,
                                onRuleSaved = {
                                    navController.navigate(VpnFlowRoutes.HOME) {
                                        popUpTo(VpnFlowRoutes.HOME) { inclusive = false }
                                        launchSingleTop = true
                                    }
                                }
                            )
                        }

                        composable(VpnFlowRoutes.DOCTOR) {
                            PermissionsDoctorScreen(
                                deviceHealth = deviceHealth,
                                oemManager = dashboardVm.oemManager,
                                onRefresh = dashboardVm::refreshDeviceHealth,
                                onOpenBatteryDoctor = { navController.navigate(VpnFlowRoutes.BATTERY_DOCTOR) }
                            )
                        }

                        composable(VpnFlowRoutes.BATTERY_DOCTOR) {
                            BatteryDoctorScreen(
                                telemetry = batteryTelemetry,
                                onRefresh = dashboardVm::refreshBatteryTelemetry,
                                onExecuteAction = { action ->
                                    dashboardVm.executeBatteryAction(action)
                                },
                                onBack = { navController.popBackStack() }
                            )
                        }

                        composable(VpnFlowRoutes.ANALYTICS) {
                            AnalyticsDashboardScreen(
                                summary = analyticsSummary,
                                batteryTelemetry = batteryTelemetry,
                                onTriggerPanicMode = {
                                    dashboardVm.activatePanicMode(clearSensitiveLogs = false, isArabic = prefs.isArabic)
                                    Toast.makeText(context, strings.panicModeActivatedToast, Toast.LENGTH_SHORT).show()
                                },
                                onBack = { navController.popBackStack() }
                            )
                        }

                        composable(VpnFlowRoutes.ROUTINES) {
                            com.example.ui.screens.RoutinesScreen(
                                onOpenEditor = { id -> navController.navigate(VpnFlowRoutes.routineEditor(id)) }
                            )
                        }

                        composable(VpnFlowRoutes.CARE) {
                            com.example.ui.screens.CareScreen(
                                onOpenBatteryDoctor = { navController.navigate(VpnFlowRoutes.BATTERY_DOCTOR) }
                            )
                        }

                        composable(
                            route = VpnFlowRoutes.ROUTINE_EDITOR,
                            arguments = listOf(
                                navArgument("routineId") {
                                    type = NavType.StringType
                                    nullable = true
                                    defaultValue = null
                                }
                            )
                        ) { entry ->
                            com.example.ui.screens.RoutineEditorScreen(
                                routineId = entry.arguments?.getString("routineId"),
                                onBack = { navController.popBackStack() }
                            )
                        }

                        composable(
                            route = VpnFlowRoutes.RULE_EDITOR,
                            arguments = listOf(
                                navArgument("ruleId") {
                                    type = NavType.LongType
                                    defaultValue = -1L
                                }
                            )
                        ) { entry ->
                            val ruleId = entry.arguments?.getLong("ruleId") ?: -1L
                            var loadedRule by remember(ruleId) { mutableStateOf<AutomationRule?>(null) }
                            LaunchedEffect(ruleId) {
                                loadedRule = if (ruleId > 0L) dashboardVm.getRuleById(ruleId) else null
                            }

                            RuleEditorScreen(
                                existingRule = loadedRule,
                                installedApps = installedApps,
                                isLoadingApps = isLoadingApps,
                                onSave = { rule ->
                                    dashboardVm.saveRule(rule) {
                                        navController.popBackStack()
                                    }
                                },
                                onBack = { navController.popBackStack() }
                            )
                        }
        }
    }
}
