package com.docusuite.app

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import android.widget.Toast
import com.docusuite.core.design.components.PrivacyConfirmationDialog
import com.docusuite.core.design.theme.DocuSuiteTheme
import com.docusuite.domain.model.UserSettings
import com.docusuite.domain.repository.SettingsRepository
import com.docusuite.feature.document.DocumentToolScreen
import com.docusuite.feature.files.FileViewerScreen
import com.docusuite.feature.files.FilesScreen
import com.docusuite.feature.home.HomeScreen
import com.docusuite.feature.image.ImageToolScreen
import com.docusuite.feature.pdf.PdfToolScreen
import com.docusuite.feature.scanner.ScannerScreen
import com.docusuite.feature.settings.SettingsScreen
import com.docusuite.feature.tools.ToolsScreen
import com.docusuite.feature.utilities.UtilitiesScreen
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import javax.inject.Inject

private const val KEY_INCOMING_URI = "incoming_external_uri"

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject lateinit var settingsRepository: SettingsRepository
    private var incomingExternalUri by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        incomingExternalUri = savedInstanceState?.getString(KEY_INCOMING_URI) ?: extractIncomingUri(intent)
        enableEdgeToEdge()
        setContent {
            val settings by settingsRepository.observeSettings()
                .collectAsStateWithLifecycle(initialValue = UserSettings())

            // Locale is applied ONLY on explicit tap in SettingsScreen (never in LaunchedEffect on
            // initialValue = UserSettings(), which caused an infinite Activity recreation blink loop!)
            DocuSuiteTheme(themeMode = settings.themeMode) {
                DocuSuiteAppShell(
                    showOnboarding = !settings.onboardingCompleted,
                    externalFileUri = incomingExternalUri,
                    onConsumeExternalFileUri = { incomingExternalUri = null },
                    onDismissOnboarding = {
                        lifecycleScope.launch {
                            settingsRepository.updateSettings { it.copy(onboardingCompleted = true) }
                        }
                    },
                    onShowToast = { msg ->
                        Toast.makeText(this@MainActivity, msg, Toast.LENGTH_SHORT).show()
                    }
                )
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(KEY_INCOMING_URI, incomingExternalUri)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        extractIncomingUri(intent)?.let { incomingExternalUri = it }
    }

    private fun extractIncomingUri(intent: Intent?): String? {
        if (intent == null) return null
        return when (intent.action) {
            Intent.ACTION_VIEW -> intent.data?.toString()
            Intent.ACTION_SEND -> {
                val streamUri: Uri? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(Intent.EXTRA_STREAM)
                }
                streamUri?.toString()
            }
            else -> null
        }
    }
}

private enum class TopTab(
    val route: String,
    val labelRes: Int,
    val icon: ImageVector
) {
    HOME("tab/home", R.string.nav_home, Icons.Rounded.Home),
    TOOLS("tab/tools", R.string.nav_tools, Icons.Rounded.Build),
    FILES("tab/files", R.string.nav_files, Icons.Rounded.Folder),
    SETTINGS("tab/settings", R.string.nav_settings, Icons.Rounded.Settings)
}

