package com.clarityboost.app.presentation.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.currentBackStackEntryAsState

sealed class BottomNavItem(var title: String, var icon: ImageVector, var route: String) {
    object Home : BottomNavItem("Home", Icons.Filled.Home, "home_screen")
    object Enhance : BottomNavItem("Enhance", Icons.Filled.AutoFixHigh, "enhance_screen")
    object History : BottomNavItem("History", Icons.Filled.History, "history_screen")
    object Profile : BottomNavItem("Profile", Icons.Filled.Person, "profile_screen")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BottomNavBar(
    navController: NavController,
    hasCredits: Boolean = true // Passed from VM
) {
    val items = listOf(
        BottomNavItem.Home,
        BottomNavItem.Enhance,
        BottomNavItem.History,
        BottomNavItem.Profile
    )

    NavigationBar(
        containerColor = androidx.compose.ui.graphics.Color.White,
        contentColor = MaterialTheme.colorScheme.onSurface,
        tonalElevation = 8.dp
    ) {
        val navBackStackEntry by navController.currentBackStackEntryAsState()
        val currentRoute = navBackStackEntry?.destination?.route

        items.forEach { item ->
            NavigationBarItem(
                icon = {
                    if (item == BottomNavItem.Enhance && hasCredits) {
                        BadgedBox(
                            badge = {
                                Badge { Text("!") } // Or a simple dot: Badge()
                            }
                        ) {
                            Icon(item.icon, contentDescription = item.title)
                        }
                    } else {
                        Icon(item.icon, contentDescription = item.title)
                    }
                },
                label = { Text(text = item.title) },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = MaterialTheme.colorScheme.primary,
                    selectedTextColor = MaterialTheme.colorScheme.primary,
                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    indicatorColor = androidx.compose.ui.graphics.Color.Transparent
                ),
                alwaysShowLabel = true,
                selected = currentRoute?.substringBefore("?") == item.route.substringBefore("?"),
                onClick = {
                    try {
                        navController.navigate(item.route) {
                            popUpTo(navController.graph.findStartDestination().id) {
                                saveState = true
                            }
                            launchSingleTop = true
                            restoreState = true
                        }
                    } catch (e: Exception) {
                        e.printStackTrace()
                        try {
                            navController.navigate(item.route) {
                                launchSingleTop = true
                                restoreState = true
                            }
                        } catch (e2: Exception) {
                            e2.printStackTrace()
                        }
                    }
                }
            )
        }
    }
}
