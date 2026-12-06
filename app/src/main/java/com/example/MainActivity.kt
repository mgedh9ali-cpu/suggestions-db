package com.example

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Box
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.IconButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.core.view.WindowCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.automation.FloatingTriggerOverlayService
import com.example.automation.RoutinesTileService
import kotlinx.coroutines.launch
import com.example.data.local.AutomationRule
import com.example.data.templates.StarterTemplatesProvider
import com.example.ui.components.VpnFlowAdaptiveScaffold
import com.example.ui.components.buildTopLevelDestinations
import com.example.ui.i18n.ArabicStrings
import com.example.ui.i18n.EnglishStrings
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.screens.AiStudioScreen
import com.example.ui.screens.AnalyticsDashboardScreen
import com.example.ui.screens.BatteryDoctorScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.DeviceMaintenanceScreen
import com.example.ui.screens.PermissionsDoctorScreen
import com.example.ui.screens.RuleEditorScreen
import com.example.ui.screens.TemplatesAndLogsScreen
import com.example.ui.theme.VpnFlowTheme
import com.example.ui.viewmodel.AiStudioViewModel
import com.example.ui.viewmodel.DashboardViewModel
import com.example.ui.viewmodel.DeviceMaintenanceViewModel
import dagger.hilt.android.AndroidEntryPoint