@Composable
private fun DocuSuiteAppShell(
    showOnboarding: Boolean,
    externalFileUri: String?,
    onConsumeExternalFileUri: () -> Unit,
    onDismissOnboarding: () -> Unit,
    onShowToast: (String) -> Unit
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val showBottomBar = TopTab.entries.any { it.route == currentRoute }
    var homeSuccessBanner by androidx.compose.runtime.remember { mutableStateOf<String?>(null) }

    LaunchedEffect(externalFileUri) {
        if (!externalFileUri.isNullOrBlank()) {
            val encoded = Uri.encode(externalFileUri)
            navController.navigate("files/viewer?uri=$encoded") {
                launchSingleTop = true
            }
            onConsumeExternalFileUri()
        }
    }

    val navigateTab: (TopTab) -> Unit = { tab ->
        navController.navigate(tab.route) {
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    val completeTaskAndGoHome: (String) -> Unit = { summary ->
        homeSuccessBanner = summary
        onShowToast(summary)
        navController.navigate(TopTab.HOME.route) {
            popUpTo(navController.graph.findStartDestination().id) { inclusive = false }
            launchSingleTop = true
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        bottomBar = {
            if (showBottomBar) {
                NavigationBar {
                    TopTab.entries.forEach { tab ->
                        val selected = currentRoute == tab.route
                        NavigationBarItem(
                            selected = selected,
                            onClick = { navigateTab(tab) },
                            icon = { Icon(tab.icon, contentDescription = null) },
                            label = { Text(stringResource(tab.labelRes)) }
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        Box(modifier = Modifier.padding(innerPadding)) {
            NavHost(
                navController = navController,
                startDestination = TopTab.HOME.route,
                enterTransition = {
                    androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(220)) +
                        androidx.compose.animation.slideInHorizontally(androidx.compose.animation.core.tween(220)) { it / 10 }
                },
                exitTransition = {
                    androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(180))
                },
                popEnterTransition = {
                    androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(220))
                },
                popExitTransition = {
                    androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(180)) +
                        androidx.compose.animation.slideOutHorizontally(androidx.compose.animation.core.tween(200)) { it / 10 }
                }
            ) {
                composable(TopTab.HOME.route) {
                    HomeScreen(
                        onNavigateToRoute = { navController.navigate(it) },
                        onOpenToolsTab = { navigateTab(TopTab.TOOLS) },
                        onOpenFilesTab = { navigateTab(TopTab.FILES) },
                        externalSuccessMessage = homeSuccessBanner,
                        onDismissExternalSuccess = { homeSuccessBanner = null }
                    )
                }
                composable(TopTab.TOOLS.route) {
                    ToolsScreen(onNavigateToRoute = { navController.navigate(it) })
                }
                composable(TopTab.FILES.route) {
                    FilesScreen(
                        onOpenFile = { uri ->
                            if (uri.isNullOrBlank()) {
                                navController.navigate("files/viewer")
                            } else {
                                val encoded = Uri.encode(uri)
                                navController.navigate("files/viewer?uri=$encoded")
                            }
                        }
                    )
                }
                composable(TopTab.SETTINGS.route) {
                    SettingsScreen(appVersionName = BuildConfig.VERSION_NAME)
                }

                val optionalUriArg = navArgument("uri") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                }

                composable(
                    route = "files/viewer?uri={uri}",
                    arguments = listOf(optionalUriArg)
                ) { entry ->
                    val decoded = entry.arguments?.getString("uri")?.let { Uri.decode(it) }
                    FileViewerScreen(
                        initialUri = decoded,
                        onBack = { navController.popBackStack() }
                    )
                }

                composable(
                    route = "pdf/{mode}?uri={uri}",
                    arguments = listOf(navArgument("mode") { type = NavType.StringType }, optionalUriArg)
                ) { entry ->
                    PdfToolScreen(
                        modeKey = entry.arguments?.getString("mode") ?: "to_image",
                        initialUri = entry.arguments?.getString("uri")?.let { Uri.decode(it) },
                        onBack = { navController.popBackStack() },
                        onTaskCompleted = completeTaskAndGoHome
                    )
                }
                composable(
                    route = "image/{mode}?uri={uri}",
                    arguments = listOf(navArgument("mode") { type = NavType.StringType }, optionalUriArg)
                ) { entry ->
                    ImageToolScreen(
                        modeKey = entry.arguments?.getString("mode") ?: "convert",
                        initialUri = entry.arguments?.getString("uri")?.let { Uri.decode(it) },
                        onBack = { navController.popBackStack() },
                        onTaskCompleted = completeTaskAndGoHome
                    )
                }
                composable(
                    route = "document/{mode}?uri={uri}",
                    arguments = listOf(navArgument("mode") { type = NavType.StringType }, optionalUriArg)
                ) { entry ->
                    DocumentToolScreen(
                        modeKey = entry.arguments?.getString("mode") ?: "text",
                        initialUri = entry.arguments?.getString("uri")?.let { Uri.decode(it) },
                        onBack = { navController.popBackStack() },
                        onTaskCompleted = completeTaskAndGoHome
                    )
                }
                composable(
                    route = "scanner/{mode}",
                    arguments = listOf(navArgument("mode") { type = NavType.StringType })
                ) { entry ->
                    ScannerScreen(
                        modeKey = entry.arguments?.getString("mode") ?: "camera",
                        onBack = { navController.popBackStack() },
                        onTaskCompleted = completeTaskAndGoHome
                    )
                }
                composable(
                    route = "utilities/{mode}",
                    arguments = listOf(navArgument("mode") { type = NavType.StringType })
                ) { entry ->
                    UtilitiesScreen(
                        modeKey = entry.arguments?.getString("mode") ?: "file_info",
                        onBack = { navController.popBackStack() },
                        onTaskCompleted = completeTaskAndGoHome
                    )
                }
            }
        }
    }

    if (showOnboarding) {
        PrivacyConfirmationDialog(
            title = "Welcome to DocuSuite",
            message = "Convert PDFs and images, merge/split PDFs, extract Office text, inspect archives safely, and scan documents — all locally on your device. No account required, no silent uploads, and no ads.",
            confirmLabel = "Get Started",
            dismissLabel = "Skip",
            onConfirm = onDismissOnboarding,
            onDismiss = onDismissOnboarding
        )
    }
}
