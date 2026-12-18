package com.mikhaylacom.stbrepair.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Thermostat
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.mikhaylacom.stbrepair.data.ConnectionUiState
import com.mikhaylacom.stbrepair.data.SavedDeviceEntity
import com.mikhaylacom.stbrepair.ui.components.BrandBlock
import com.mikhaylacom.stbrepair.ui.components.InlineMessage
import com.mikhaylacom.stbrepair.ui.components.MessageType
import com.mikhaylacom.stbrepair.ui.components.StatusChip
import com.mikhaylacom.stbrepair.ui.screens.BackupScreen
import com.mikhaylacom.stbrepair.ui.screens.BluetoothScreen
import com.mikhaylacom.stbrepair.ui.screens.ConnectionScreen
import com.mikhaylacom.stbrepair.ui.screens.DashboardScreen
import com.mikhaylacom.stbrepair.ui.screens.DebloatScreen
import com.mikhaylacom.stbrepair.ui.screens.LogsScreen
import com.mikhaylacom.stbrepair.ui.screens.OptimizeScreen
import com.mikhaylacom.stbrepair.ui.screens.RestoreScreen
import com.mikhaylacom.stbrepair.ui.screens.SettingsScreen
import com.mikhaylacom.stbrepair.ui.screens.ThermalScreen
import com.mikhaylacom.stbrepair.ui.theme.StbTheme
import kotlinx.coroutines.launch

data class StbDestination(
    val route: String,
    val label: String,
    val section: String,
    val icon: ImageVector,
)

