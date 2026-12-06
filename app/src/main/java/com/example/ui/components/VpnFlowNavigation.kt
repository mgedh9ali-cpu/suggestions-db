package com.example.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CollectionsBookmark
import androidx.compose.material.icons.filled.HealthAndSafety
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CollectionsBookmark
import androidx.compose.material.icons.outlined.HealthAndSafety
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.VpnFlowRoutes
import com.example.ui.i18n.AppStrings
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
): List<TopLevelDestination> = listOf(
    TopLevelDestination(
        route = VpnFlowRoutes.HOME,
        label = strings.navDashboard,
        selectedIcon = Icons.Filled.Apps,
        unselectedIcon = Icons.Outlined.Apps,
        testTag = "nav_home"
    ),
    TopLevelDestination(
        route = VpnFlowRoutes.HUB,
        label = if (strings.isArabic) "القوالب" else "Gallery",
        selectedIcon = Icons.Filled.CollectionsBookmark,
        unselectedIcon = Icons.Outlined.CollectionsBookmark,
        testTag = "nav_gallery"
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
    snackbarHost: @Composable () -> Unit = {},
    content: @Composable BoxScope.() -> Unit
) {
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val useRail = maxWidth >= AdaptiveNavRailBreakpoint
        val keyboardOpen = WindowInsets.ime.getBottom(LocalDensity.current) > 0

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            topBar = topBar,
            floatingActionButton = floatingActionButton,
            snackbarHost = snackbarHost,
            bottomBar = {
                if (isTopLevelRoute && !useRail && !keyboardOpen) {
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
                    .consumeWindowInsets(innerPadding)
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

    val selectedIndex = destinations.indexOfFirst { it.route == currentRoute }
    val rightToLeft = LocalLayoutDirection.current == LayoutDirection.Rtl
    val position by animateFloatAsState(
        targetValue = if (selectedIndex < 0 || destinations.isEmpty()) 0.5f else {
            val center = (selectedIndex + 0.5f) / destinations.size
            if (rightToLeft) 1f - center else center
        },
        animationSpec = tween(260),
        label = "navigation_contour"
    )
    val stroke = MaterialTheme.colorScheme.primary
    Column(modifier.testTag("vpnflow_bottom_nav_bar")) {
        Canvas(Modifier.fillMaxWidth().height(9.dp)) {
            val middle = size.width * position
            val span = (size.width / destinations.size.coerceAtLeast(1)) * .39f
            val floor = size.height - 1.dp.toPx()
            val crest = 1.dp.toPx()
            val path = Path().apply {
                moveTo(0f, floor)
                lineTo(middle - span, floor)
                if (selectedIndex >= 0) {
                    cubicTo(middle - span * .55f, floor, middle - span * .6f, crest, middle, crest)
                    cubicTo(middle + span * .6f, crest, middle + span * .55f, floor, middle + span, floor)
                }
                lineTo(size.width, floor)
            }
            drawPath(path, color = stroke.copy(alpha = .8f), style = Stroke(width = 1.dp.toPx()))
        }
        NavigationBar(
            windowInsets = WindowInsets.navigationBars,
            containerColor = MaterialTheme.colorScheme.surfaceContainer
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
                        DestinationIcon(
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
                    colors = NavigationBarItemDefaults.colors(
                        indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        selectedTextColor = MaterialTheme.colorScheme.onSurface,
                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                    ),
                    modifier = Modifier.testTag(dest.testTag)
                )
            }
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
                    DestinationIcon(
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
private fun DestinationIcon(
    destination: TopLevelDestination,
    selected: Boolean
) {
    val iconVector = if (selected) destination.selectedIcon else destination.unselectedIcon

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
                contentDescription = destination.label
            )
        }
    } else {
        Icon(
            imageVector = iconVector,
            contentDescription = destination.label
        )
    }
}
