package com.masar.organizer.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.OpenableColumns
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import com.masar.organizer.core.AfterCompressAction
import com.masar.organizer.core.Classifier
import com.masar.organizer.core.DeletionMode
import com.masar.organizer.core.FileCategory
import com.masar.organizer.core.KeepRule
import com.masar.organizer.core.OutputLocation
import com.masar.organizer.core.VideoCompressionPreset
import java.io.File

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val vm: OrganizerViewModel = viewModel()
            MasarAndroidApp(vm)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MasarAndroidApp(vm: OrganizerViewModel) {
    val lang by vm.language.collectAsState()
    val darkTheme by vm.darkTheme.collectAsState()
    val isLocked by vm.isLocked.collectAsState()
    val hasPin by vm.hasPin.collectAsState()

    val strings = if (lang == AppLanguage.AR) Translations.ar else Translations.en
    val layoutDir = if (lang == AppLanguage.AR) LayoutDirection.Rtl else LayoutDirection.Ltr

    var selectedTab by remember { mutableIntStateOf(0) }

    MasarTheme(darkTheme = darkTheme) {
        CompositionLocalProvider(LocalLayoutDirection provides layoutDir) {
            if (isLocked && hasPin) {
                LockGateScreen(vm, strings)
            } else {
                Scaffold(
                    topBar = {
                        TopAppBar(
                            title = {
                                Text(
                                    text = strings.appTitle,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    fontWeight = FontWeight.SemiBold
                                )
                            },
                            actions = {
                                if (hasPin) {
                                    IconButton(onClick = { vm.lockNow() }) {
                                        Icon(Icons.Default.Lock, contentDescription = "Lock")
                                    }
                                }
                                IconButton(onClick = { vm.toggleLanguage() }) {
                                    Icon(Icons.Default.Language, contentDescription = "Language")
                                }
                                IconButton(onClick = { vm.toggleTheme() }) {
                                    Icon(
                                        if (darkTheme) Icons.Default.LightMode else Icons.Default.DarkMode,
                                        contentDescription = "Theme"
                                    )
                                }
                            }
                        )
                    },
                    bottomBar = {
                        NavigationBar {
                            NavigationBarItem(
                                selected = selectedTab == 0,
                                onClick = { selectedTab = 0 },
                                icon = { Icon(Icons.Default.Storage, contentDescription = null) },
                                label = { Text(strings.tabScan, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                            )
                            NavigationBarItem(
                                selected = selectedTab == 1,
                                onClick = { selectedTab = 1 },
                                icon = { Icon(Icons.Default.Folder, contentDescription = null) },
                                label = { Text(strings.tabFiles, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                            )
                            NavigationBarItem(
                                selected = selectedTab == 2,
                                onClick = { selectedTab = 2 },
                                icon = { Icon(Icons.Default.Movie, contentDescription = null) },
                                label = { Text(strings.tabCompress, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                            )
                            NavigationBarItem(
                                selected = selectedTab == 3,
                                onClick = { selectedTab = 3 },
                                icon = { Icon(Icons.Default.Lock, contentDescription = null) },
                                label = { Text(strings.tabLock, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                            )
                            NavigationBarItem(
                                selected = selectedTab == 4,
                                onClick = { selectedTab = 4 },
                                icon = { Icon(Icons.Default.CheckCircle, contentDescription = null) },
                                label = { Text(strings.tabQueue, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                            )
                        }
                    }
                ) { innerPadding ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                            .background(MaterialTheme.colorScheme.background)
                    ) {
                        when (selectedTab) {
                            0 -> ScanScreen(vm, strings, onOpenFiles = { selectedTab = 1 }, onOpenCompress = { selectedTab = 2 })
                            1 -> FilesHubScreen(vm, strings, onCompressVideo = { rec ->
                                vm.selectScannedVideo(rec)
                                selectedTab = 2
                            })
                            2 -> VideoCompressorScreen(vm, strings)
                            3 -> AppLockVaultScreen(vm, strings)
                            4 -> ApprovalScreen(vm, strings)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LockGateScreen(vm: OrganizerViewModel, s: AppStrings) {
    var pinInput by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf(false) }

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(32.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                Icons.Default.Lock,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(56.dp)
            )
            Spacer(Modifier.height(16.dp))
            Text(s.lockScreenTitle, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(16.dp))
            OutlinedTextField(
                value = pinInput,
                onValueChange = {
                    pinInput = it.filter { ch -> ch.isDigit() }.take(8)
                    errorMsg = false
                },
                label = { Text(s.enterPinHint) },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                modifier = Modifier.fillMaxWidth()
            )
            if (errorMsg) {
                Spacer(Modifier.height(8.dp))
                Text(s.wrongPinError, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
            Spacer(Modifier.height(16.dp))
            Button(
                onClick = {
                    if (!vm.unlockWithPin(pinInput)) {
                        errorMsg = true
                        pinInput = ""
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Default.LockOpen, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(s.unlockBtn)
            }
        }
    }
}

@Composable
private fun ScanScreen(
    vm: OrganizerViewModel,
    s: AppStrings,
    onOpenFiles: () -> Unit,
    onOpenCompress: () -> Unit
) {
    val context = LocalContext.current
    val folders by vm.selectedFolders.collectAsState()
    val activeFolders by vm.activeFolders.collectAsState()
    val exclusions by vm.exclusions.collectAsState()
    val destRoot by vm.destinationRoot.collectAsState()
    val scanState by vm.scanState.collectAsState()
    val progress by vm.scanProgress.collectAsState()
    val statusMsg by vm.statusMessage.collectAsState()
    val files by vm.files.collectAsState()

    var newExclusion by remember { mutableStateOf("") }

    fun checkAllFilesAccess(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.READ_EXTERNAL_STORAGE
            ) == PackageManager.PERMISSION_GRANTED
        }
    }

    var hasAllFilesAccess by remember { mutableStateOf(checkAllFilesAccess()) }
    val lifecycleOwner = context as? LifecycleOwner
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasAllFilesAccess = checkAllFilesAccess()
            }
        }
        lifecycleOwner?.lifecycle?.addObserver(observer)
        onDispose { lifecycleOwner?.lifecycle?.removeObserver(observer) }
    }

    val mediaPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        vm.startScan()
    }

    val folderPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri: Uri? ->
        if (uri != null) {
            val docSegment = uri.lastPathSegment ?: return@rememberLauncherForActivityResult
            val parts = docSegment.split(":")
            if (parts.size == 2 && parts[0] == "primary") {
                @Suppress("DEPRECATION")
                val resolved = File(Environment.getExternalStorageDirectory(), parts[1]).path
                vm.addCustomFolder(resolved)
            } else if (parts.size == 2) {
                vm.addCustomFolder("/storage/${parts[0]}/${parts[1]}")
            }
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(12.dp))
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = if (hasAllFilesAccess) s.permissionGranted else s.grantPermissionTitle,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = if (hasAllFilesAccess) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                    )
                    if (!hasAllFilesAccess) {
                        Text(
                            text = s.grantPermissionDesc,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                                    val appIntent = Intent(
                                        Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                                        Uri.parse("package:${context.packageName}")
                                    )
                                    runCatching { context.startActivity(appIntent) }
                                        .onFailure {
                                            val fallback = Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)
                                            runCatching { context.startActivity(fallback) }
                                        }
                                } else {
                                    mediaPermLauncher.launch(
                                        arrayOf(
                                            Manifest.permission.READ_EXTERNAL_STORAGE,
                                            Manifest.permission.WRITE_EXTERNAL_STORAGE
                                        )
                                    )
                                }
                            }) {
                                Text(s.grantPermissionBtn, maxLines = 1)
                            }
                            OutlinedButton(onClick = {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    mediaPermLauncher.launch(
                                        arrayOf(
                                            Manifest.permission.READ_MEDIA_IMAGES,
                                            Manifest.permission.READ_MEDIA_VIDEO,
                                            Manifest.permission.READ_MEDIA_AUDIO
                                        )
                                    )
                                } else {
                                    mediaPermLauncher.launch(arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE))
                                }
                            }) {
                                Text(s.grantMediaBtn, maxLines = 1)
                            }
                        }
                    }
                }
            }
        }

        if (statusMsg != null) {
            item {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = statusMsg.orEmpty(),
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }
        }

        item {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(12.dp))
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { vm.startScan() },
                            enabled = scanState != ScanState.SCANNING && scanState != ScanState.PAUSED
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = null)
                            Spacer(Modifier.width(4.dp))
                            Text(s.startScan)
                        }
                        if (scanState == ScanState.SCANNING) {
                            OutlinedButton(onClick = { vm.pauseScan() }) {
                                Icon(Icons.Default.Pause, contentDescription = null)
                                Text(s.pauseScan)
                            }
                        } else if (scanState == ScanState.PAUSED) {
                            OutlinedButton(onClick = { vm.resumeScan() }) {
                                Icon(Icons.Default.PlayArrow, contentDescription = null)
                                Text(s.resumeScan)
                            }
                        }
                        if (scanState == ScanState.SCANNING || scanState == ScanState.PAUSED) {
                            OutlinedButton(onClick = { vm.cancelScan() }) {
                                Text(s.cancelScan)
                            }
                        }
                    }

                    if (scanState == ScanState.SCANNING) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }

                    Text(
                        text = "${s.scannedLabel}: ${progress.scannedFiles} (${Classifier.formatBytes(progress.totalBytes)}) · " +
                            "${s.skippedLabel}: ${progress.excludedSkipped} · " +
                            "${s.elapsedLabel}: ${progress.elapsedMs / 1000}s",
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace
                    )
                    if (progress.currentPath.isNotEmpty()) {
                        Text(
                            text = progress.currentPath,
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    if (files.isNotEmpty()) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = onOpenFiles) {
                                Text("${s.tabFiles} (${files.size})")
                            }
                            OutlinedButton(onClick = onOpenCompress) {
                                Text("${s.tabCompress} (${files.count { it.category == FileCategory.VIDEOS }})")
                            }
                        }
                    }
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(s.storageRoots, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                TextButton(onClick = { runCatching { folderPicker.launch(null) } }) {
                    Text("+ ${s.addBtn}")
                }
            }
        }

        items(folders) { folder ->
            val checked = activeFolders.contains(folder)
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(10.dp))
                    .clickable { vm.toggleFolderSelection(folder) }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(checked = checked, onCheckedChange = { vm.toggleFolderSelection(folder) })
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = folder,
                        fontFamily = FontFamily.Monospace,
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        item {
            OutlinedTextField(
                value = destRoot,
                onValueChange = { vm.setDestinationRoot(it) },
                label = { Text(s.destinationLabel) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }

        item {
            Text(s.exclusionsTitle, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = newExclusion,
                    onValueChange = { newExclusion = it },
                    placeholder = { Text(s.addExclusionHint) },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                Button(onClick = {
                    vm.addExclusion(newExclusion)
                    newExclusion = ""
                }) {
                    Text(s.addBtn)
                }
            }
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                items(exclusions) { excl ->
                    FilterChip(
                        selected = true,
                        onClick = { vm.removeExclusion(excl) },
                        label = { Text(excl, maxLines = 1) },
                        trailingIcon = { Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(14.dp)) }
                    )
                }
            }
        }
    }
}

