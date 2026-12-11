package com.chintu.embroidery.ui.state

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.chintu.embroidery.EmbroideryApp
import com.chintu.embroidery.data.model.DesignRecord
import com.chintu.embroidery.data.model.DesignUtils
import com.chintu.embroidery.data.model.PhotoItem
import com.chintu.embroidery.data.model.SortOrder
import com.chintu.embroidery.data.share.PreparedShare
import com.chintu.embroidery.data.update.UpdateCheckResult
import com.chintu.embroidery.data.update.UpdateInstallEvent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

enum class AppScreen {
    SETUP,
    BROWSE,
    UPLOAD,
    SOCIAL,
    DETAIL,
    SETTINGS
}

sealed interface UpdateUiState {
    data object Idle : UpdateUiState
    data object Checking : UpdateUiState
    data class UpToDate(val version: String) : UpdateUiState
    data class Downloading(val targetVersion: String, val progressPercent: Int?) : UpdateUiState
    data class WaitingUnknownSources(val targetVersion: String) : UpdateUiState
    data class Installing(val targetVersion: String) : UpdateUiState
    data class Error(val message: String) : UpdateUiState
}

data class StudioUiState(
    val darkTheme: Boolean = false,
    val rootTreeUri: Uri? = null,
    val hasPermission: Boolean = false,
    val folderName: String = "",
    val skippedInvalidCount: Int = 0,
    val screen: AppScreen = AppScreen.SETUP,
    val designs: List<DesignRecord> = emptyList(),
    val thumbnailMap: Map<String, String> = emptyMap(),
    val activeCategory: String = "All",
    val searchQuery: String = "",
    val sortOrder: SortOrder = SortOrder.NEWEST,
    val selectedCodes: Set<String> = emptySet(),
    val currentDetailCode: String? = null,
    val editingRecord: DesignRecord? = null,
    val isBusy: Boolean = false,
    val statusBanner: String? = null,
    val errorDialog: String? = null,
    val pendingShareIntent: Intent? = null,
    val updateState: UpdateUiState = UpdateUiState.Idle,
    val pendingUpdateSettingsIntent: Intent? = null
)

class StudioViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as EmbroideryApp
    private val cache = app.indexCache
    private val storage = app.safStorage
    private val zipManager = app.zipManager
    private val shareManager = app.shareManager
    private val appUpdater = app.appUpdater

    private val _uiState = MutableStateFlow(StudioUiState())
    val uiState: StateFlow<StudioUiState> = _uiState.asStateFlow()

    private val detailPhotoCache = mutableMapOf<String, Pair<String, Pair<List<PhotoItem>, List<PhotoItem>>>>()
    private var pendingDownloadedApk: File? = null
    private var pendingTargetVersion: String = ""

    init {
        viewModelScope.launch {
            com.chintu.embroidery.data.update.AppUpdater.installEvents.collect { event ->
                when (event) {
                    UpdateInstallEvent.PendingUserAction -> Unit
                    UpdateInstallEvent.Success -> {
                        pendingDownloadedApk = null
                        _uiState.update { it.copy(updateState = UpdateUiState.Idle) }
                    }
                    is UpdateInstallEvent.Failure -> {
                        pendingDownloadedApk = null
                        _uiState.update { it.copy(updateState = UpdateUiState.Error(event.message)) }
                    }
                }
            }
        }
        val isDark = cache.getThemeMode() == "dark"
        val savedUri = cache.getRootTreeUri()
        val hasEntry = storage.hasPersistedPermissionEntry(savedUri)

        _uiState.update {
            it.copy(
                darkTheme = isDark,
                rootTreeUri = savedUri,
                hasPermission = hasEntry,
                folderName = if (hasEntry) cache.getRootFolderName() else "",
                screen = if (hasEntry) AppScreen.BROWSE else AppScreen.SETUP
            )
        }

        if (savedUri != null && hasEntry) {
            viewModelScope.launch {
                val (cachedDesigns, cachedThumbs, granted) = withContext(Dispatchers.IO) {
                    Triple(
                        cache.loadCachedDesigns(),
                        cache.loadCachedThumbnails(),
                        storage.hasPersistedGrant(savedUri)
                    )
                }
                if (!granted) {
                    _uiState.update {
                        it.copy(
                            hasPermission = false,
                            folderName = "",
                            screen = AppScreen.SETUP
                        )
                    }
                    return@launch
                }
                _uiState.update {
                    it.copy(
                        designs = cachedDesigns,
                        thumbnailMap = cachedThumbs
                    )
                }
                val resolvedName = withContext(Dispatchers.IO) { storage.getFolderName(savedUri) }
                if (resolvedName != _uiState.value.folderName) {
                    cache.setRootFolderName(resolvedName)
                    _uiState.update { it.copy(folderName = resolvedName) }
                }
                rescanFolder(showSpinner = cachedDesigns.isEmpty())
            }
        }
    }

    fun toggleTheme() {
        val nextDark = !_uiState.value.darkTheme
        cache.setThemeMode(if (nextDark) "dark" else "light")
        _uiState.update { it.copy(darkTheme = nextDark) }
    }

    fun onFolderPicked(treeUri: Uri) {
        viewModelScope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    storage.persistTreePermission(treeUri)
                }
                cache.setRootTreeUri(treeUri)
                val folderName = withContext(Dispatchers.IO) { storage.getFolderName(treeUri) }
                cache.setRootFolderName(folderName)
                detailPhotoCache.clear()
                _uiState.update {
                    it.copy(
                        rootTreeUri = treeUri,
                        hasPermission = true,
                        folderName = folderName,
                        selectedCodes = emptySet(),
                        screen = AppScreen.BROWSE
                    )
                }
                rescanFolder(showSpinner = true)
            }.onFailure { err ->
                _uiState.update { it.copy(errorDialog = "Could not access folder: ${err.message}") }
            }
        }
    }

    fun rescanFolder(showSpinner: Boolean = true) {
        val treeUri = _uiState.value.rootTreeUri ?: return
        if (!_uiState.value.hasPermission) return
        viewModelScope.launch {
            if (showSpinner) {
                _uiState.update { it.copy(isBusy = true) }
            }
            runCatching {
                withContext(Dispatchers.IO) {
                    val result = storage.scanRootFolder(treeUri)
                    val thumbs = mutableMapOf<String, String>()
                    for (rec in result.records) {
                        storage.resolveThumbnailUri(treeUri, rec)?.let { uri ->
                            thumbs[rec.code] = uri.toString()
                        }
                    }
                    cache.saveCachedDesigns(result.records)
                    cache.saveCachedThumbnails(thumbs)
                    result to thumbs
                }
            }.onSuccess { (scanResult, thumbs) ->
                detailPhotoCache.clear()
                _uiState.update {
                    it.copy(
                        designs = scanResult.records,
                        thumbnailMap = thumbs,
                        skippedInvalidCount = scanResult.skippedInvalidFolders.size,
                        isBusy = false
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(isBusy = false, errorDialog = "Rescan failed: ${err.message}")
                }
            }
        }
    }

    fun navigateTo(screen: AppScreen) {
        if (!_uiState.value.hasPermission && screen != AppScreen.SETUP && screen != AppScreen.SETTINGS) {
            _uiState.update { it.copy(screen = AppScreen.SETUP) }
            return
        }
        _uiState.update {
            it.copy(
                screen = screen,
                selectedCodes = if (screen != AppScreen.BROWSE) emptySet() else it.selectedCodes,
                editingRecord = if (screen != AppScreen.UPLOAD) null else it.editingRecord,
                statusBanner = if (screen != AppScreen.SETTINGS) null else it.statusBanner
            )
        }
    }

    fun openUploadForm(record: DesignRecord? = null) {
        if (!_uiState.value.hasPermission) {
            _uiState.update { it.copy(screen = AppScreen.SETUP) }
            return
        }
        _uiState.update {
            it.copy(
                editingRecord = record,
                selectedCodes = emptySet(),
                screen = AppScreen.UPLOAD
            )
        }
    }

    fun openDetail(code: String) {
        _uiState.update {
            it.copy(
                currentDetailCode = code,
                selectedCodes = emptySet(),
                screen = AppScreen.DETAIL
            )
        }
    }

    fun setCurrentDetailCode(code: String) {
        _uiState.update { it.copy(currentDetailCode = code) }
    }

    fun setSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun setActiveCategory(category: String) {
        _uiState.update { it.copy(activeCategory = category) }
    }

    fun setSortOrder(order: SortOrder) {
        _uiState.update { it.copy(sortOrder = order) }
    }

    fun enterSelectionWith(code: String) {
        _uiState.update { it.copy(selectedCodes = it.selectedCodes + code) }
    }

    fun toggleSelection(code: String) {
        _uiState.update { state ->
            val next = if (state.selectedCodes.contains(code)) {
                state.selectedCodes - code
            } else {
                state.selectedCodes + code
            }
            state.copy(selectedCodes = next)
        }
    }

    fun clearSelection() {
        _uiState.update { it.copy(selectedCodes = emptySet()) }
    }

    fun saveDesign(
        code: String,
        name: String,
        cat1: String,
        cat2: String,
        notes: String,
        newRefUri: Uri?,
        newCompUris: List<Uri>,
        removeCompNames: List<String>,
        removeExistingRef: Boolean
    ) {
        val treeUri = _uiState.value.rootTreeUri ?: return
        val editing = _uiState.value.editingRecord
        val cleanCode = DesignUtils.sanitizeCode(code)
        val c1 = cat1.trim()
        if (cleanCode.isEmpty() || c1.isEmpty()) {
            _uiState.update { it.copy(errorDialog = "Design code and Category 1 are required.") }
            return
        }
        val hasAnyPhotoAfter = (newRefUri != null) ||
            newCompUris.isNotEmpty() ||
            (editing != null && (
                (!removeExistingRef && !editing.referenceFile.isNullOrBlank()) ||
                    editing.completedFiles.any { it !in removeCompNames }
                ))
        if (!hasAnyPhotoAfter) {
            _uiState.update { it.copy(errorDialog = "Add at least one photograph.") }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            runCatching {
                withContext(Dispatchers.IO) {
                    val saved = storage.saveDesign(
                        treeUri = treeUri,
                        code = cleanCode,
                        name = name,
                        categories = listOf(c1, cat2.trim()).filter { it.isNotEmpty() },
                        notes = notes,
                        newRefUri = newRefUri,
                        newCompUris = newCompUris,
                        existingRecord = editing,
                        removeCompNames = removeCompNames,
                        removeExistingRef = removeExistingRef
                    )
                    val thumbUri = storage.resolveThumbnailUri(treeUri, saved)?.toString()
                    saved to thumbUri
                }
            }.onSuccess { (saved, thumbUri) ->
                detailPhotoCache.remove(saved.code)
                _uiState.update { state ->
                    val updatedList = state.designs.toMutableList()
                    val idx = updatedList.indexOfFirst { it.code == saved.code }
                    if (idx >= 0) updatedList[idx] = saved else updatedList.add(0, saved)
                    cache.saveCachedDesigns(updatedList)
                    val nextThumbs = state.thumbnailMap.toMutableMap()
                    if (thumbUri != null) nextThumbs[saved.code] = thumbUri else nextThumbs.remove(saved.code)
                    cache.saveCachedThumbnails(nextThumbs)
                    state.copy(
                        designs = updatedList,
                        thumbnailMap = nextThumbs,
                        editingRecord = null,
                        isBusy = false,
                        screen = AppScreen.BROWSE
                    )
                }
            }.onFailure { err ->
                _uiState.update { it.copy(isBusy = false, errorDialog = "Save failed: ${err.message}") }
            }
        }
    }

    fun deleteDesign(code: String) {
        val treeUri = _uiState.value.rootTreeUri ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            runCatching {
                withContext(Dispatchers.IO) {
                    storage.deleteDesignFolder(treeUri, code)
                }
            }.onSuccess {
                detailPhotoCache.remove(code)
                _uiState.update { state ->
                    val remaining = state.designs.filterNot { it.code == code }
                    val nextThumbs = state.thumbnailMap - code
                    cache.saveCachedDesigns(remaining)
                    cache.saveCachedThumbnails(nextThumbs)
                    state.copy(
                        designs = remaining,
                        thumbnailMap = nextThumbs,
                        selectedCodes = state.selectedCodes - code,
                        currentDetailCode = null,
                        isBusy = false,
                        screen = AppScreen.BROWSE
                    )
                }
            }.onFailure { err ->
                _uiState.update { it.copy(isBusy = false, errorDialog = "Delete failed: ${err.message}") }
            }
        }
    }

    suspend fun loadPhotosForDetail(record: DesignRecord): Pair<List<PhotoItem>, List<PhotoItem>> {
        val cached = detailPhotoCache[record.code]
        if (cached != null && cached.first == record.updatedAt) {
            return cached.second
        }
        val treeUri = _uiState.value.rootTreeUri ?: return emptyList<PhotoItem>() to emptyList()
        val loaded = withContext(Dispatchers.IO) {
            val refItems = record.referenceFile?.let {
                storage.listPhotoItems(treeUri, record.code, listOf(it))
            } ?: emptyList()
            val compItems = storage.listPhotoItems(treeUri, record.code, record.completedFiles)
            refItems to compItems
        }
        detailPhotoCache[record.code] = record.updatedAt to loaded
        return loaded
    }

    suspend fun resolveFileUri(code: String, filename: String): Uri? {
        val treeUri = _uiState.value.rootTreeUri ?: return null
        return withContext(Dispatchers.IO) {
            storage.resolveDesignFileUri(treeUri, code, filename)
        }
    }

    fun shareSelectedToWhatsApp() {
        val list = _uiState.value.designs.filter { it.code in _uiState.value.selectedCodes }
        shareToWhatsApp(list)
    }

    fun shareSelectedToInstagram() {
        val list = _uiState.value.designs.filter { it.code in _uiState.value.selectedCodes }
        shareToInstagram(list)
    }

    fun shareToWhatsApp(records: List<DesignRecord>) {
        launchPreparedShare(records) { treeUri, recs ->
            shareManager.prepareWhatsAppShare(treeUri, recs)
        }
    }

    fun shareGeneral(records: List<DesignRecord>) {
        launchPreparedShare(records) { treeUri, recs ->
            shareManager.prepareGeneralShare(treeUri, recs)
        }
    }

    fun shareToInstagram(records: List<DesignRecord>) {
        launchPreparedShare(records) { treeUri, recs ->
            shareManager.prepareInstagramShare(treeUri, recs)
        }
    }

    private fun launchPreparedShare(
        records: List<DesignRecord>,
        prepare: (Uri, List<DesignRecord>) -> PreparedShare?
    ) {
        val treeUri = _uiState.value.rootTreeUri ?: return
        if (records.isEmpty()) return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            runCatching {
                withContext(Dispatchers.IO) {
                    prepare(treeUri, records)
                }
            }.onSuccess { prepared ->
                if (prepared == null) {
                    _uiState.update { it.copy(isBusy = false, errorDialog = "No photos found to share.") }
                    return@onSuccess
                }
                shareManager.copyToClipboardOnMain(prepared.caption)
                prepared.toastMessage?.let { msg ->
                    shareManager.showToastOnMain(msg)
                }
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        pendingShareIntent = prepared.intent
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(isBusy = false, errorDialog = "Share failed: ${err.message}")
                }
            }
        }
    }

    fun consumeShareIntent() {
        _uiState.update { it.copy(pendingShareIntent = null) }
    }

    fun showError(message: String) {
        _uiState.update { it.copy(errorDialog = message) }
    }

    fun exportDesignsZip(records: List<DesignRecord>, destZipUri: Uri) {
        val treeUri = _uiState.value.rootTreeUri ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            runCatching {
                withContext(Dispatchers.IO) {
                    zipManager.exportDesignsToZip(treeUri, records, destZipUri)
                }
            }.onSuccess { count ->
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        statusBanner = "Exported $count file(s) uncompressed into ZIP backup."
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(isBusy = false, errorDialog = "ZIP export failed: ${err.message}")
                }
            }
        }
    }

    fun importBackupZip(zipUri: Uri, overwriteExisting: Boolean) {
        val treeUri = _uiState.value.rootTreeUri ?: return
        val existingCodes = _uiState.value.designs.map { it.code }.toSet()
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            runCatching {
                withContext(Dispatchers.IO) {
                    zipManager.importZipToFolder(treeUri, zipUri, existingCodes, overwriteExisting)
                }
            }.onSuccess { result ->
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        statusBanner = "Imported ${result.importedCount} design(s)" +
                            if (result.skippedCount > 0) " (${result.skippedCount} skipped)" else "."
                    )
                }
                rescanFolder(showSpinner = true)
            }.onFailure { err ->
                _uiState.update {
                    it.copy(isBusy = false, errorDialog = "ZIP import failed: ${err.message}")
                }
            }
        }
    }

    fun dismissError() {
        _uiState.update { it.copy(errorDialog = null) }
    }

    fun clearBanner() {
        _uiState.update { it.copy(statusBanner = null) }
    }

    fun onUpdateClicked() {
        val current = _uiState.value.updateState
        if (current is UpdateUiState.Checking || current is UpdateUiState.Downloading) return

        viewModelScope.launch {
            _uiState.update { it.copy(updateState = UpdateUiState.Checking) }
            runCatching {
                val result = withContext(Dispatchers.IO) { appUpdater.checkLatestRelease() }
                when (result) {
                    is UpdateCheckResult.UpToDate -> {
                        _uiState.update {
                            it.copy(updateState = UpdateUiState.UpToDate(result.currentVersion))
                        }
                    }

                    is UpdateCheckResult.Available -> {
                        val info = result.info
                        _uiState.update {
                            it.copy(updateState = UpdateUiState.Downloading(info.version, 0))
                        }
                        val apkFile = withContext(Dispatchers.IO) {
                            appUpdater.downloadApk(info) { pct ->
                                _uiState.update {
                                    it.copy(updateState = UpdateUiState.Downloading(info.version, pct))
                                }
                            }
                        }
                        if (appUpdater.canRequestPackageInstalls()) {
                            commitApkInstall(apkFile, info.version)
                        } else {
                            pendingDownloadedApk = apkFile
                            pendingTargetVersion = info.version
                            _uiState.update {
                                it.copy(
                                    updateState = UpdateUiState.WaitingUnknownSources(info.version),
                                    pendingUpdateSettingsIntent = appUpdater.buildUnknownSourcesIntent()
                                )
                            }
                        }
                    }
                }
            }.onFailure { err ->
                val msg = when (err) {
                    is UnknownHostException, is ConnectException, is SocketTimeoutException ->
                        "No internet connection. Connect to Wi-Fi or mobile data and try again."
                    else -> err.message ?: "Update failed."
                }
                _uiState.update { it.copy(updateState = UpdateUiState.Error(msg)) }
            }
        }
    }

    fun onAppResumed() {
        val current = _uiState.value.updateState
        if (current is UpdateUiState.Installing) {
            // The standard Android installer gives no completion callback to the
            // launching app. A successful replacement creates a fresh activity;
            // returning here means the user cancelled or backed out.
            _uiState.update { it.copy(updateState = UpdateUiState.Idle) }
            return
        }
        if (current is UpdateUiState.WaitingUnknownSources) {
            val apk = pendingDownloadedApk
            if (appUpdater.canRequestPackageInstalls() && apk != null && apk.exists()) {
                viewModelScope.launch {
                    runCatching {
                        commitApkInstall(apk, pendingTargetVersion)
                    }.onFailure { err ->
                        _uiState.update {
                            it.copy(updateState = UpdateUiState.Error(err.message ?: "Install failed."))
                        }
                    }
                }
            } else {
                _uiState.update {
                    it.copy(
                        updateState = UpdateUiState.Error(
                            "Allow 'Install unknown apps' for Embroidery Studio, then tap Update again."
                        )
                    )
                }
            }
        }
    }

    fun consumeUpdateSettingsIntent() {
        _uiState.update { it.copy(pendingUpdateSettingsIntent = null) }
    }

    private suspend fun commitApkInstall(apkFile: File, targetVersion: String) {
        pendingTargetVersion = targetVersion
        _uiState.update { it.copy(updateState = UpdateUiState.Installing(targetVersion)) }
        withContext(Dispatchers.IO) {
            appUpdater.installApkWithPackageInstaller(apkFile)
        }
        pendingDownloadedApk = null
    }
}
