package com.masar.organizer.ui

import android.app.Application
import android.net.Uri
import android.os.Build
import android.os.Environment
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.masar.organizer.core.ActionExecutor
import com.masar.organizer.core.AppLockManager
import com.masar.organizer.core.Deduplicator
import com.masar.organizer.core.DefaultAndroidExclusions
import com.masar.organizer.core.DeletionMode
import com.masar.organizer.core.DuplicateGroup
import com.masar.organizer.core.ExecutionLogEntry
import com.masar.organizer.core.FileCategory
import com.masar.organizer.core.FileRecord
import com.masar.organizer.core.FileScanner
import com.masar.organizer.core.FolderStructure
import com.masar.organizer.core.ImageQualityAnalyzer
import com.masar.organizer.core.ImageQualityReport
import com.masar.organizer.core.KeepRule
import com.masar.organizer.core.MediaStoreScanner
import com.masar.organizer.core.PlannedAction
import com.masar.organizer.core.ScanProgress
import com.masar.organizer.core.AfterCompressAction
import com.masar.organizer.core.OutputLocation
import com.masar.organizer.core.VideoCompressionPreset
import com.masar.organizer.core.VideoCompressionResult
import com.masar.organizer.core.VideoCompressor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

enum class ScanState { IDLE, SCANNING, PAUSED, COMPLETED, CANCELLED }

enum class JobState { PENDING, RUNNING, DONE, FAILED }

data class VideoJob(
    val id: String,
    val uri: Uri,
    val name: String,
    val sizeBytes: Long,
    val sourcePath: String?,
    val state: JobState = JobState.PENDING,
    val result: VideoCompressionResult? = null,
    val error: String? = null,
    val originalMovedTo: String? = null,
    val noteKey: String? = null
)

class OrganizerViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    @Suppress("DEPRECATION")
    private val externalRoot: File = Environment.getExternalStorageDirectory()
    private val trashFolder: File = File(externalRoot, ".MasarTrash")

    private val _language = MutableStateFlow(AppLanguage.AR)
    val language: StateFlow<AppLanguage> = _language.asStateFlow()

    private val _darkTheme = MutableStateFlow(true)
    val darkTheme: StateFlow<Boolean> = _darkTheme.asStateFlow()

    private val _selectedFolders = MutableStateFlow(
        listOf(
            File(externalRoot, "Download").path,
            File(externalRoot, "DCIM").path,
            File(externalRoot, "Pictures").path,
            File(externalRoot, "Documents").path,
            File(externalRoot, "Movies").path,
            File(externalRoot, "Music").path
        )
    )
    val selectedFolders: StateFlow<List<String>> = _selectedFolders.asStateFlow()

    private val _activeFolders = MutableStateFlow<Set<String>>(_selectedFolders.value.toSet())
    val activeFolders: StateFlow<Set<String>> = _activeFolders.asStateFlow()

    private val _exclusions = MutableStateFlow(DefaultAndroidExclusions.items)
    val exclusions: StateFlow<List<String>> = _exclusions.asStateFlow()

    private val _destinationRoot = MutableStateFlow(File(externalRoot, "MasarOrganized").path)
    val destinationRoot: StateFlow<String> = _destinationRoot.asStateFlow()

    private val _folderStructure = MutableStateFlow(FolderStructure.BY_CATEGORY)
    val folderStructure: StateFlow<FolderStructure> = _folderStructure.asStateFlow()

    private val _keepRule = MutableStateFlow(KeepRule.OLDEST)
    val keepRule: StateFlow<KeepRule> = _keepRule.asStateFlow()

    private val _dryRun = MutableStateFlow(true)
    val dryRun: StateFlow<Boolean> = _dryRun.asStateFlow()

    private val _deletionMode = MutableStateFlow(DeletionMode.TRASH_BIN)
    val deletionMode: StateFlow<DeletionMode> = _deletionMode.asStateFlow()

    private val _scanState = MutableStateFlow(ScanState.IDLE)
    val scanState: StateFlow<ScanState> = _scanState.asStateFlow()

    private val _scanProgress = MutableStateFlow(ScanProgress())
    val scanProgress: StateFlow<ScanProgress> = _scanProgress.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private val _files = MutableStateFlow<List<FileRecord>>(emptyList())
    val files: StateFlow<List<FileRecord>> = _files.asStateFlow()

    private val _duplicates = MutableStateFlow<List<DuplicateGroup>>(emptyList())
    val duplicates: StateFlow<List<DuplicateGroup>> = _duplicates.asStateFlow()

    private val _qualityReports = MutableStateFlow<List<ImageQualityReport>>(emptyList())
    val qualityReports: StateFlow<List<ImageQualityReport>> = _qualityReports.asStateFlow()

    private val _actions = MutableStateFlow<List<PlannedAction>>(emptyList())
    val actions: StateFlow<List<PlannedAction>> = _actions.asStateFlow()

    private val _logs = MutableStateFlow<List<ExecutionLogEntry>>(emptyList())
    val logs: StateFlow<List<ExecutionLogEntry>> = _logs.asStateFlow()

    // Video Compression state (queue)
    private val _queue = MutableStateFlow<List<VideoJob>>(emptyList())
    val queue: StateFlow<List<VideoJob>> = _queue.asStateFlow()

    private val _compressionPreset = MutableStateFlow(VideoCompressionPreset.BALANCED_720P)
    val compressionPreset: StateFlow<VideoCompressionPreset> = _compressionPreset.asStateFlow()

    private val _removeAudio = MutableStateFlow(false)
    val removeAudio: StateFlow<Boolean> = _removeAudio.asStateFlow()

    private val _outputLocation = MutableStateFlow(OutputLocation.MOVIES_FOLDER)
    val outputLocation: StateFlow<OutputLocation> = _outputLocation.asStateFlow()

    private val _afterAction = MutableStateFlow(AfterCompressAction.KEEP_ORIGINAL)
    val afterAction: StateFlow<AfterCompressAction> = _afterAction.asStateFlow()

    private val _isCompressing = MutableStateFlow(false)
    val isCompressing: StateFlow<Boolean> = _isCompressing.asStateFlow()

    private val _compressionProgress = MutableStateFlow(0)
    val compressionProgress: StateFlow<Int> = _compressionProgress.asStateFlow()

    // PIN App Lock & Private Vault state
    private val _hasPin = MutableStateFlow(AppLockManager.hasPin(appContext))
    val hasPin: StateFlow<Boolean> = _hasPin.asStateFlow()

    private val _isLocked = MutableStateFlow(AppLockManager.isLockOnLaunch(appContext))
    val isLocked: StateFlow<Boolean> = _isLocked.asStateFlow()

    private val _lockOnLaunch = MutableStateFlow(AppLockManager.isLockOnLaunch(appContext))
    val lockOnLaunch: StateFlow<Boolean> = _lockOnLaunch.asStateFlow()

    private val _lockOnDelete = MutableStateFlow(AppLockManager.isLockOnDelete(appContext))
    val lockOnDelete: StateFlow<Boolean> = _lockOnDelete.asStateFlow()

    private val _vaultFiles = MutableStateFlow<List<File>>(AppLockManager.listVaultFiles(appContext))
    val vaultFiles: StateFlow<List<File>> = _vaultFiles.asStateFlow()

    private val _manualOverrides = MutableStateFlow<Map<String, String>>(emptyMap())

    private var scanner: FileScanner? = null
    private var cancelCompressionFn: (() -> Unit)? = null

    fun clearStatusMessage() {
        _statusMessage.value = null
    }

    fun toggleLanguage() {
        _language.value = if (_language.value == AppLanguage.AR) AppLanguage.EN else AppLanguage.AR
    }

    fun toggleTheme() {
        _darkTheme.value = !_darkTheme.value
    }

    fun toggleFolderSelection(path: String) {
        val current = _activeFolders.value.toMutableSet()
        if (current.contains(path)) current.remove(path) else current.add(path)
        _activeFolders.value = current
    }

    fun addCustomFolder(path: String) {
        val trimmed = path.trim()
        if (trimmed.isEmpty()) return
        if (!_selectedFolders.value.contains(trimmed)) {
            _selectedFolders.value = _selectedFolders.value + trimmed
        }
        _activeFolders.value = _activeFolders.value + trimmed
    }

    fun addExclusion(rule: String) {
        val trimmed = rule.trim()
        if (trimmed.isNotEmpty() && !_exclusions.value.contains(trimmed)) {
            _exclusions.value = _exclusions.value + trimmed
        }
    }

    fun removeExclusion(rule: String) {
        _exclusions.value = _exclusions.value - rule
    }

    fun setDestinationRoot(path: String) {
        _destinationRoot.value = path
    }

    fun setKeepRule(rule: KeepRule) {
        _keepRule.value = rule
        recomputeDuplicates()
    }

    fun overrideDuplicateMaster(sha256: String, fileId: String) {
        _manualOverrides.value = _manualOverrides.value + (sha256 to fileId)
        recomputeDuplicates()
    }

    fun setDryRun(enabled: Boolean) {
        _dryRun.value = enabled
    }

    fun setDeletionMode(mode: DeletionMode) {
        _deletionMode.value = mode
        _actions.value = _actions.value.map { it.copy(deletionMode = mode) }
    }

    fun startScan() {
        val roots = _activeFolders.value.map { File(it) }
        val engine = FileScanner(_exclusions.value)
        scanner = engine
        _scanState.value = ScanState.SCANNING
        _statusMessage.value = null

        viewModelScope.launch {
            val exclSet = _exclusions.value.map { it.lowercase() }.toSet()
            val directFiles = withContext(Dispatchers.IO) {
                if (roots.isNotEmpty()) {
                    engine.scan(roots) { progress ->
                        _scanProgress.value = progress
                    }
                } else emptyList()
            }

            if (_scanState.value == ScanState.CANCELLED) return@launch

            // Merge with MediaStore discovery so photos, videos, and audio are found even without All-Files permission
            val mediaFiles = withContext(Dispatchers.IO) {
                MediaStoreScanner.queryMediaFiles(appContext, exclSet)
            }

            val mergedMap = LinkedHashMap<String, FileRecord>()
            directFiles.forEach { mergedMap[it.path] = it }
            mediaFiles.forEach { mergedMap.putIfAbsent(it.path, it) }
            val found = mergedMap.values.toList()

            _scanProgress.value = _scanProgress.value.copy(
                scannedFiles = found.size,
                totalBytes = found.sumOf { it.sizeBytes },
                currentPath = ""
            )

            _files.value = found
            val dups = withContext(Dispatchers.IO) {
                Deduplicator.findDuplicates(found, _keepRule.value, null, _manualOverrides.value)
            }
            _duplicates.value = dups

            val qReports = withContext(Dispatchers.IO) {
                found.filter { it.category == FileCategory.IMAGES }
                    .take(120)
                    .mapNotNull { ImageQualityAnalyzer.inspectAndroidImage(it) }
            }
            _qualityReports.value = qReports
            _actions.value = ActionExecutor.buildActionPlan(
                records = found,
                duplicates = dups,
                qualityReports = qReports,
                destinationRoot = _destinationRoot.value,
                structure = _folderStructure.value,
                deletionMode = _deletionMode.value
            )
            _scanState.value = ScanState.COMPLETED

            if (found.isEmpty() && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && !Environment.isExternalStorageManager()) {
                _statusMessage.value = if (_language.value == AppLanguage.AR) {
                    "لم يتم العثور على ملفات. فعّل صلاحية «الوصول لجميع الملفات» بالأعلى أولاً."
                } else {
                    "No files discovered yet. Grant All Files Access above first."
                }
            }
        }
    }

    fun pauseScan() {
        scanner?.pause()
        _scanState.value = ScanState.PAUSED
    }

    fun resumeScan() {
        scanner?.resume()
        _scanState.value = ScanState.SCANNING
    }

    fun cancelScan() {
        scanner?.cancel()
        _scanState.value = ScanState.CANCELLED
    }

    private fun recomputeDuplicates() {
        val currentFiles = _files.value
        if (currentFiles.isEmpty()) return
        viewModelScope.launch {
            val dups = withContext(Dispatchers.IO) {
                Deduplicator.findDuplicates(currentFiles, _keepRule.value, null, _manualOverrides.value)
            }
            _duplicates.value = dups
            rebuildPlan()
        }
    }

    fun rebuildPlan() {
        _actions.value = ActionExecutor.buildActionPlan(
            records = _files.value,
            duplicates = _duplicates.value,
            qualityReports = _qualityReports.value,
            destinationRoot = _destinationRoot.value,
            structure = _folderStructure.value,
            deletionMode = _deletionMode.value
        )
    }

    fun toggleActionApproval(actionId: String) {
        _actions.value = _actions.value.map {
            if (it.id == actionId) it.copy(approved = !it.approved) else it
        }
    }

    fun setAllApproved(approved: Boolean) {
        _actions.value = _actions.value.map { it.copy(approved = approved) }
    }

    fun executeApproved() {
        val currentActions = _actions.value
        val isDryRun = _dryRun.value
        viewModelScope.launch {
            val newLogs = withContext(Dispatchers.IO) {
                ActionExecutor.execute(currentActions, trashFolder, dryRun = isDryRun)
            }
            _logs.value = newLogs + _logs.value
            if (!isDryRun) {
                val executedSourcePaths = newLogs.filter { !it.status.startsWith("Failed") }.map { it.sourcePath }.toSet()
                _actions.value = _actions.value.filterNot { it.approved && it.sourcePath in executedSourcePaths }
                _files.value = _files.value.filterNot { it.path in executedSourcePaths }
            }
        }
    }

    fun rollbackLog(entry: ExecutionLogEntry) {
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) { ActionExecutor.rollback(entry) }
            if (ok) {
                _logs.value = _logs.value.map {
                    if (it.id == entry.id) it.copy(rolledBack = true, status = "Rolled Back") else it
                }
            }
        }
    }

    // --- Video Compression (queue) ---

    fun addVideoToQueue(uri: Uri, displayName: String, sourcePath: String? = null) {
        if (_isCompressing.value) return
        val key = sourcePath ?: uri.toString()
        if (_queue.value.any { (it.sourcePath ?: it.uri.toString()) == key }) return
        val (size, _) = VideoCompressor.probeVideoSizeAndDuration(appContext, uri)
        val job = VideoJob(
            id = java.util.UUID.randomUUID().toString(),
            uri = uri,
            name = displayName,
            sizeBytes = size,
            sourcePath = sourcePath
        )
        _queue.value = _queue.value + job
    }

    fun selectScannedVideo(record: FileRecord) {
        addVideoToQueue(Uri.fromFile(File(record.path)), record.name, record.path)
    }

    fun removeJob(id: String) {
        if (_isCompressing.value) return
        _queue.value = _queue.value.filterNot { it.id == id }
    }

    fun clearQueue() {
        if (_isCompressing.value) return
        _queue.value = emptyList()
    }

    fun setCompressionPreset(preset: VideoCompressionPreset) {
        _compressionPreset.value = preset
    }

    fun setRemoveAudio(remove: Boolean) {
        _removeAudio.value = remove
    }

    fun setOutputLocation(loc: OutputLocation) {
        _outputLocation.value = loc
    }

    fun setAfterAction(action: AfterCompressAction) {
        _afterAction.value = action
    }

    private fun updateJob(id: String, transform: (VideoJob) -> VideoJob) {
        _queue.value = _queue.value.map { if (it.id == id) transform(it) else it }
    }

    fun startVideoCompression() {
        if (_isCompressing.value) return
        if (_queue.value.none { it.state == JobState.PENDING || it.state == JobState.FAILED }) return
        // Failed jobs are retried
        _queue.value = _queue.value.map {
            if (it.state == JobState.FAILED) it.copy(state = JobState.PENDING, error = null) else it
        }
        _isCompressing.value = true
        runNextJob()
    }

    private fun runNextJob() {
        val job = _queue.value.firstOrNull { it.state == JobState.PENDING }
        if (job == null) {
            _isCompressing.value = false
            _compressionProgress.value = 0
            cancelCompressionFn = null
            return
        }
        updateJob(job.id) { it.copy(state = JobState.RUNNING) }
        _compressionProgress.value = 0
        val sourceFile = job.sourcePath?.let { File(it) }

        cancelCompressionFn = VideoCompressor.compress(
            context = appContext,
            inputUri = job.uri,
            inputName = job.name,
            preset = _compressionPreset.value,
            removeAudio = _removeAudio.value,
            sourceDir = sourceFile?.parentFile,
            location = _outputLocation.value,
            onProgress = { pct -> _compressionProgress.value = pct },
            onSuccess = { res -> finishJob(job, sourceFile, res) },
            onError = { err ->
                updateJob(job.id) { it.copy(state = JobState.FAILED, error = err) }
                runNextJob()
            }
        )
    }

    private fun finishJob(job: VideoJob, sourceFile: File?, res: VideoCompressionResult) {
        val smaller = res.originalBytes <= 0L || res.compressedBytes < res.originalBytes
        val action = _afterAction.value
        viewModelScope.launch {
            val outcome: Pair<String?, String?> = withContext(Dispatchers.IO) {
                var movedTo: String? = null
                var note: String? = null
                if (!smaller) {
                    // Compression did not help: keep the original, drop the useless output.
                    runCatching { File(res.outputPath).delete() }
                    note = "NOT_SMALLER"
                } else if (action == AfterCompressAction.MOVE_ORIGINAL_TO_TRASH) {
                    if (sourceFile == null) {
                        note = "NO_PATH"
                    } else {
                        // Only move the original after the compressed file is confirmed on disk.
                        val out = File(res.outputPath)
                        if (out.exists() && out.length() > 0L) {
                            movedTo = ActionExecutor.moveToTrash(sourceFile, trashFolder)?.path
                            if (movedTo == null) note = "MOVE_FAILED"
                        } else {
                            note = "MOVE_FAILED"
                        }
                    }
                }
                movedTo to note
            }
            updateJob(job.id) {
                it.copy(
                    state = if (smaller) JobState.DONE else JobState.FAILED,
                    result = if (smaller) res else null,
                    error = if (smaller) null else "NOT_SMALLER",
                    originalMovedTo = outcome.first,
                    noteKey = outcome.second
                )
            }
            runNextJob()
        }
    }

    fun cancelVideoCompression() {
        cancelCompressionFn?.invoke()
        cancelCompressionFn = null
        _isCompressing.value = false
        _compressionProgress.value = 0
        _queue.value = _queue.value.map {
            if (it.state == JobState.RUNNING) it.copy(state = JobState.PENDING) else it
        }
    }

    // --- App PIN Lock & Private Vault ---

    fun savePin(pin: String): Boolean {
        val ok = AppLockManager.setPin(appContext, pin)
        _hasPin.value = AppLockManager.hasPin(appContext)
        return ok
    }

    fun disablePin() {
        AppLockManager.clearPin(appContext)
        _hasPin.value = false
        _lockOnLaunch.value = false
        _lockOnDelete.value = false
        _isLocked.value = false
    }

    fun unlockWithPin(pin: String): Boolean {
        val ok = AppLockManager.verifyPin(appContext, pin)
        if (ok) _isLocked.value = false
        return ok
    }

    fun verifyActionPin(pin: String): Boolean = AppLockManager.verifyPin(appContext, pin)

    fun lockNow() {
        if (_hasPin.value) _isLocked.value = true
    }

    fun toggleLockOnLaunch(enabled: Boolean) {
        AppLockManager.setLockOnLaunch(appContext, enabled)
        _lockOnLaunch.value = enabled
    }

    fun toggleLockOnDelete(enabled: Boolean) {
        AppLockManager.setLockOnDelete(appContext, enabled)
        _lockOnDelete.value = enabled
    }

    fun moveFileToVault(record: FileRecord): Boolean {
        val moved = AppLockManager.moveToVault(appContext, record.path) ?: return false
        _files.value = _files.value.filterNot { it.id == record.id }
        _vaultFiles.value = AppLockManager.listVaultFiles(appContext)
        return moved.exists()
    }

    fun restoreFromVault(vaultFile: File) {
        val restoreDir = File(externalRoot, "Download/MasarRestored")
        val restored = AppLockManager.restoreFromVault(vaultFile, restoreDir)
        if (restored != null) {
            _vaultFiles.value = AppLockManager.listVaultFiles(appContext)
        }
    }
}
