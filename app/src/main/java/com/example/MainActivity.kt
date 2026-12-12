package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.data.local.NetworkMonitor
import com.example.data.local.SyqrLocalDatabase
import com.example.data.remote.SyqrRepository
import com.example.ui.components.StarmoonSymbol
import com.example.ui.screens.AdminPanelScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.DynamicManagerScreen
import com.example.ui.screens.GeneratorAndStudioScreen
import com.example.ui.screens.HelpAndSupportScreen
import com.example.ui.screens.LibraryAndFavoritesScreen
import com.example.ui.screens.ProfileScreen
import com.example.ui.screens.ScanHistoryScreen
import com.example.ui.screens.ScannerScreen
import com.example.ui.screens.SecuritySettingsScreen
import com.example.ui.screens.SyqrRoutes
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.SyqrBlack
import com.example.ui.theme.SyqrMuted
import com.example.ui.theme.SyqrSurface
import com.example.ui.theme.SyqrTheme
import com.example.ui.theme.SyqrWhite
import com.example.ui.viewmodel.SyqrViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            SyqrTheme {
                SyqrRoot()
            }
        }
    }
}

@Composable
fun SyqrRoot() {
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(onAuthSuccess = { currentUser = Firebase.auth.currentUser })
    } else {
        key(user.uid) {
            SyqrAuthenticatedShell(
                currentUserId = user.uid,
                currentUserEmail = user.email.orEmpty(),
                onSignedOut = { currentUser = Firebase.auth.currentUser }
            )
        }
    }
}

private data class NavTab(
    val route: String,
    val label: String,
    val icon: ImageVector
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SyqrAuthenticatedShell(
    currentUserId: String,
    currentUserEmail: String,
    onSignedOut: () -> Unit
) {
    val viewModel: SyqrViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                val dbId = app.getString(R.string.firestore_database_id)
                val firestore = FirebaseFirestore.getInstance(dbId)
                val localDb = SyqrLocalDatabase.getInstance(app)
                val repo = SyqrRepository(
                    db = firestore,
                    savedCodeDao = localDb.savedCodeDao(),
                    scanHistoryDao = localDb.scanHistoryDao()
                )
                SyqrViewModel(
                    repository = repo,
                    networkMonitor = NetworkMonitor(app),
                    currentUserId = currentUserId,
                    currentUserEmail = currentUserEmail
                )
            }
        }
    )

    val navController = rememberNavController()
    val navBackStack by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStack?.destination?.route ?: SyqrRoutes.DASHBOARD

    val snackbarHostState = remember { SnackbarHostState() }
    val statusBanner by viewModel.statusBanner.collectAsStateWithLifecycle()

    LaunchedEffect(statusBanner) {
        val msg = statusBanner
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearBanner()
        }
    }

    val primaryTabs = listOf(
        NavTab(SyqrRoutes.DASHBOARD, "Home", Icons.Default.Dashboard),
        NavTab(SyqrRoutes.GENERATOR, "Create", Icons.Default.QrCode2),
        NavTab(SyqrRoutes.SCANNER, "Scan", Icons.Default.QrCodeScanner),
        NavTab(SyqrRoutes.DYNAMIC, "Dynamic", Icons.Default.CloudSync),
        NavTab(SyqrRoutes.LIBRARY, "Vault", Icons.Default.Star)
    )
    val primaryRoutes = primaryTabs.map { it.route }.toSet()

    fun navigateTo(route: String) {
        navController.navigate(route) {
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = SyqrBlack,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = SyqrSurface,
                        titleContentColor = SyqrWhite
                    ),
                    navigationIcon = {
                        if (currentRoute !in primaryRoutes) {
                            IconButton(onClick = { navController.popBackStack() }) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Navigate back", tint = NeonCyan)
                            }
                        } else {
                            Box(modifier = Modifier.padding(start = 12.dp)) {
                                StarmoonSymbol(size = 28.dp)
                            }
                        }
                    },
                    title = { Text("SYQR • SMART YOUR QR") }
                )
            },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(containerColor = SyqrSurface) {
                        primaryTabs.forEach { tab ->
                            NavigationBarItem(
                                selected = currentRoute == tab.route,
                                onClick = { navigateTo(tab.route) },
                                icon = { Icon(tab.icon, contentDescription = tab.label) },
                                label = { Text(tab.label) },
                                modifier = Modifier.testTag("nav_${tab.route}"),
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = NeonCyan,
                                    selectedTextColor = NeonCyan,
                                    unselectedIconColor = SyqrMuted,
                                    unselectedTextColor = SyqrMuted,
                                    indicatorColor = NeonCyan.copy(alpha = 0.16f)
                                )
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(containerColor = SyqrSurface) {
                        primaryTabs.forEach { tab ->
                            NavigationRailItem(
                                selected = currentRoute == tab.route,
                                onClick = { navigateTo(tab.route) },
                                icon = { Icon(tab.icon, contentDescription = tab.label) },
                                label = { Text(tab.label) }
                            )
                        }
                    }
                }

                NavHost(
                    navController = navController,
                    startDestination = SyqrRoutes.DASHBOARD,
                    modifier = Modifier.weight(1f)
                ) {
                    composable(SyqrRoutes.DASHBOARD) {
                        DashboardScreen(viewModel = viewModel, onNavigate = { navigateTo(it) })
                    }
                    composable(SyqrRoutes.GENERATOR) {
                        GeneratorAndStudioScreen(viewModel = viewModel)
                    }
                    composable(SyqrRoutes.SCANNER) {
                        ScannerScreen(viewModel = viewModel)
                    }
                    composable(SyqrRoutes.DYNAMIC) {
                        DynamicManagerScreen(
                            viewModel = viewModel,
                            onOpenInStudio = { navigateTo(SyqrRoutes.GENERATOR) },
                            initialShowShared = false
                        )
                    }
                    composable(SyqrRoutes.SHARED) {
                        DynamicManagerScreen(
                            viewModel = viewModel,
                            onOpenInStudio = { navigateTo(SyqrRoutes.GENERATOR) },
                            initialShowShared = true
                        )
                    }
                    composable(SyqrRoutes.LIBRARY) {
                        LibraryAndFavoritesScreen(
                            viewModel = viewModel,
                            favoritesOnly = false,
                            onOpenInStudio = { navigateTo(SyqrRoutes.GENERATOR) }
                        )
                    }
                    composable(SyqrRoutes.FAVORITES) {
                        LibraryAndFavoritesScreen(
                            viewModel = viewModel,
                            favoritesOnly = true,
                            onOpenInStudio = { navigateTo(SyqrRoutes.GENERATOR) }
                        )
                    }
                    composable(SyqrRoutes.HISTORY) {
                        ScanHistoryScreen(viewModel = viewModel)
                    }
                    composable(SyqrRoutes.SECURITY) {
                        SecuritySettingsScreen(viewModel = viewModel)
                    }
                    composable(SyqrRoutes.PROFILE) {
                        ProfileScreen(viewModel = viewModel, onSignedOut = onSignedOut)
                    }
                    composable(SyqrRoutes.SUPPORT) {
                        HelpAndSupportScreen(viewModel = viewModel)
                    }
                    composable(SyqrRoutes.ADMIN) {
                        AdminPanelScreen(viewModel = viewModel)
                    }
                }
            }
        }
    }
}