val stbDestinations = listOf(
    StbDestination("dashboard", "Beranda", "Utama", Icons.Rounded.Home),
    StbDestination("connection", "Koneksi", "Utama", Icons.Rounded.Link),
    StbDestination("optimize", "Optimasi", "Perawatan", Icons.Rounded.Speed),
    StbDestination("debloat", "Debloat", "Perawatan", Icons.Rounded.Apps),
    StbDestination("thermal", "Termal", "Perawatan", Icons.Rounded.Thermostat),
    StbDestination("bluetooth", "USB & Bluetooth", "Perawatan", Icons.Rounded.Bluetooth),
    StbDestination("backup", "Backup Partisi", "Data", Icons.Rounded.Storage),
    StbDestination("restore", "Restore Partisi", "Data", Icons.Rounded.Restore),
    StbDestination("logs", "Log & Laporan", "Data", Icons.Rounded.History),
    StbDestination("settings", "Pengaturan", "Sistem", Icons.Rounded.Settings),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppRoot(vm: AppViewModel) {
    val c = StbTheme.colors
    val navController = rememberNavController()
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val connection by vm.connection.collectAsStateWithLifecycle()
    val device by vm.device.collectAsStateWithLifecycle()
    val message by vm.message.collectAsStateWithLifecycle()
    val identityMismatch by vm.identityMismatch.collectAsStateWithLifecycle()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: "dashboard"
    val currentDest = stbDestinations.firstOrNull { it.route == currentRoute } ?: stbDestinations.first()

    LaunchedEffect(message?.id) {
        val msg = message ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg.text)
        vm.clearMessage(msg.id)
    }

    LaunchedEffect(drawerState.isOpen) {
        if (drawerState.isOpen) {
            // no-op: drawer open state
        }
    }

    BackHandler(enabled = drawerState.isOpen) {
        scope.launch { drawerState.close() }
    }

    fun navigateTo(route: String) {
        if (route == currentRoute) {
            scope.launch { drawerState.close() }
            return
        }
        navController.navigate(route) {
            launchSingleTop = true
            restoreState = true
            popUpTo(navController.graph.startDestinationId) { saveState = true }
        }
        scope.launch { drawerState.close() }
    }

    val connected = connection is ConnectionUiState.Connected && device != null

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ModalDrawerSheet(
                drawerContainerColor = c.surface,
                modifier = Modifier.width(310.dp),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxHeight()
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                ) {
                    BrandBlock()
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "Peralatan Perbaikan STB B860H",
                        style = MaterialTheme.typography.bodySmall,
                        color = c.textSecondary,
                    )
                    Spacer(Modifier.height(14.dp))
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = c.surfaceAlt,
                        tonalElevation = 0.dp,
                    ) {
                        Column(Modifier.fillMaxWidth().padding(12.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = if (connected) Icons.Rounded.Wifi else Icons.Rounded.WifiOff,
                                    contentDescription = null,
                                    tint = if (connected) c.success else c.textSecondary,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = when (val state = connection) {
                                        is ConnectionUiState.Connected -> "Terhubung ${state.host}:${state.port}"
                                        is ConnectionUiState.Connecting -> "Menghubungkan..."
                                        is ConnectionUiState.Error -> "Koneksi bermasalah"
                                        ConnectionUiState.Disconnected -> "Belum terhubung"
                                    },
                                    style = MaterialTheme.typography.labelLarge,
                                    color = c.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            if (device != null) {
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = device?.displayName ?: "",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = c.textSecondary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(12.dp))

                    stbDestinations.groupBy { it.section }.forEach { (section, items) ->
                        Text(
                            text = section.uppercase(),
                            style = MaterialTheme.typography.labelSmall,
                            color = c.textSecondary,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        )
                        items.forEach { dest ->
                            val selected = currentRoute == dest.route
                            NavigationDrawerItem(
                                label = { Text(dest.label) },
                                icon = { Icon(dest.icon, contentDescription = null) },
                                selected = selected,
                                onClick = { navigateTo(dest.route) },
                                shape = RoundedCornerShape(14.dp),
                                colors = NavigationDrawerItemDefaults.colors(
                                    selectedContainerColor = c.orangeBg,
                                    selectedIconColor = c.orangeDark,
                                    selectedTextColor = c.orangeDark,
                                    unselectedIconColor = c.textSecondary,
                                    unselectedTextColor = c.textPrimary,
                                    unselectedContainerColor = Color.Transparent,
                                ),
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                    }
                    Spacer(Modifier.height(10.dp))
                    InlineMessage(
                        text = "Hanya untuk jaringan lokal dan STB milik sendiri.",
                        type = MessageType.INFO,
                    )
                }
            }
        },
    ) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val wide = maxWidth >= 840.dp

            if (wide) {
                Row(Modifier.fillMaxSize()) {
                    NavigationRail(
                        containerColor = c.surface,
                        modifier = Modifier.fillMaxHeight(),
                    ) {
                        Spacer(Modifier.height(8.dp))
                        stbDestinations.forEach { dest ->
                            NavigationRailItem(
                                selected = currentRoute == dest.route,
                                onClick = { navigateTo(dest.route) },
                                icon = { Icon(dest.icon, contentDescription = dest.label) },
                                label = {
                                    Text(
                                        text = dest.label.substringBefore(" "),
                                        style = MaterialTheme.typography.labelSmall,
                                        maxLines = 1,
                                    )
                                },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = c.orangeDark,
                                    selectedTextColor = c.orangeDark,
                                    indicatorColor = c.orangeBg,
                                    unselectedIconColor = c.textSecondary,
                                    unselectedTextColor = c.textSecondary,
                                ),
                            )
                        }
                    }
                    MainScaffold(
                        vm = vm,
                        navController = navController,
                        currentDest = currentDest,
                        snackbarHostState = snackbarHostState,
                        showBottomBar = false,
                        onOpenDrawer = { scope.launch { drawerState.open() } },
                        connection = connection,
                    )
                }
            } else {
                MainScaffold(
                    vm = vm,
                    navController = navController,
                    currentDest = currentDest,
                    snackbarHostState = snackbarHostState,
                    showBottomBar = true,
                    onOpenDrawer = { scope.launch { drawerState.open() } },
                    connection = connection,
                )
            }
        }
    }

    identityMismatch?.let { saved ->
        IdentityMismatchDialog(
            saved = saved,
            currentFingerprint = device?.fingerprint ?: "-",
            currentModel = device?.model?.takeIf { it.isNotBlank() } ?: "-",
            onReject = { vm.rejectIdentityChange() },
            onAccept = { vm.acceptIdentityChange() },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MainScaffold(
    vm: AppViewModel,
    navController: androidx.navigation.NavHostController,
    currentDest: StbDestination,
    snackbarHostState: SnackbarHostState,
    showBottomBar: Boolean,
    onOpenDrawer: () -> Unit,
    connection: ConnectionUiState,
) {
    val c = StbTheme.colors
    val device by vm.device.collectAsStateWithLifecycle()
    val connected = connection is ConnectionUiState.Connected && device != null

    Scaffold(
        containerColor = c.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = c.surface,
                    titleContentColor = c.textPrimary,
                    navigationIconContentColor = c.textPrimary,
                ),
                navigationIcon = {
                    IconButton(onClick = onOpenDrawer) {
                        Icon(Icons.Rounded.Menu, contentDescription = "Buka menu")
                    }
                },
                title = {
                    Column {
                        Text(
                            text = currentDest.label,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "STB Repair Mobile",
                            style = MaterialTheme.typography.labelSmall,
                            color = c.textSecondary,
                        )
                    }
                },
                actions = {
                    val label = when (connection) {
                        is ConnectionUiState.Connected -> device?.model?.takeIf { it.isNotBlank() } ?: "Terhubung"
                        is ConnectionUiState.Connecting -> "Menghubungkan"
                        is ConnectionUiState.Error -> "Gagal"
                        ConnectionUiState.Disconnected -> "Terputus"
                    }
                    val color = when (connection) {
                        is ConnectionUiState.Connected -> c.success
                        is ConnectionUiState.Connecting -> c.warning
                        else -> c.textSecondary
                    }
                    StatusChip(
                        text = label,
                        color = color,
                        modifier = Modifier
                            .padding(end = 12.dp)
                            .then(
                                Modifier.padding(0.dp)
                            ),
                    )
                },
            )
        },
        bottomBar = {
            if (showBottomBar) {
                NavigationBar(containerColor = c.surface) {
                    BottomNavItem(
                        route = "dashboard",
                        currentRoute = currentDest.route,
                        label = "Beranda",
                        icon = Icons.Rounded.Home,
                        navController = navController,
                    )
                    BottomNavItem(
                        route = "connection",
                        currentRoute = currentDest.route,
                        label = "Koneksi",
                        icon = Icons.Rounded.Link,
                        navController = navController,
                    )
                    BottomNavItem(
                        route = "optimize",
                        currentRoute = currentDest.route,
                        label = "Optimasi",
                        icon = Icons.Rounded.Speed,
                        navController = navController,
                    )
                    NavigationBarItem(
                        selected = currentDest.route !in listOf("dashboard", "connection", "optimize"),
                        onClick = onOpenDrawer,
                        icon = { Icon(Icons.Rounded.MoreHoriz, contentDescription = "Lainnya") },
                        label = { Text("Lainnya", maxLines = 1) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = c.orangeDark,
                            selectedTextColor = c.orangeDark,
                            indicatorColor = c.orangeBg,
                            unselectedIconColor = c.textSecondary,
                            unselectedTextColor = c.textSecondary,
                        ),
                    )
                }
            }
        },
    ) { padding ->
        NavHost(
            navController = navController,
            startDestination = "dashboard",
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            composable("dashboard") {
                DashboardScreen(vm = vm, onNavigate = { route -> navController.navigateToRoute(route) })
            }
            composable("connection") {
                ConnectionScreen(vm = vm, onNavigate = { route -> navController.navigateToRoute(route) })
            }
            composable("optimize") {
                OptimizeScreen(vm = vm, onNavigate = { route -> navController.navigateToRoute(route) })
            }
            composable("debloat") {
                DebloatScreen(vm = vm, onNavigate = { route -> navController.navigateToRoute(route) })
            }
            composable("thermal") {
                ThermalScreen(vm = vm, onNavigate = { route -> navController.navigateToRoute(route) })
            }
            composable("bluetooth") {
                BluetoothScreen(vm = vm, onNavigate = { route -> navController.navigateToRoute(route) })
            }
            composable("backup") {
                BackupScreen(vm = vm, onNavigate = { route -> navController.navigateToRoute(route) })
            }
            composable("restore") {
                RestoreScreen(vm = vm)
            }
            composable("logs") {
                LogsScreen(vm = vm)
            }
            composable("settings") {
                SettingsScreen(vm = vm, onNavigate = { route -> navController.navigateToRoute(route) })
            }
        }
    }
    if (!connected) {
        // nothing: connection state shown via chip
    }
}

