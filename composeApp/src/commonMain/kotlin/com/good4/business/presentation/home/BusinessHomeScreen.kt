package com.good4.business.presentation.home

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Store
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Store
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.good4.business.presentation.dashboard.BusinessDashboardScreen
import com.good4.business.presentation.dashboard.BusinessDashboardViewModel
import com.good4.business.presentation.products.BusinessProductsScreenRoot
import com.good4.business.presentation.products.BusinessProductsViewModel
import com.good4.business.presentation.verify.VerifyCodeScreen
import com.good4.core.presentation.SurfaceDefault
import com.good4.core.presentation.TextPrimary
import com.good4.core.presentation.components.Good4NavigationBar
import com.good4.core.presentation.components.Good4NestedScaffold
import good4.composeapp.generated.resources.Res
import good4.composeapp.generated.resources.nav_dashboard
import good4.composeapp.generated.resources.nav_products
import good4.composeapp.generated.resources.nav_verify_code
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.ui.tooling.preview.Preview
import org.koin.compose.viewmodel.koinViewModel

data class BusinessNavItem(
    val title: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

@Composable
fun BusinessHomeScreenRoot(
    modifier: Modifier = Modifier,
    onLogout: () -> Unit,
    onNavigateToProfile: () -> Unit
) {
    val navItems = listOf(
        BusinessNavItem(
            title = stringResource(Res.string.nav_dashboard),
            selectedIcon = Icons.Filled.Home,
            unselectedIcon = Icons.Outlined.Home
        ),
        BusinessNavItem(
            title = stringResource(Res.string.nav_verify_code),
            selectedIcon = Icons.Filled.Search,
            unselectedIcon = Icons.Outlined.Search
        ),
        BusinessNavItem(
            title = stringResource(Res.string.nav_products),
            selectedIcon = Icons.Filled.Store,
            unselectedIcon = Icons.Outlined.Store
        )
    )

    var selectedItemIndex by rememberSaveable { mutableIntStateOf(0) }
    var hasInitializedTab by rememberSaveable { mutableStateOf(false) }
    val dashboardViewModel: BusinessDashboardViewModel = koinViewModel()
    val productsViewModel: BusinessProductsViewModel = koinViewModel()

    LaunchedEffect(selectedItemIndex) {
        if (!hasInitializedTab) {
            hasInitializedTab = true
            return@LaunchedEffect
        }
        when (selectedItemIndex) {
            0 -> dashboardViewModel.refreshDashboard()
            2 -> productsViewModel.refreshProducts()
        }
    }

    Good4NestedScaffold(
        modifier = modifier,
        bottomBar = {
            Good4NavigationBar {
                navItems.forEachIndexed { index, item ->
                    NavigationBarItem(
                        selected = selectedItemIndex == index,
                        onClick = { selectedItemIndex = index },
                        icon = {
                            Icon(
                                imageVector = if (selectedItemIndex == index) {
                                    item.selectedIcon
                                } else {
                                    item.unselectedIcon
                                },
                                contentDescription = item.title
                            )
                        },
                        label = {
                            Text(
                                text = item.title,
                                fontSize = 11.sp,
                                fontWeight = if (selectedItemIndex == index) FontWeight.Medium else FontWeight.Normal
                            )
                        },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = TextPrimary,
                            selectedTextColor = TextPrimary,
                            unselectedIconColor = TextPrimary,
                            unselectedTextColor = TextPrimary,
                            indicatorColor = SurfaceDefault.copy(alpha = 0.95f)
                        )
                    )
                }
            }
        }
    ) { paddingValues ->
        com.good4.update.UpdateHomeContent(
            enabled = selectedItemIndex == 0,
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            when (selectedItemIndex) {
                0 -> BusinessDashboardScreen(
                    viewModel = dashboardViewModel,
                    onProfileClick = onNavigateToProfile,
                    onOpenProductsTab = { selectedItemIndex = 2 }
                )

                1 -> VerifyCodeScreen(
                    onProfileClick = onNavigateToProfile
                )

                2 -> BusinessProductsScreenRoot(
                    viewModel = productsViewModel,
                    onProfileClick = onNavigateToProfile
                )
            }
        }
    }
}

@Preview
@Composable
fun BusinessHomeScreenPreview() {
    MaterialTheme {
        BusinessHomeScreenRoot(
            onLogout = {},
            onNavigateToProfile = {}
        )
    }
}
