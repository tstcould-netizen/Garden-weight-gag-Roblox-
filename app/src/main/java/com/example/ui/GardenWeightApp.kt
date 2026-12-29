package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Calculate
import androidx.compose.material.icons.outlined.DocumentScanner
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.History
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.R
import com.example.domain.PetWeightCalculator
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.ManualScreen
import com.example.ui.screens.ScanScreen

enum class AppDestination(
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
) {
    SCAN(
        labelRes = R.string.tab_scan,
        selectedIcon = Icons.Rounded.DocumentScanner,
        unselectedIcon = Icons.Outlined.DocumentScanner,
        testTag = "nav_scan"
    ),
    MANUAL(
        labelRes = R.string.tab_manual,
        selectedIcon = Icons.Rounded.Calculate,
        unselectedIcon = Icons.Outlined.Calculate,
        testTag = "nav_manual"
    ),
    HISTORY(
        labelRes = R.string.tab_history,
        selectedIcon = Icons.Rounded.History,
        unselectedIcon = Icons.Outlined.History,
        testTag = "nav_history"
    )
}

@Suppress("DEPRECATION")
@Composable
fun GardenWeightApp(
    viewModel: GardenWeightViewModel = viewModel()
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val snackbarHostState = remember { SnackbarHostState() }

    val scanState by viewModel.scanState.collectAsStateWithLifecycle()
    val scanForm by viewModel.scanForm.collectAsStateWithLifecycle()
    val manualForm by viewModel.manualForm.collectAsStateWithLifecycle()
    val historyEntries by viewModel.historyEntries.collectAsStateWithLifecycle()

    var currentTab by rememberSaveable { mutableStateOf(AppDestination.SCAN) }

    // Return to Scan tab on system back from secondary tabs
    BackHandler(enabled = currentTab != AppDestination.SCAN) {
        currentTab = AppDestination.SCAN
    }

    LaunchedEffect(Unit) {
        viewModel.toastMessage.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            containerColor = MaterialTheme.colorScheme.background,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest
                    ) {
                        AppDestination.entries.forEach { dest ->
                            val selected = dest == currentTab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { currentTab = dest },
                                icon = {
                                    NavTabIcon(
                                        destination = dest,
                                        selected = selected,
                                        historyCount = historyEntries.size
                                    )
                                },
                                label = { Text(stringResource(dest.labelRes)) },
                                modifier = Modifier.testTag(dest.testTag)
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
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                        modifier = Modifier
                            .fillMaxHeight()
                            .windowInsetsPadding(WindowInsets(0, 0, 0, 0))
                    ) {
                        AppDestination.entries.forEach { dest ->
                            val selected = dest == currentTab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { currentTab = dest },
                                icon = {
                                    NavTabIcon(
                                        destination = dest,
                                        selected = selected,
                                        historyCount = historyEntries.size
                                    )
                                },
                                label = { Text(stringResource(dest.labelRes)) },
                                modifier = Modifier.testTag(dest.testTag)
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    when (currentTab) {
                        AppDestination.SCAN -> ScanScreen(
                            scanState = scanState,
                            scanForm = scanForm,
                            createCameraUri = { viewModel.createCameraPhotoUri(context) },
                            consumeCameraUri = { viewModel.consumePendingCameraUri() },
                            onPhotoSelected = viewModel::onPhotoSelected,
                            onRetry = viewModel::retryAnalysis,
                            onClear = viewModel::clearScan,
                            onSpeciesChange = viewModel::updateScanSpecies,
                            onWeightChange = viewModel::updateScanWeight,
                            onAgeChange = viewModel::updateScanAge,
                            onTargetAgeChange = viewModel::updateScanTargetAge,
                            onBasisChange = viewModel::updateScanBasis,
                            onSaveHistory = viewModel::saveScanToHistory,
                            onCopySummary = {
                                scanForm.result?.let { result ->
                                    val text = PetWeightCalculator.buildTradeSummary(
                                        species = scanForm.species,
                                        nickname = scanForm.nickname,
                                        rarity = scanForm.rarity,
                                        mutation = scanForm.mutationName,
                                        result = result
                                    )
                                    clipboard.setText(AnnotatedString(text))
                                    viewModel.notifyCopied()
                                }
                            }
                        )

                        AppDestination.MANUAL -> ManualScreen(
                            form = manualForm,
                            onSpeciesChange = viewModel::updateManualSpecies,
                            onWeightChange = viewModel::updateManualWeight,
                            onAgeChange = viewModel::updateManualAge,
                            onTargetAgeChange = viewModel::updateManualTargetAge,
                            onBasisChange = viewModel::updateManualBasis,
                            onPresetSelected = viewModel::applyManualPreset,
                            onSaveHistory = viewModel::saveManualToHistory,
                            onCopySummary = {
                                manualForm.result?.let { result ->
                                    val text = PetWeightCalculator.buildTradeSummary(
                                        species = manualForm.species,
                                        nickname = manualForm.nickname,
                                        rarity = manualForm.rarity,
                                        mutation = manualForm.mutationName,
                                        result = result
                                    )
                                    clipboard.setText(AnnotatedString(text))
                                    viewModel.notifyCopied()
                                }
                            }
                        )

                        AppDestination.HISTORY -> HistoryScreen(
                            entries = historyEntries,
                            onCopyEntry = { entry ->
                                val result = PetWeightCalculator.calculate(
                                    entry.currentWeightKg,
                                    entry.currentAge
                                )
                                val text = PetWeightCalculator.buildTradeSummary(
                                    species = entry.species,
                                    nickname = entry.nickname,
                                    rarity = entry.rarity,
                                    mutation = entry.mutationName,
                                    result = result
                                )
                                clipboard.setText(AnnotatedString(text))
                                viewModel.notifyCopied()
                            },
                            onOpenInManual = { entry ->
                                viewModel.loadHistoryIntoManual(entry)
                                currentTab = AppDestination.MANUAL
                            },
                            onDeleteEntry = viewModel::deleteHistoryItem,
                            onClearAll = viewModel::clearAllHistory
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun NavTabIcon(
    destination: AppDestination,
    selected: Boolean,
    historyCount: Int
) {
    val icon = if (selected) destination.selectedIcon else destination.unselectedIcon
    if (destination == AppDestination.HISTORY && historyCount > 0) {
        BadgedBox(
            badge = {
                Badge {
                    Text(if (historyCount > 99) "99+" else historyCount.toString())
                }
            }
        ) {
            Icon(imageVector = icon, contentDescription = null)
        }
    } else {
        Icon(imageVector = icon, contentDescription = null)
    }
}