@Composable
private fun BottomNavItem(
    route: String,
    currentRoute: String,
    label: String,
    icon: ImageVector,
    navController: androidx.navigation.NavHostController,
) {
    val c = StbTheme.colors
    // NavigationBarItem is a RowScope extension in Material3; Row provides that scope.
    androidx.compose.foundation.layout.Row {
        NavigationBarItem(
            selected = currentRoute == route,
            onClick = { navController.navigateToRoute(route) },
            icon = { Icon(icon, contentDescription = label) },
            label = { Text(label, maxLines = 1) },
            colors = NavigationBarItemDefaults.colors(
                selectedIconColor = c.orangeDark,
                selectedTextColor = c.orangeDark,
                indicatorColor = c.orangeBg,
                unselectedIconColor = c.textSecondary,
                unselectedTextColor = c.textSecondary,
            ),
        )
    }
}

private fun androidx.navigation.NavHostController.navigateToRoute(route: String) {
    if (currentDestination?.route == route) return
    navigate(route) {
        launchSingleTop = true
        restoreState = true
        popUpTo(graph.startDestinationId) { saveState = true }
    }
}

@Composable
private fun IdentityMismatchDialog(
    saved: SavedDeviceEntity,
    currentFingerprint: String,
    currentModel: String,
    onReject: () -> Unit,
    onAccept: () -> Unit,
) {
    val c = StbTheme.colors
    AlertDialog(
        onDismissRequest = { onReject() },
        containerColor = c.surface,
        title = {
            Text(
                text = "Identitas Perangkat Berubah",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = c.textPrimary,
            )
        },
        text = {
            Column {
                InlineMessage(
                    text = "STB di alamat ${saved.address}:${saved.port} memiliki fingerprint berbeda dari catatan tersimpan. Pastikan ini perangkat Anda sendiri.",
                    type = MessageType.WARNING,
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    text = "Tersimpan:",
                    style = MaterialTheme.typography.labelMedium,
                    color = c.textSecondary,
                )
                Text(
                    text = "${saved.model} • ${saved.fingerprint}",
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    color = c.textPrimary,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Sekarang:",
                    style = MaterialTheme.typography.labelMedium,
                    color = c.textSecondary,
                )
                Text(
                    text = "$currentModel • $currentFingerprint",
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    color = c.textPrimary,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onReject) {
                Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Putuskan")
            }
        },
        dismissButton = {
            TextButton(onClick = onAccept) {
                Text("Tetap Lanjut")
            }
        },
    )
}