@Composable
private fun FilesHubScreen(
    vm: OrganizerViewModel,
    s: AppStrings,
    onCompressVideo: (com.masar.organizer.core.FileRecord) -> Unit
) {
    var subTab by remember { mutableIntStateOf(0) }
    val files by vm.files.collectAsState()
    val duplicates by vm.duplicates.collectAsState()
    val qualityReports by vm.qualityReports.collectAsState()

    Column(modifier = Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = subTab == 0,
                onClick = { subTab = 0 },
                label = { Text("${s.subCategories} (${files.size})") }
            )
            FilterChip(
                selected = subTab == 1,
                onClick = { subTab = 1 },
                label = { Text("${s.subDuplicates} (${duplicates.size})") }
            )
            FilterChip(
                selected = subTab == 2,
                onClick = { subTab = 2 },
                label = { Text("${s.subQuality} (${qualityReports.count { it.isFlagged }})") }
            )
        }

        when (subTab) {
            0 -> CategoriesPane(vm, s, onCompressVideo)
            1 -> DuplicatesPane(vm, s)
            else -> QualityPane(vm, s)
        }
    }
}

@Composable
private fun CategoriesPane(
    vm: OrganizerViewModel,
    s: AppStrings,
    onCompressVideo: (com.masar.organizer.core.FileRecord) -> Unit
) {
    val files by vm.files.collectAsState()
    var filterCat by remember { mutableStateOf<FileCategory?>(null) }
    val filtered = remember(files, filterCat) {
        if (filterCat == null) files else files.filter { it.category == filterCat }
    }

    if (files.isEmpty()) {
        Text(s.emptyFilesHint, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        return
    }

    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            FilterChip(
                selected = filterCat == null,
                onClick = { filterCat = null },
                label = { Text("${files.size}") }
            )
        }
        items(FileCategory.entries) { cat ->
            val count = files.count { it.category == cat }
            FilterChip(
                selected = filterCat == cat,
                onClick = { filterCat = cat },
                label = { Text("${s.categoryNames[cat]} ($count)") }
            )
        }
    }

    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items(filtered, key = { it.id }) { file ->
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(10.dp))
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(
                            text = file.name,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = Classifier.formatBytes(file.sizeBytes),
                            fontFamily = FontFamily.Monospace,
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                    Text(
                        text = "${s.categoryNames[file.category]} · ${file.path}",
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = FontFamily.Monospace,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (file.category == FileCategory.VIDEOS) {
                            TextButton(onClick = { onCompressVideo(file) }) {
                                Text(s.tabCompress)
                            }
                        }
                        TextButton(onClick = { vm.moveFileToVault(file) }) {
                            Text(s.moveToVaultBtn)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DuplicatesPane(vm: OrganizerViewModel, s: AppStrings) {
    val groups by vm.duplicates.collectAsState()
    val keepRule by vm.keepRule.collectAsState()

    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(KeepRule.entries) { rule ->
            FilterChip(
                selected = keepRule == rule,
                onClick = { vm.setKeepRule(rule) },
                label = { Text(rule.name) }
            )
        }
    }

    if (groups.isEmpty()) {
        Text(s.emptyDuplicatesHint, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        return
    }

    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        items(groups, key = { it.sha256 }) { grp ->
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(12.dp))
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "SHA-256: ${grp.sha256.take(14)}... · ${Classifier.formatBytes(grp.sizeBytes)}",
                        style = MaterialTheme.typography.labelMedium,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "${s.masterCopy}: ${grp.keptFile.path}",
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    HorizontalDivider()
                    grp.candidates.forEach { cand ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${s.duplicateCandidate}: ${cand.path}",
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.weight(1f),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            TextButton(onClick = { vm.overrideDuplicateMaster(grp.sha256, cand.id) }) {
                                Text(s.keepThisCopy)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun QualityPane(vm: OrganizerViewModel, s: AppStrings) {
    val reports by vm.qualityReports.collectAsState()
    var flaggedOnly by remember { mutableStateOf(true) }
    val visible = remember(reports, flaggedOnly) {
        if (flaggedOnly) reports.filter { it.isFlagged } else reports
    }

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(
            selected = flaggedOnly,
            onClick = { flaggedOnly = true },
            label = { Text("${s.flaggedOnly} (${reports.count { it.isFlagged }})") }
        )
        FilterChip(
            selected = !flaggedOnly,
            onClick = { flaggedOnly = false },
            label = { Text("${s.allImages} (${reports.size})") }
        )
    }

    if (visible.isEmpty()) {
        Text(s.emptyQualityHint, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        return
    }

    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        items(visible, key = { it.file.id }) { rep ->
            val bmp = remember(rep.file.path) {
                runCatching {
                    val opts = BitmapFactory.Options().apply { inSampleSize = 4 }
                    BitmapFactory.decodeFile(rep.file.path, opts)
                }.getOrNull()
            }
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(12.dp))
            ) {
                Row(modifier = Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (bmp != null) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = rep.file.name,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(72.dp)
                                .clip(RoundedCornerShape(8.dp))
                        )
                    }
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(rep.file.name, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            text = "${rep.width}x${rep.height} · ${s.sharpnessLabel}: ${rep.sharpnessScore} · ${Classifier.formatBytes(rep.file.sizeBytes)}",
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace
                        )
                        if (rep.reasons.isNotEmpty()) {
                            Text(
                                text = rep.reasons.joinToString(" · "),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun VideoCompressorScreen(vm: OrganizerViewModel, s: AppStrings) {
    val context = LocalContext.current
    val lang by vm.language.collectAsState()
    val files by vm.files.collectAsState()
    val queue by vm.queue.collectAsState()
    val preset by vm.compressionPreset.collectAsState()
    val removeAudio by vm.removeAudio.collectAsState()
    val outputLocation by vm.outputLocation.collectAsState()
    val afterAction by vm.afterAction.collectAsState()
    val isCompressing by vm.isCompressing.collectAsState()
    val progressPct by vm.compressionProgress.collectAsState()

    val scannedVideos = remember(files) { files.filter { it.category == FileCategory.VIDEOS } }
    val canStart = queue.any { it.state == JobState.PENDING || it.state == JobState.FAILED }

    // Keep the screen on while compressing so the process is not suspended mid-way.
    val hostView = LocalView.current
    DisposableEffect(isCompressing) {
        hostView.keepScreenOn = isCompressing
        onDispose { hostView.keepScreenOn = false }
    }

    val videoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.GetMultipleContents()
    ) { uris: List<Uri> ->
        uris.forEach { uri ->
            var displayName = "video.mp4"
            runCatching {
                context.contentResolver.query(uri, null, null, null, null)?.use { c ->
                    val nameIdx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (c.moveToFirst() && nameIdx >= 0) {
                        displayName = c.getString(nameIdx) ?: displayName
                    }
                }
            }
            vm.addVideoToQueue(uri, displayName)
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text(s.compressTitle, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(6.dp))
            Button(
                onClick = { videoPicker.launch("video/*") },
                enabled = !isCompressing,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Default.Movie, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(s.addVideosBtn)
            }
        }

        if (queue.isNotEmpty()) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "${s.queueTitle} (${queue.size})",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    TextButton(onClick = { vm.clearQueue() }, enabled = !isCompressing) {
                        Text(s.clearQueueBtn)
                    }
                }
            }
            items(queue, key = { it.id }) { job ->
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(10.dp))
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(job.name, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                val statusText = when (job.state) {
                                    JobState.PENDING -> s.jobPending
                                    JobState.RUNNING -> "${s.jobRunning} $progressPct%"
                                    JobState.DONE -> s.jobDone
                                    JobState.FAILED -> s.jobFailed
                                }
                                val sizeText = if (job.sizeBytes > 0L) " · ${Classifier.formatBytes(job.sizeBytes)}" else ""
                                Text(
                                    text = statusText + sizeText,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                            if (!isCompressing) {
                                IconButton(onClick = { vm.removeJob(job.id) }) {
                                    Icon(Icons.Default.Close, contentDescription = s.removeItemDesc)
                                }
                            }
                        }
                        if (job.state == JobState.RUNNING) {
                            LinearProgressIndicator(
                                progress = { progressPct / 100f },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        val res = job.result
                        if (res != null) {
                            Text(
                                text = "${s.savedLabel}: ${res.savedPercent}% · ${Classifier.formatBytes(res.originalBytes)} → ${Classifier.formatBytes(res.compressedBytes)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary,
                                fontFamily = FontFamily.Monospace
                            )
                            Text(
                                text = "${s.outputSavedAt} ${res.outputPath}",
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                        if (job.originalMovedTo != null) {
                            Text(
                                text = "${s.originalMovedNote} ${job.originalMovedTo}",
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                        val noteText = when (job.noteKey) {
                            "NOT_SMALLER" -> s.noteNotSmaller
                            "NO_PATH" -> s.noteNoPath
                            "MOVE_FAILED" -> s.noteMoveFailed
                            else -> null
                        }
                        if (noteText != null) {
                            Text(
                                text = noteText,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                        if (job.state == JobState.FAILED && job.error != null && job.error != "NOT_SMALLER") {
                            Text(
                                text = job.error,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }

            item {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(12.dp))
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(s.presetLabel, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            VideoCompressionPreset.entries.forEach { p ->
                                FilterChip(
                                    selected = preset == p,
                                    onClick = { if (!isCompressing) vm.setCompressionPreset(p) },
                                    label = { Text(if (lang == AppLanguage.AR) p.labelAr else p.labelEn) },
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(s.removeAudioLabel, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                            Switch(checked = removeAudio, onCheckedChange = { if (!isCompressing) vm.setRemoveAudio(it) })
                        }

                        Text(s.outputLocationLabel, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                        FilterChip(
                            selected = outputLocation == OutputLocation.MOVIES_FOLDER,
                            onClick = { if (!isCompressing) vm.setOutputLocation(OutputLocation.MOVIES_FOLDER) },
                            label = { Text(s.locMoviesOpt) },
                            modifier = Modifier.fillMaxWidth()
                        )
                        FilterChip(
                            selected = outputLocation == OutputLocation.NEXT_TO_ORIGINAL,
                            onClick = { if (!isCompressing) vm.setOutputLocation(OutputLocation.NEXT_TO_ORIGINAL) },
                            label = { Text(s.locNextToOriginalOpt) },
                            modifier = Modifier.fillMaxWidth()
                        )

                        Text(s.afterActionLabel, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                        FilterChip(
                            selected = afterAction == AfterCompressAction.KEEP_ORIGINAL,
                            onClick = { if (!isCompressing) vm.setAfterAction(AfterCompressAction.KEEP_ORIGINAL) },
                            label = { Text(s.keepOriginalOpt) },
                            modifier = Modifier.fillMaxWidth()
                        )
                        FilterChip(
                            selected = afterAction == AfterCompressAction.MOVE_ORIGINAL_TO_TRASH,
                            onClick = { if (!isCompressing) vm.setAfterAction(AfterCompressAction.MOVE_ORIGINAL_TO_TRASH) },
                            label = { Text(s.trashOriginalOpt) },
                            modifier = Modifier.fillMaxWidth()
                        )
                        if (afterAction == AfterCompressAction.MOVE_ORIGINAL_TO_TRASH) {
                            Text(s.trashOriginalHint, style = MaterialTheme.typography.labelSmall)
                        }

                        if (isCompressing) {
                            OutlinedButton(onClick = { vm.cancelVideoCompression() }, modifier = Modifier.fillMaxWidth()) {
                                Text(s.cancelScan)
                            }
                        } else {
                            Button(
                                onClick = { vm.startVideoCompression() },
                                enabled = canStart,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Default.PlayArrow, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text(s.startCompressBtn)
                            }
                        }
                    }
                }
            }
        }

        if (scannedVideos.isNotEmpty()) {
            item {
                Text(s.selectFromScanned, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            }
            items(scannedVideos, key = { it.id }) { vid ->
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(10.dp))
                        .clickable { if (!isCompressing) vm.selectScannedVideo(vid) }
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(vid.name, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(vid.path, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Text(
                            text = Classifier.formatBytes(vid.sizeBytes),
                            fontFamily = FontFamily.Monospace,
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AppLockVaultScreen(vm: OrganizerViewModel, s: AppStrings) {
    val hasPin by vm.hasPin.collectAsState()
    val lockOnLaunch by vm.lockOnLaunch.collectAsState()
    val lockOnDelete by vm.lockOnDelete.collectAsState()
    val vaultFiles by vm.vaultFiles.collectAsState()

    var pinDraft by remember { mutableStateOf("") }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(12.dp))
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(s.setPinTitle, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    OutlinedTextField(
                        value = pinDraft,
                        onValueChange = { pinDraft = it.filter { ch -> ch.isDigit() }.take(8) },
                        label = { Text(s.newPinHint) },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                if (vm.savePin(pinDraft)) pinDraft = ""
                            },
                            enabled = pinDraft.length >= 4
                        ) {
                            Text(s.savePinBtn)
                        }
                        if (hasPin) {
                            OutlinedButton(onClick = { vm.disablePin() }) {
                                Text(s.disablePinBtn)
                            }
                            OutlinedButton(onClick = { vm.lockNow() }) {
                                Icon(Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(s.lockNowBtn)
                            }
                        }
                    }

                    HorizontalDivider()

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(s.lockOnLaunchLabel, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                        Switch(
                            checked = lockOnLaunch,
                            enabled = hasPin,
                            onCheckedChange = { vm.toggleLockOnLaunch(it) }
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(s.lockOnDeleteLabel, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                        Switch(
                            checked = lockOnDelete,
                            enabled = hasPin,
                            onCheckedChange = { vm.toggleLockOnDelete(it) }
                        )
                    }
                }
            }
        }

        item {
            Text(s.vaultTitle, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text(s.vaultDesc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }

        if (vaultFiles.isEmpty()) {
            item {
                Text(s.emptyVaultHint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            items(vaultFiles, key = { it.path }) { vFile ->
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(10.dp))
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(vFile.name, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(Classifier.formatBytes(vFile.length()), style = MaterialTheme.typography.labelSmall, fontFamily = FontFamily.Monospace)
                        }
                        TextButton(onClick = { vm.restoreFromVault(vFile) }) {
                            Text(s.restoreBtn)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ApprovalScreen(vm: OrganizerViewModel, s: AppStrings) {
    val actions by vm.actions.collectAsState()
    val logs by vm.logs.collectAsState()
    val dryRun by vm.dryRun.collectAsState()
    val deletionMode by vm.deletionMode.collectAsState()
    val lockOnDelete by vm.lockOnDelete.collectAsState()

    var permanentConsent by remember { mutableStateOf(false) }
    var showConfirmModal by remember { mutableStateOf(false) }
    var confirmPin by remember { mutableStateOf("") }
    var pinError by remember { mutableStateOf(false) }

    val approvedCount = actions.count { it.approved && !it.rejected }
    val approvedBytes = actions.filter { it.approved && !it.rejected }.sumOf { it.sizeBytes }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(12.dp))
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(s.zeroUnapprovedNote, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(s.dryRunLabel, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                        Switch(checked = dryRun, onCheckedChange = { vm.setDryRun(it) })
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = permanentConsent,
                            onCheckedChange = { checked ->
                                permanentConsent = checked
                                vm.setDeletionMode(if (checked) DeletionMode.PERMANENT else DeletionMode.TRASH_BIN)
                            }
                        )
                        Text(
                            text = if (deletionMode == DeletionMode.TRASH_BIN) s.trashDefaultLabel else s.permanentWarning,
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { vm.setAllApproved(true) }) { Text(s.approveAll) }
                        OutlinedButton(onClick = { vm.setAllApproved(false) }) { Text(s.clearApprovals) }
                        Button(
                            onClick = {
                                confirmPin = ""
                                pinError = false
                                showConfirmModal = true
                            },
                            enabled = approvedCount > 0
                        ) {
                            Text("${if (dryRun) s.simulateDryRun else s.executeApproved} ($approvedCount)")
                        }
                    }
                }
            }
        }

        if (actions.isEmpty()) {
            item {
                Text(s.emptyQueue, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            items(actions, key = { it.id }) { act ->
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(10.dp))
                        .clickable { vm.toggleActionApproval(act.id) }
                ) {
                    Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = act.approved, onCheckedChange = { vm.toggleActionApproval(act.id) })
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "${s.actionNames[act.actionType]} · ${Classifier.formatBytes(act.sizeBytes)}",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(act.sourcePath, style = MaterialTheme.typography.labelSmall, fontFamily = FontFamily.Monospace, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                text = act.targetPath ?: s.trashDefaultLabel,
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = FontFamily.Monospace,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        if (logs.isNotEmpty()) {
            item {
                Text(s.logTitle, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            }
            items(logs, key = { it.id }) { entry ->
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(10.dp))
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("${s.actionNames[entry.actionType]} · ${entry.status}", style = MaterialTheme.typography.labelMedium)
                            Text(entry.sourcePath, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        if (entry.reversible && !entry.rolledBack && !entry.dryRun) {
                            TextButton(onClick = { vm.rollbackLog(entry) }) {
                                Text(s.undoBtn)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showConfirmModal) {
        AlertDialog(
            onDismissRequest = { showConfirmModal = false },
            icon = { Icon(Icons.Default.Warning, contentDescription = null) },
            title = { Text(s.confirmTitle) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "${if (dryRun) s.dryRunLabel else s.executeApproved}\n" +
                            "$approvedCount files · ${Classifier.formatBytes(approvedBytes)}"
                    )
                    if (!dryRun && lockOnDelete) {
                        OutlinedTextField(
                            value = confirmPin,
                            onValueChange = {
                                confirmPin = it.filter { ch -> ch.isDigit() }.take(8)
                                pinError = false
                            },
                            label = { Text(s.enterPinHint) },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                            modifier = Modifier.fillMaxWidth()
                        )
                        if (pinError) {
                            Text(s.wrongPinError, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (!dryRun && lockOnDelete && !vm.verifyActionPin(confirmPin)) {
                            pinError = true
                            return@Button
                        }
                        showConfirmModal = false
                        vm.executeApproved()
                    }
                ) {
                    Text(s.confirmBtn)
                }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmModal = false }) {
                    Text(s.cancelBtn)
                }
            }
        )
    }
}