object VpnFlowRoutes {
    const val HOME = "home"
    const val AI_STUDIO = "ai_studio"
    const val DOCTOR = "doctor"
    const val MAINTENANCE = "maintenance"
    const val BATTERY_DOCTOR = "battery_doctor"
    const val ANALYTICS = "analytics"
    const val HUB = "hub"
    const val RULE_EDITOR = "rule_editor?ruleId={ruleId}&templateId={templateId}"
    fun ruleEditor(ruleId: Long = -1L) = "rule_editor?ruleId=$ruleId"
    fun templateEditor(templateId: String) = "rule_editor?templateId=${Uri.encode(templateId)}"
}

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    private data class RouteRequest(val route: String)
    private var routeRequest by mutableStateOf<RouteRequest?>(null)
    private var routeRequestVersion by androidx.compose.runtime.mutableIntStateOf(0)

    private fun acceptShortcut(intent: Intent) {
        val route = when {
            intent.action == RoutinesTileService.ACTION_OPEN_ROUTINES -> VpnFlowRoutes.HOME
            intent.action == Intent.ACTION_VIEW && intent.data?.scheme == "vpnflow" &&
                intent.data?.authority == "ai" -> VpnFlowRoutes.AI_STUDIO
            else -> return
        }
        routeRequest = RouteRequest(route)
        routeRequestVersion++
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        acceptShortcut(intent)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        enableEdgeToEdge()
        // Protect sensitive VPN & automation controls against tapjacking overlays
        window.decorView.filterTouchesWhenObscured = true

        if (savedInstanceState == null) acceptShortcut(intent)

        setContent {
            val dashboardVm: DashboardViewModel = hiltViewModel()
            val aiVm: AiStudioViewModel = hiltViewModel()
            val prefs by dashboardVm.preferences.collectAsStateWithLifecycle()

            val baseStrings = if (prefs.isArabic) ArabicStrings else EnglishStrings
            val strings = if (aiVm.isGeminiConfigured) baseStrings else baseStrings.copy(
                aiStudioTitle = if (prefs.isArabic) "إنشاء اختصار من نص" else "Create a shortcut from text",
                navAiStudio = if (prefs.isArabic) "من نص" else "From text",
                aiCreateShort = if (prefs.isArabic) "إنشاء من نص" else "Create from text"
            )
            val layoutDir = if (prefs.isArabic) LayoutDirection.Rtl else LayoutDirection.Ltr
            val darkTheme = prefs.darkThemeOverride ?: androidx.compose.foundation.isSystemInDarkTheme()
            SideEffect {
                WindowCompat.getInsetsController(window, window.decorView).apply {
                    isAppearanceLightStatusBars = !darkTheme
                    isAppearanceLightNavigationBars = !darkTheme
                }
            }

            CompositionLocalProvider(
                LocalAppStrings provides strings,
                LocalLayoutDirection provides layoutDir
            ) {
                VpnFlowTheme(darkTheme = darkTheme) {
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = MaterialTheme.colorScheme.background
                    ) {
                        VpnFlowAppShell(
                            dashboardVm = dashboardVm,
                            aiVm = aiVm,
                            requestedRoute = routeRequest?.route,
                            routeRequestVersion = routeRequestVersion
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
    requestedRoute: String?,
    routeRequestVersion: Int
) {
    val strings = LocalAppStrings.current
    val context = LocalContext.current
    val navController = rememberNavController()
    val snackbars = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val unsupportedSettings = if (strings.isArabic) "تعذّر فتح هذا الإعداد على الجهاز." else "This system setting could not be opened."
    fun showMessage(message: String, offerPermissions: Boolean = false) {
        scope.launch {
            snackbars.currentSnackbarData?.dismiss()
            val result = snackbars.showSnackbar(message, actionLabel = strings.navDoctor.takeIf { offerPermissions })
            if (result == SnackbarResult.ActionPerformed) navController.navigate(VpnFlowRoutes.DOCTOR) {
                launchSingleTop = true
            }
        }
    }
    DisposableEffect(lifecycle, dashboardVm, aiVm) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                FloatingTriggerOverlayService.hide(context)
                dashboardVm.refreshDeviceHealth()
                dashboardVm.retryBackgroundMonitor()
            } else if (event == Lifecycle.Event.ON_STOP) {
                dashboardVm.stopRecordingOnBackground()
                aiVm.stopMicrophone()
            }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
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
    val homeVoiceState by dashboardVm.homeVoiceState.collectAsStateWithLifecycle()

    LaunchedEffect(currentRoute, rules.isNotEmpty()) {
        if (currentRoute == VpnFlowRoutes.RULE_EDITOR || currentRoute == VpnFlowRoutes.AI_STUDIO ||
            (currentRoute == VpnFlowRoutes.HOME && rules.isNotEmpty())) {
            dashboardVm.ensureInstalledApps()
        }
    }

    val runningRuleId by dashboardVm.runningRuleId.collectAsStateWithLifecycle()
    val restorableRuleId by dashboardVm.restorableRuleId.collectAsStateWithLifecycle()
    var appearanceMenu by remember { mutableStateOf(false) }

    LaunchedEffect(routeRequestVersion) {
        if (requestedRoute == VpnFlowRoutes.HOME) navController.popBackStack(VpnFlowRoutes.HOME, false)
        else if (requestedRoute != null) navController.navigate(requestedRoute) { launchSingleTop = true }
    }

    val isTopLevelRoute = currentRoute == VpnFlowRoutes.HOME ||
        currentRoute == VpnFlowRoutes.HUB ||
        currentRoute == VpnFlowRoutes.AI_STUDIO

    val topLevelDestinations = remember(strings) { buildTopLevelDestinations(strings) }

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
            if (currentRoute == VpnFlowRoutes.MAINTENANCE || currentRoute == VpnFlowRoutes.DOCTOR) {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                    title = {
                        Text(if (currentRoute == VpnFlowRoutes.DOCTOR) strings.doctorTitle
                            else if (strings.isArabic) "فحص وصيانة" else "Device maintenance")
                    },
                    navigationIcon = {
                        IconButton(onClick = { navController.popBackStack() }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = strings.back)
                        }
                    }
                )
            } else if (isTopLevelRoute) {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                    title = {
                        Text(
                            text = when (currentRoute) {
                                VpnFlowRoutes.HUB -> strings.hubTitle
                                VpnFlowRoutes.AI_STUDIO -> strings.aiStudioTitle
                                else -> strings.appTitle
                            },
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    actions = {
                        Box {
                            IconButton(onClick = { appearanceMenu = true }) {
                                Icon(Icons.Outlined.Settings, contentDescription = if (strings.isArabic) "المظهر واللغة" else "Appearance and language")
                            }
                            DropdownMenu(expanded = appearanceMenu, onDismissRequest = { appearanceMenu = false }) {
                                DropdownMenuItem(
                                    text = { Text(if (strings.isArabic) "فحص وصيانة" else "Device maintenance") },
                                    onClick = {
                                        appearanceMenu = false
                                        navController.navigate(VpnFlowRoutes.MAINTENANCE) { launchSingleTop = true }
                                    }
                                )
                                listOf(
                                    null to if (strings.isArabic) "مظهر النظام" else "System theme",
                                    false to if (strings.isArabic) "مظهر فاتح" else "Light theme",
                                    true to if (strings.isArabic) "مظهر داكن" else "Dark theme"
                                ).forEach { (dark, label) ->
                                    DropdownMenuItem(
                                        text = { Text(if (prefs.darkThemeOverride == dark) "✓  $label" else label) },
                                        onClick = {
                                            appearanceMenu = false
                                            dashboardVm.setDarkThemeOverride(dark)
                                        }
                                    )
                                }
                                DropdownMenuItem(
                                    text = { Text(strings.languageToggleLabel) },
                                    modifier = Modifier.testTag("language_toggle_button"),
                                    leadingIcon = { Icon(Icons.Default.Translate, contentDescription = null) },
                                    onClick = {
                                        appearanceMenu = false
                                        dashboardVm.toggleLanguage()
                                    }
                                )
                            }
                        }
                    }
                )
            }
        },
        snackbarHost = { SnackbarHost(snackbars) }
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
                                runningRuleId = runningRuleId,
                                restorableRuleId = restorableRuleId,
                                voiceState = homeVoiceState,
                                resolveAppLabel = dashboardVm::resolveAppLabel,
                                onToggleMaster = dashboardVm::toggleMasterAutomation,
                                onToggleRule = dashboardVm::toggleRuleEnabled,
                                onEditRule = { id -> navController.navigate(VpnFlowRoutes.ruleEditor(id)) },
                                onDeleteRule = dashboardVm::deleteRule,
                                onBulkDeleteRules = dashboardVm::deleteRulesByIds,
                                onTestRule = { rule, state ->
                                    dashboardVm.testRuleExecution(rule, state, ::showMessage)
                                },
                                onPinShortcut = { rule ->
                                    val accepted = dashboardVm.pinShortcut(rule)
                                    val message = if (accepted) {
                                        if (strings.isArabic) "تم إرسال طلب التثبيت للشاشة الرئيسية." else "Pin request sent to the home screen."
                                    } else {
                                        if (strings.isArabic) "تعذّر تثبيت الاختصار من تطبيق الشاشة الرئيسية." else "The launcher could not pin this shortcut."
                                    }
                                    showMessage(message)
                                },
                                onCreateRule = { navController.navigate(VpnFlowRoutes.ruleEditor()) },
                                onOpenMaintenance = { navController.navigate(VpnFlowRoutes.MAINTENANCE) },
                                onOpenBatteryDoctor = { navController.navigate(VpnFlowRoutes.BATTERY_DOCTOR) },
                                onOpenAnalytics = { navController.navigate(VpnFlowRoutes.ANALYTICS) },
                                onOpenTemplatesAndLogs = { navController.navigate(VpnFlowRoutes.HUB) },
                                onTriggerPanicMode = { clearLogs ->
                                    dashboardVm.activatePanicMode(clearLogs, prefs.isArabic)
                                },
                                showVoiceCommand = aiVm.isGeminiConfigured,
                                onStartVoiceCommand = dashboardVm::startHomeVoiceCommand,
                                onStopVoiceCommand = {
                                    dashboardVm.stopAndExecuteHomeVoiceCommand(
                                        isArabic = prefs.isArabic,
                                        onAccessibilityNeeded = {
                                            val message = if (strings.isArabic) "راجع أذونات الروتين." else "Review the routine permissions."
                                            showMessage(message, true)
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
                                onUseTemplate = { template ->
                                    if (template.isNotificationTemplate) {
                                        template.buildNotificationRule()?.let { draft ->
                                            dashboardVm.saveNotificationRule(
                                                draft.copy(ruleName = if (prefs.isArabic) template.titleAr else template.titleEn)
                                            )
                                        }
                                    } else {
                                        navController.navigate(VpnFlowRoutes.templateEditor(template.id))
                                    }
                                },
                                onImportJson = { raw, password, onDone ->
                                    dashboardVm.importWorkflowJson(raw, password, onDone)
                                },
                                onSaveNotificationRule = dashboardVm::saveNotificationRule,
                                onToggleNotificationRule = dashboardVm::toggleNotificationRule,
                                onDeleteNotificationRule = dashboardVm::deleteNotificationRule,
                                onClearLogs = dashboardVm::clearExecutionLogs,
                                onFixPermission = { reason ->
                                    if (!dashboardVm.fixPermission(reason)) showMessage(unsupportedSettings)
                                }
                            )
                        }

                        composable(VpnFlowRoutes.AI_STUDIO) {
                            AiStudioScreen(
                                viewModel = aiVm,
                                installedApps = installedApps,
                                isLoadingApps = isLoadingApps,
                                onOpenManualEditor = { navController.navigate(VpnFlowRoutes.ruleEditor()) },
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
                                onOpenMaintenance = { navController.navigate(VpnFlowRoutes.MAINTENANCE) },
                                onOpenBatteryDoctor = { navController.navigate(VpnFlowRoutes.BATTERY_DOCTOR) }
                            )
                        }

                        composable(VpnFlowRoutes.MAINTENANCE) {
                            val maintenanceVm: DeviceMaintenanceViewModel = hiltViewModel()
                            val state by maintenanceVm.state.collectAsStateWithLifecycle()
                            DeviceMaintenanceScreen(state, maintenanceVm::scan, maintenanceVm::clean)
                        }

                        composable(VpnFlowRoutes.BATTERY_DOCTOR) {
                            val batteryTelemetry by dashboardVm.batteryTelemetry.collectAsStateWithLifecycle()
                            LaunchedEffect(Unit) { dashboardVm.refreshBatteryTelemetry() }
                            val telemetry = batteryTelemetry
                            if (telemetry == null) {
                                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    CircularProgressIndicator()
                                }
                                return@composable
                            }
                            BatteryDoctorScreen(
                                telemetry = telemetry,
                                onRefresh = dashboardVm::refreshBatteryTelemetry,
                                onExecuteAction = { action ->
                                    if (!dashboardVm.executeBatteryAction(action)) showMessage(unsupportedSettings)
                                },
                                onBack = { navController.popBackStack() }
                            )
                        }

                        composable(VpnFlowRoutes.ANALYTICS) {
                            val analyticsSummary by dashboardVm.analyticsSummary.collectAsStateWithLifecycle()
                            val batteryTelemetry by dashboardVm.batteryTelemetry.collectAsStateWithLifecycle()
                            LaunchedEffect(Unit) { dashboardVm.refreshBatteryTelemetry() }
                            val telemetry = batteryTelemetry
                            if (telemetry == null) {
                                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    CircularProgressIndicator()
                                }
                                return@composable
                            }
                            AnalyticsDashboardScreen(
                                summary = analyticsSummary,
                                batteryTelemetry = telemetry,
                                onTriggerPanicMode = {
                                    dashboardVm.activatePanicMode(clearSensitiveLogs = false, isArabic = prefs.isArabic)
                                    Toast.makeText(context, strings.panicModeActivatedToast, Toast.LENGTH_SHORT).show()
                                },
                                onBack = { navController.popBackStack() }
                            )
                        }

                        composable(
                            route = VpnFlowRoutes.RULE_EDITOR,
                            arguments = listOf(
                                navArgument("ruleId") {
                                    type = NavType.LongType
                                    defaultValue = -1L
                                },
                                navArgument("templateId") {
                                    type = NavType.StringType
                                    defaultValue = ""
                                }
                            )
                        ) { entry ->
                            val ruleId = entry.arguments?.getLong("ruleId") ?: -1L
                            val templateId = entry.arguments?.getString("templateId").orEmpty()
                            val template = remember(templateId) {
                                StarterTemplatesProvider.getTemplates().firstOrNull { it.id == templateId }
                            }
                            var templateDraft by remember(entry) { mutableStateOf<AutomationRule?>(null) }
                            LaunchedEffect(template, isLoadingApps) {
                                if (template != null && !isLoadingApps && templateDraft == null) {
                                    templateDraft = StarterTemplatesProvider.buildEditableDraft(template, installedApps, prefs.isArabic)
                                }
                            }
                            var loadedRule by remember(ruleId) { mutableStateOf<AutomationRule?>(null) }
                            var isSaving by remember(ruleId) { mutableStateOf(false) }
                            var isLoadingRule by remember(ruleId) { mutableStateOf(ruleId > 0L) }
                            LaunchedEffect(ruleId) {
                                if (ruleId > 0L) {
                                    loadedRule = dashboardVm.getRuleById(ruleId)
                                    if (loadedRule == null) {
                                        navController.popBackStack()
                                        showMessage(if (strings.isArabic) "هذا الروتين لم يعد موجودًا." else "This routine no longer exists.")
                                    } else isLoadingRule = false
                                }
                            }

                            if (isLoadingRule || (template != null && templateDraft == null)) {
                                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    CircularProgressIndicator()
                                }
                                return@composable
                            }
                            RuleEditorScreen(
                                existingRule = loadedRule ?: templateDraft,
                                installedApps = installedApps,
                                isLoadingApps = isLoadingApps,
                                isSaving = isSaving,
                                onSave = { rule ->
                                    if (!isSaving) {
                                        isSaving = true
                                        dashboardVm.saveRule(rule) { saved ->
                                            isSaving = false
                                            if (saved) {
                                                if (navController.currentBackStackEntry == entry) navController.popBackStack()
                                                showMessage(if (strings.isArabic) "تم حفظ الروتين." else "Routine saved.")
                                            } else {
                                                showMessage(if (strings.isArabic) "تعذّر حفظ الروتين. حاول مجددًا." else "The routine could not be saved. Try again.")
                                            }
                                        }
                                    }
                                },
                                onBack = { navController.popBackStack() }
                            )
                        }
        }
    }
}
