with open('/app/applet/app/src/main/java/com/clarityboost/app/navigation/NavGraph.kt', 'r') as f:
    content = f.read()

replacement1 = '''            composable(
                route = "enhance_selection"
            ) {
                EnhancementSelectionScreen(
                    onNavigateBack = { navController.popBackStack() },
                    onJobSubmitted = { jobId ->
                        navController.navigate("processing/$jobId") {
                            popUpTo(navController.graph.findStartDestination().id)
                        }
                    }
                )
            }
            composable("settings_screen") {
                SettingsScreen(navController = navController)
            }
            composable("notification_settings_screen") {
                com.clarityboost.app.presentation.screens.settings.NotificationSettingsScreen(onNavigateBack = { navController.popBackStack() })
            }'''

content = content.replace('''            composable(
                route = "enhance_selection",
            }''', replacement1)

replacement2 = '''            composable(
                route = "subscription_screen",
            ) {
                SubscriptionScreen(
                    onBack = { navController.popBackStack() },
                    onRestorePurchases = { /* Handle restore */ }
                )
            }
            composable(
                route = "credit_pack_screen"
            ) {'''

content = content.replace('''            composable(
                route = "subscription_screen",
            ) {
                CreditPackScreen(''', replacement2 + '\n                CreditPackScreen(')

with open('/app/applet/app/src/main/java/com/clarityboost/app/navigation/NavGraph.kt', 'w') as f:
    f.write(content)
