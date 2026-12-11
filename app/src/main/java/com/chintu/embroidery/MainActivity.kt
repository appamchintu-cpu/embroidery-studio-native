package com.chintu.embroidery

import android.graphics.Rect
import android.net.Uri
import android.os.Bundle
import android.view.ViewTreeObserver
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import com.chintu.embroidery.data.model.DesignRecord
import com.chintu.embroidery.data.model.DesignUtils
import com.chintu.embroidery.ui.components.AppHeader
import com.chintu.embroidery.ui.components.StudioBottomNavBar
import com.chintu.embroidery.ui.screens.BrowseScreen
import com.chintu.embroidery.ui.screens.DetailScreen
import com.chintu.embroidery.ui.screens.SettingsScreen
import com.chintu.embroidery.ui.screens.SetupScreen
import com.chintu.embroidery.ui.screens.SocialScreen
import com.chintu.embroidery.ui.screens.UploadEditScreen
import com.chintu.embroidery.ui.state.AppScreen
import com.chintu.embroidery.ui.state.StudioViewModel
import com.chintu.embroidery.ui.theme.EmbroideryStudioTheme
import com.chintu.embroidery.ui.theme.LocalStudioPalette
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            EmbroideryStudioRoot()
        }
    }
}

@Composable
private fun EmbroideryStudioRoot(vm: StudioViewModel = viewModel()) {
    val state by vm.uiState.collectAsState()
    val context = LocalContext.current

    LaunchedEffect(state.pendingShareIntent) {
        val shareIntent = state.pendingShareIntent ?: return@LaunchedEffect
        vm.consumeShareIntent()
        runCatching {
            context.startActivity(shareIntent)
        }.onFailure { err ->
            vm.showError("No compatible app found to open share sheet: ${err.message}")
        }
    }

    LaunchedEffect(state.pendingUpdateSettingsIntent) {
        val settingsIntent = state.pendingUpdateSettingsIntent ?: return@LaunchedEffect
        vm.consumeUpdateSettingsIntent()
        runCatching {
            context.startActivity(settingsIntent)
        }.onFailure { err ->
            vm.showError("Could not open install settings: ${err.message}")
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                vm.onAppResumed()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val folderPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            vm.onFolderPicked(uri)
        }
    }

    var pendingExportRecords by remember { mutableStateOf<List<DesignRecord>>(emptyList()) }
    val createZipLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/zip")
    ) { destUri ->
        if (destUri != null && pendingExportRecords.isNotEmpty()) {
            vm.exportDesignsZip(pendingExportRecords, destUri)
        }
        pendingExportRecords = emptyList()
    }

    var pendingImportZipUri by remember { mutableStateOf<Uri?>(null) }
    val openZipLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            pendingImportZipUri = uri
        }
    }

    val filteredSorted = remember(state.designs, state.activeCategory, state.searchQuery, state.sortOrder) {
        DesignUtils.filterAndSort(
            designs = state.designs,
            activeCategory = state.activeCategory,
            searchQuery = state.searchQuery,
            sortOrder = state.sortOrder
        )
    }
    val allCategories = remember(state.designs) {
        DesignUtils.extractCategories(state.designs)
    }

    BackHandler(
        enabled = (state.screen != AppScreen.BROWSE && state.screen != AppScreen.SETUP) ||
            state.selectedCodes.isNotEmpty()
    ) {
        when {
            state.selectedCodes.isNotEmpty() -> vm.clearSelection()
            state.screen == AppScreen.DETAIL ||
                state.screen == AppScreen.UPLOAD ||
                state.screen == AppScreen.SOCIAL ||
                state.screen == AppScreen.SETTINGS -> {
                vm.navigateTo(if (state.hasPermission) AppScreen.BROWSE else AppScreen.SETUP)
            }
        }
    }

    val keyboardOpen = rememberKeyboardOpen()

    EmbroideryStudioTheme(darkTheme = state.darkTheme) {
        val p = LocalStudioPalette.current
        Scaffold(
            containerColor = p.bg,
            topBar = {
                Column {
                    AppHeader(
                        darkTheme = state.darkTheme,
                        hasPermission = state.hasPermission,
                        hasSavedUri = state.rootTreeUri != null,
                        folderName = state.folderName,
                        skippedInvalidCount = state.skippedInvalidCount,
                        onToggleTheme = { vm.toggleTheme() },
                        onOpenSettings = { vm.navigateTo(AppScreen.SETTINGS) }
                    )
                    if (state.isBusy) {
                        LinearProgressIndicator(
                            color = p.primary,
                            trackColor = p.primarySoft,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            },
            bottomBar = {
                val showBottomNav = state.hasPermission && state.screen != AppScreen.SETTINGS && !keyboardOpen
                if (showBottomNav) {
                    StudioBottomNavBar(
                        currentScreen = state.screen,
                        onSelectBrowse = { vm.navigateTo(AppScreen.BROWSE) },
                        onSelectUpload = { vm.openUploadForm(null) },
                        onSelectSocial = { vm.navigateTo(AppScreen.SOCIAL) }
                    )
                }
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(p.bg)
                    .padding(innerPadding)
            ) {
                when (state.screen) {
                    AppScreen.SETUP -> SetupScreen(
                        onConnectFolder = { folderPickerLauncher.launch(state.rootTreeUri) }
                    )

                    AppScreen.BROWSE -> BrowseScreen(
                        designs = filteredSorted,
                        allCategories = allCategories,
                        thumbnailMap = state.thumbnailMap,
                        activeCategory = state.activeCategory,
                        searchQuery = state.searchQuery,
                        sortOrder = state.sortOrder,
                        selectedCodes = state.selectedCodes,
                        onSearchChange = vm::setSearchQuery,
                        onSelectCategory = vm::setActiveCategory,
                        onSelectSort = vm::setSortOrder,
                        onLongPressCard = vm::enterSelectionWith,
                        onTapCard = { code ->
                            if (state.selectedCodes.isNotEmpty()) {
                                vm.toggleSelection(code)
                            } else {
                                vm.openDetail(code)
                            }
                        },
                        onClearSelection = vm::clearSelection,
                        onShareInstagramSelected = vm::shareSelectedToInstagram,
                        onShareWhatsAppSelected = vm::shareSelectedToWhatsApp
                    )

                    AppScreen.UPLOAD -> UploadEditScreen(
                        editingRecord = state.editingRecord,
                        existingCategories = allCategories,
                        resolveExistingFileUri = vm::resolveFileUri,
                        onCancel = { vm.navigateTo(AppScreen.BROWSE) },
                        onSave = vm::saveDesign
                    )

                    AppScreen.SOCIAL -> SocialScreen()

                    AppScreen.DETAIL -> DetailScreen(
                        designs = filteredSorted.ifEmpty { state.designs },
                        currentCode = state.currentDetailCode ?: "",
                        loadPhotosForDetail = vm::loadPhotosForDetail,
                        onPageCodeChanged = vm::setCurrentDetailCode,
                        onBack = { vm.navigateTo(AppScreen.BROWSE) },
                        onShareInstagram = { rec -> vm.shareToInstagram(listOf(rec)) },
                        onShareGeneral = { rec -> vm.shareGeneral(listOf(rec)) },
                        onExportSingleZip = { rec ->
                            pendingExportRecords = listOf(rec)
                            createZipLauncher.launch("embroidery-${rec.code}.zip")
                        },
                        onEdit = { rec -> vm.openUploadForm(rec) },
                        onDelete = { rec -> vm.deleteDesign(rec.code) }
                    )

                    AppScreen.SETTINGS -> SettingsScreen(
                        hasPermission = state.hasPermission,
                        statusBanner = state.statusBanner,
                        updateState = state.updateState,
                        onClose = {
                            vm.clearBanner()
                            vm.navigateTo(if (state.hasPermission) AppScreen.BROWSE else AppScreen.SETUP)
                        },
                        onChangeFolder = { folderPickerLauncher.launch(state.rootTreeUri) },
                        onRescan = { vm.rescanFolder(showSpinner = true) },
                        onExportAllZip = {
                            if (state.designs.isNotEmpty()) {
                                val stamp = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
                                pendingExportRecords = state.designs
                                createZipLauncher.launch("embroidery-catalog-$stamp.zip")
                            }
                        },
                        onImportZip = {
                            openZipLauncher.launch(arrayOf("application/zip", "application/x-zip-compressed", "*/*"))
                        },
                        onCheckAndUpdate = vm::onUpdateClicked
                    )
                }
            }
        }

        if (pendingImportZipUri != null) {
            AlertDialog(
                onDismissRequest = { pendingImportZipUri = null },
                containerColor = p.surface,
                titleContentColor = p.text,
                textContentColor = p.text,
                title = { Text("Import Backup ZIP") },
                text = { Text("Overwrite existing designs if codes match?") },
                confirmButton = {
                    TextButton(onClick = {
                        val uri = pendingImportZipUri
                        pendingImportZipUri = null
                        if (uri != null) vm.importBackupZip(uri, overwriteExisting = true)
                    }) {
                        Text("Overwrite", color = p.primary)
                    }
                },
                dismissButton = {
                    TextButton(onClick = {
                        val uri = pendingImportZipUri
                        pendingImportZipUri = null
                        if (uri != null) vm.importBackupZip(uri, overwriteExisting = false)
                    }) {
                        Text("Skip Existing", color = p.muted)
                    }
                }
            )
        }

        state.errorDialog?.let { message ->
            AlertDialog(
                onDismissRequest = vm::dismissError,
                containerColor = p.surface,
                titleContentColor = p.text,
                textContentColor = p.text,
                title = { Text("Notice") },
                text = { Text(message) },
                confirmButton = {
                    TextButton(onClick = vm::dismissError) {
                        Text("OK", color = p.primary)
                    }
                }
            )
        }
    }
}

@Composable
private fun rememberKeyboardOpen(): Boolean {
    val view = LocalView.current
    var isOpen by remember { mutableStateOf(false) }
    DisposableEffect(view) {
        val listener = ViewTreeObserver.OnGlobalLayoutListener {
            val rect = Rect()
            view.getWindowVisibleDisplayFrame(rect)
            val screenHeight = view.rootView.height
            val keypadHeight = screenHeight - rect.bottom
            isOpen = screenHeight > 0 && keypadHeight > screenHeight * 0.15
        }
        view.viewTreeObserver.addOnGlobalLayoutListener(listener)
        onDispose { view.viewTreeObserver.removeOnGlobalLayoutListener(listener) }
    }
    return isOpen
}
