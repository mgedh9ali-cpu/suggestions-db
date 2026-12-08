package com.example.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.HealthAndSafety
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.HealthAndSafety
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.VpnFlowRoutes
import com.example.ui.i18n.AppStrings
import com.example.ui.i18n.CareText
import com.example.ui.util.rememberVpnHaptics

val AdaptiveNavRailBreakpoint = 680.dp

data class TopLevelDestination(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String,
    val showAttentionBadge: Boolean = false
)

fun buildTopLevelDestinations(
    strings: AppStrings,
    needsDoctorAttention: Boolean
): List<TopLevelDestination> = buildTopLevelDestinations(strings, needsDoctorAttention, CareText(strings.isArabic))

fun buildTopLevelDestinations(
    strings: AppStrings,
    needsDoctorAttention: Boolean,
    care: CareText
): List<TopLevelDestination> = listOf(
    TopLevelDestination(
        route = VpnFlowRoutes.HOME,
        label = strings.navDashboard,
        selectedIcon = Icons.Filled.Shield,
        unselectedIcon = Icons.Outlined.Shield,
        testTag = "nav_home"
    ),
    TopLevelDestination(
        route = VpnFlowRoutes.ROUTINES,
        label = care.navRoutines,
        selectedIcon = Icons.Filled.Bolt,
        unselectedIcon = Icons.Outlined.Bolt,
        testTag = "nav_routines"
    ),
    TopLevelDestination(
        route = VpnFlowRoutes.CARE,
        label = care.navCare,
        selectedIcon = Icons.Filled.CleaningServices,
        unselectedIcon = Icons.Outlined.CleaningServices,
        testTag = "nav_care"
    ),
    TopLevelDestination(
        route = VpnFlowRoutes.AI_STUDIO,
        label = strings.navAiStudio,
        selectedIcon = Icons.Filled.AutoAwesome,
        unselectedIcon = Icons.Outlined.AutoAwesome,
        testTag = "nav_ai"
    ),
    TopLevelDestination(
        route = VpnFlowRoutes.DOCTOR,
        label = strings.navDoctor,
        selectedIcon = Icons.Filled.HealthAndSafety,
        unselectedIcon = Icons.Outlined.HealthAndSafety,
        testTag = "nav_doctor",
        showAttentionBadge = needsDoctorAttention
    )
)

@Composable
fun VpnFlowAdaptiveScaffold(
    currentRoute: String,
    isTopLevelRoute: Boolean,
    destinations: List<TopLevelDestination>,
    onSelectDestination: (String) -> Unit,
    modifier: Modifier = Modifier,
    topBar: @Composable () -> Unit = {},
    floatingActionButton: @Composable () -> Unit = {},
    content: @Composable BoxScope.() -> Unit
) {
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val useRail = maxWidth >= AdaptiveNavRailBreakpoint

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            topBar = topBar,
            floatingActionButton = floatingActionButton,
            bottomBar = {
                if (isTopLevelRoute && !useRail) {
                    VpnFlowBottomNavigationBar(
                        destinations = destinations,
                        currentRoute = currentRoute,
                        onSelectDestination = onSelectDestination
                    )
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (isTopLevelRoute && useRail) {
                    VpnFlowNavigationRail(
                        destinations = destinations,
                        currentRoute = currentRoute,
                        onSelectDestination = onSelectDestination
                    )
                }

                Box(
                    modifier = Modifier.weight(1f),
                    content = content
                )
            }
        }
    }
}

@Composable
fun VpnFlowBottomNavigationBar(
    destinations: List<TopLevelDestination>,
    currentRoute: String,
    onSelectDestination: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptics = rememberVpnHaptics()

    NavigationBar(
        windowInsets = WindowInsets.navigationBars,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        modifier = modifier.testTag("vpnflow_bottom_nav_bar")
    ) {
        destinations.forEach { dest ->
            val selected = currentRoute == dest.route
            NavigationBarItem(
                selected = selected,
                onClick = {
                    if (!selected) {
                        haptics.tick()
                        onSelectDestination(dest.route)
                    }
                },
                icon = {
                    ExpressiveNavIcon(
                        destination = dest,
                        selected = selected
                    )
                },
                label = {
                    Text(
                        text = dest.label,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                modifier = Modifier.testTag(dest.testTag)
            )
        }
    }
}

@Composable
fun VpnFlowNavigationRail(
    destinations: List<TopLevelDestination>,
    currentRoute: String,
    onSelectDestination: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptics = rememberVpnHaptics()

    NavigationRail(
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = modifier
            .navigationBarsPadding()
            .testTag("vpnflow_nav_rail")
    ) {
        Spacer(Modifier.weight(0.15f))
        destinations.forEach { dest ->
            val selected = currentRoute == dest.route
            NavigationRailItem(
                selected = selected,
                onClick = {
                    if (!selected) {
                        haptics.tick()
                        onSelectDestination(dest.route)
                    }
                },
                icon = {
                    ExpressiveNavIcon(
                        destination = dest,
                        selected = selected
                    )
                },
                label = {
                    Text(
                        text = dest.label,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                modifier = Modifier.testTag(dest.testTag)
            )
        }
        Spacer(Modifier.weight(1f))
    }
}

@Composable
private fun ExpressiveNavIcon(
    destination: TopLevelDestination,
    selected: Boolean
) {
    val scale by animateFloatAsState(
        targetValue = if (selected) 1.08f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "nav_icon_scale_${destination.route}"
    )

    val iconVector = if (selected) destination.selectedIcon else destination.unselectedIcon
    val iconModifier = Modifier.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }

    if (destination.showAttentionBadge) {
        BadgedBox(
            badge = {
                Badge(
                    containerColor = MaterialTheme.colorScheme.error,
                    modifier = Modifier
                        .testTag("${destination.testTag}_badge")
                        .semantics {
                            contentDescription = destination.label
                        }
                )
            }
        ) {
            Icon(
                imageVector = iconVector,
                contentDescription = destination.label,
                modifier = iconModifier
            )
        }
    } else {
        Icon(
            imageVector = iconVector,
            contentDescription = destination.label,
            modifier = iconModifier
        )
    }
}
