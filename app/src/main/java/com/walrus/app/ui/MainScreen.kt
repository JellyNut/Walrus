package com.walrus.app.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.StopCircle
import androidx.compose.material.icons.rounded.SystemUpdateAlt
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.walrus.app.BuildConfig
import com.walrus.app.R
import com.walrus.app.data.DownloadProgressState
import com.walrus.app.data.MediaStorageHelper
import com.walrus.app.model.AppReleaseInfo
import com.walrus.app.model.AppUpdateState
import com.walrus.app.model.DownloadFormat
import com.walrus.app.model.DownloadProgress
import com.walrus.app.model.EngineState
import com.walrus.app.model.EngineUpdateChannel
import com.walrus.app.model.PlaylistEntryItem
import com.walrus.app.model.PlaylistMetadata
import com.walrus.app.model.VideoMetadata
import com.walrus.app.model.formatDuration
import com.walrus.app.ui.theme.ThemeMode
import java.io.File
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(
    viewModel: WalrusViewModel
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current
    val focusManager = LocalFocusManager.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val snackbarHostState = remember { SnackbarHostState() }

    var showThemeSheet by remember { mutableStateOf(false) }
    var showEngineSheet by remember { mutableStateOf(false) }
    var hasDirectStorageAccess by remember {
        mutableStateOf(MediaStorageHelper.hasDirectPublicWriteAccess(context))
    }

    // Reevaluar permisos al regresar de la pantalla de Ajustes del sistema (Android 11+)
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasDirectStorageAccess = MediaStorageHelper.hasDirectPublicWriteAccess(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val legacyPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasDirectStorageAccess = granted || MediaStorageHelper.hasDirectPublicWriteAccess(context)
        if (granted) {
            viewModel.showMessage(context.getString(R.string.permission_storage_granted))
        } else {
            viewModel.showMessage(context.getString(R.string.permission_storage_denied_legacy))
        }
    }

    val manageStorageSettingsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        hasDirectStorageAccess = MediaStorageHelper.hasDirectPublicWriteAccess(context)
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (!granted) {
            viewModel.showMessage(context.getString(R.string.permission_notifications_denied))
        }
        viewModel.startDownload()
    }

    LaunchedEffect(uiState.snackbarMessage) {
        val message = uiState.snackbarMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(message)
        viewModel.consumeSnackbar()
    }

    val requestStoragePermission: () -> Unit = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val intent = Intent(
                Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                Uri.parse("package:${context.packageName}")
            )
            manageStorageSettingsLauncher.launch(intent)
        } else {
            legacyPermissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        }
    }

    val triggerDownload: () -> Unit = {
        focusManager.clearFocus()
        when {
            // En Android 9 (API 28) o inferior se exige WRITE_EXTERNAL_STORAGE antes de descargar
            Build.VERSION.SDK_INT < Build.VERSION_CODES.Q && !hasDirectStorageAccess -> {
                legacyPermissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
            }
            // En Android 13+ (API 33+) solicita POST_NOTIFICATIONS antes de iniciar el Foreground Service
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) != PackageManager.PERMISSION_GRANTED -> {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
            else -> {
                viewModel.startDownload()
            }
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        val subtitle = when (val engine = uiState.engineState) {
                            is EngineState.Initializing -> stringResource(R.string.engine_status_initializing)
                            is EngineState.Ready -> stringResource(
                                R.string.engine_status_ready,
                                engine.version ?: stringResource(R.string.engine_version_unknown),
                                stringResource(uiState.updateChannel.labelRes)
                            )
                            is EngineState.Error -> stringResource(R.string.engine_status_error)
                        }
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                actions = {
                    IconButton(onClick = { showEngineSheet = true }) {
                        if (uiState.isUpdatingEngine) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.SystemUpdateAlt,
                                contentDescription = stringResource(R.string.cd_update_engine)
                            )
                        }
                    }
                    IconButton(onClick = { showThemeSheet = true }) {
                        Icon(
                            imageVector = Icons.Rounded.Palette,
                            contentDescription = stringResource(R.string.cd_theme_appearance)
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        }
    ) { innerPadding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding()
        ) {
            val density = LocalDensity.current
            val viewportHeight = maxHeight
            val scrollState = rememberScrollState()

            var topBannersHeight by remember { mutableStateOf(0.dp) }
            var urlCardHeight by remember { mutableStateOf(0.dp) }
            var downloadStatusHeight by remember { mutableStateOf(0.dp) }

            // Mientras no se haya analizado un enlace, el input descansa abajo para uso con una mano.
            // Al pulsar "Analizar" sube suavemente para desplegar la vista previa debajo;
            // al pulsar "Limpiar" regresa a la parte inferior.
            val isDockedAtBottom = !uiState.hasAnalyzedContent && !uiState.isAnalyzing
            val availableTopSpace = (
                viewportHeight - 24.dp - topBannersHeight - urlCardHeight - downloadStatusHeight
            ).coerceAtLeast(0.dp)

            val animatedTopSpace by animateDpAsState(
                targetValue = if (isDockedAtBottom) availableTopSpace else 0.dp,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessMediumLow
                ),
                label = "urlCardDockOffset"
            )

            LaunchedEffect(isDockedAtBottom) {
                if (isDockedAtBottom) {
                    scrollState.animateScrollTo(0)
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(scrollState)
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                // 1 y 2. Banners superiores (estado del motor y permisos de almacenamiento)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .onSizeChanged { size ->
                            topBannersHeight = with(density) { size.height.toDp() }
                        },
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    EngineBanner(
                        engineState = uiState.engineState,
                        onRetry = viewModel::initializeEngines
                    )

                    AnimatedVisibility(visible = !hasDirectStorageAccess) {
                        StoragePermissionCard(
                            onGrantClick = requestStoragePermission
                        )
                    }

                    if (uiState.engineState !is EngineState.Ready || !hasDirectStorageAccess) {
                        Spacer(modifier = Modifier.height(4.dp))
                    }
                }

                // Espacio dinámico superior que posiciona UrlInputCard en la parte inferior
                // cuando está en reposo y se contrae suavemente al analizar un enlace.
                if (animatedTopSpace > 0.dp) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(animatedTopSpace),
                        contentAlignment = Alignment.Center
                    ) {
                        androidx.compose.animation.AnimatedVisibility(
                            visible = isDockedAtBottom && animatedTopSpace > 120.dp,
                            enter = fadeIn(),
                            exit = fadeOut()
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.padding(horizontal = 24.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Download,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.55f),
                                    modifier = Modifier.size(44.dp)
                                )
                                Text(
                                    text = stringResource(R.string.empty_state_hint),
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                }

                // 3. Tarjeta de entrada de URL + Pegar / Limpiar / Analizar
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .onSizeChanged { size ->
                            urlCardHeight = with(density) { size.height.toDp() }
                        }
                ) {
                    UrlInputCard(
                        urlInput = uiState.urlInput,
                        isEngineReady = uiState.engineState is EngineState.Ready,
                        isAnalyzing = uiState.isAnalyzing,
                        analyzeError = uiState.analyzeError,
                        hasMetadata = uiState.hasAnalyzedContent,
                        onUrlChange = viewModel::onUrlChange,
                        onPasteClick = {
                            val clipText = clipboardManager.getText()?.text?.trim().orEmpty()
                            if (clipText.isNotEmpty()) {
                                viewModel.onUrlChange(clipText)
                                viewModel.showMessage(context.getString(R.string.snackbar_link_pasted))
                            } else {
                                viewModel.showMessage(context.getString(R.string.snackbar_clipboard_empty))
                            }
                        },
                        onClearClick = {
                            focusManager.clearFocus()
                            viewModel.onClearUrl()
                        },
                        onAnalyzeClick = {
                            focusManager.clearFocus()
                            viewModel.analyzeUrl()
                        }
                    )
                }

                // 4. Tarjeta de vista previa del video + Selector rápido de formato
                AnimatedVisibility(
                    visible = uiState.videoMetadata != null,
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically()
                ) {
                    uiState.videoMetadata?.let { metadata ->
                        Column {
                            Spacer(modifier = Modifier.height(16.dp))
                            VideoPreviewCard(
                                metadata = metadata,
                                selectedFormat = uiState.selectedFormat,
                                isDownloading = uiState.downloadState is DownloadProgressState.Downloading,
                                onFormatSelected = viewModel::onFormatSelected,
                                onDownloadClick = triggerDownload
                            )
                        }
                    }
                }

                // 4b. Tarjeta de playlist con selección individual de videos
                AnimatedVisibility(
                    visible = uiState.playlistMetadata != null,
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically()
                ) {
                    uiState.playlistMetadata?.let { playlist ->
                        Column {
                            Spacer(modifier = Modifier.height(16.dp))
                            PlaylistPreviewCard(
                                playlist = playlist,
                                selectedFormat = uiState.selectedFormat,
                                isDownloading = uiState.downloadState is DownloadProgressState.Downloading,
                                onToggleItem = viewModel::togglePlaylistItem,
                                onToggleSelectAll = {
                                    viewModel.setAllPlaylistItemsSelected(!playlist.allSelected)
                                },
                                onFormatSelected = viewModel::onFormatSelected,
                                onDownloadClick = triggerDownload
                            )
                        }
                    }
                }

                // 5. Progreso en tiempo real / Resultado de descarga
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .onSizeChanged { size ->
                            downloadStatusHeight = with(density) { size.height.toDp() }
                        }
                ) {
                    androidx.compose.animation.AnimatedVisibility(
                        visible = uiState.downloadState !is DownloadProgressState.Idle,
                        enter = fadeIn() + expandVertically(),
                        exit = fadeOut() + shrinkVertically()
                    ) {
                        Column {
                            Spacer(modifier = Modifier.height(16.dp))
                            DownloadStatusSection(
                                downloadState = uiState.downloadState,
                                onCancelClick = viewModel::cancelDownload,
                                onRetryClick = triggerDownload
                            )
                        }
                    }
                }
            }
        }
    }

    if (showThemeSheet) {
        ThemeSettingsBottomSheet(
            themeMode = uiState.themeMode,
            dynamicColor = uiState.dynamicColor,
            onThemeModeChange = viewModel::setThemeMode,
            onDynamicColorChange = viewModel::setDynamicColor,
            onDismiss = { showThemeSheet = false }
        )
    }

    if (showEngineSheet) {
        EngineUpdateBottomSheet(
            engineState = uiState.engineState,
            selectedChannel = uiState.updateChannel,
            isUpdating = uiState.isUpdatingEngine,
            appUpdateState = uiState.appUpdateState,
            onChannelSelected = viewModel::setUpdateChannel,
            onUpdateNow = { viewModel.updateEngine(uiState.updateChannel) },
            onCheckAppUpdate = { viewModel.checkForAppUpdates(silent = false) },
            onDismiss = { showEngineSheet = false }
        )
    }

    if (uiState.showAppUpdateDialog) {
        AppUpdateDialog(
            appUpdateState = uiState.appUpdateState,
            onDownloadAndInstall = { releaseInfo ->
                viewModel.downloadAndInstallUpdate(context, releaseInfo)
            },
            onInstallApk = { apkFile ->
                viewModel.installDownloadedApk(context, apkFile)
            },
            onDismiss = viewModel::dismissAppUpdateDialog
        )
    }
}

@Composable
private fun EngineBanner(
    engineState: EngineState,
    onRetry: () -> Unit
) {
    when (engineState) {
        is EngineState.Initializing -> {
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.secondaryContainer
                ),
                shape = RoundedCornerShape(20.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(22.dp),
                        strokeWidth = 2.5.dp
                    )
                    Column {
                        Text(
                            text = stringResource(R.string.engine_banner_initializing_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        Text(
                            text = stringResource(R.string.engine_banner_initializing_message),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                }
            }
        }
        is EngineState.Error -> {
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.errorContainer
                ),
                shape = RoundedCornerShape(20.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ErrorOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onErrorContainer
                        )
                        Text(
                            text = stringResource(R.string.engine_banner_error_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                    Text(
                        text = engineState.message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                    TextButton(onClick = onRetry) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.action_retry))
                    }
                }
            }
        }
        is EngineState.Ready -> Unit
    }
}

@Composable
private fun StoragePermissionCard(
    onGrantClick: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = RoundedCornerShape(20.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.FolderOpen,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.storage_permission_title),
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    text = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        stringResource(R.string.storage_permission_desc_scoped)
                    } else {
                        stringResource(R.string.storage_permission_desc_legacy)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            TextButton(onClick = onGrantClick) {
                Text(stringResource(R.string.action_allow))
            }
        }
    }
}

@Composable
private fun UrlInputCard(
    urlInput: String,
    isEngineReady: Boolean,
    isAnalyzing: Boolean,
    analyzeError: String?,
    hasMetadata: Boolean,
    onUrlChange: (String) -> Unit,
    onPasteClick: () -> Unit,
    onClearClick: () -> Unit,
    onAnalyzeClick: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(24.dp),
        tonalElevation = 1.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OutlinedTextField(
                value = urlInput,
                onValueChange = onUrlChange,
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.url_input_label)) },
                placeholder = { Text(stringResource(R.string.url_input_placeholder)) },
                leadingIcon = {
                    Icon(imageVector = Icons.Rounded.Link, contentDescription = null)
                },
                trailingIcon = {
                    if (urlInput.isNotEmpty()) {
                        IconButton(onClick = onClearClick) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = stringResource(R.string.cd_clear_link)
                            )
                        }
                    }
                },
                singleLine = true,
                isError = analyzeError != null,
                supportingText = analyzeError?.let { errorMsg ->
                    {
                        Text(
                            text = errorMsg,
                            maxLines = 4,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Uri,
                    imeAction = ImeAction.Search
                ),
                keyboardActions = KeyboardActions(
                    onSearch = { if (isEngineReady && !isAnalyzing) onAnalyzeClick() }
                ),
                shape = RoundedCornerShape(16.dp)
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilledTonalButton(
                    onClick = onPasteClick,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ContentPaste,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.action_paste))
                }

                OutlinedButton(
                    onClick = onClearClick,
                    enabled = urlInput.isNotEmpty() || hasMetadata,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.action_clear))
                }

                Spacer(Modifier.weight(1f))

                Button(
                    onClick = onAnalyzeClick,
                    enabled = isEngineReady && urlInput.isNotBlank() && !isAnalyzing,
                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp)
                ) {
                    if (isAnalyzing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.action_analyzing))
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.action_validate))
                    }
                }
            }
        }
    }
}

@Composable
private fun VideoPreviewCard(
    metadata: VideoMetadata,
    selectedFormat: DownloadFormat,
    isDownloading: Boolean,
    onFormatSelected: (DownloadFormat) -> Unit,
    onDownloadClick: () -> Unit
) {
    ElevatedCard(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Miniatura 16:9 con duración superpuesta
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
            ) {
                AsyncImage(
                    model = ImageRequest.Builder(LocalContext.current)
                        .data(metadata.thumbnailUrl)
                        .crossfade(true)
                        .build(),
                    contentDescription = stringResource(R.string.cd_video_thumbnail, metadata.title),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )

                Surface(
                    color = Color.Black.copy(alpha = 0.72f),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(8.dp)
                ) {
                    Text(
                        text = formatDuration(metadata.durationSeconds),
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            // Título y autor
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = metadata.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                val subtitleParts = listOfNotNull(metadata.uploader, metadata.extractor)
                if (subtitleParts.isNotEmpty()) {
                    Text(
                        text = subtitleParts.joinToString(" · "),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            FormatSelectorSection(
                selectedFormat = selectedFormat,
                isDownloading = isDownloading,
                onFormatSelected = onFormatSelected
            )

            Button(
                onClick = onDownloadClick,
                enabled = !isDownloading,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp),
                shape = RoundedCornerShape(16.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Download,
                    contentDescription = null
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = if (isDownloading) {
                        stringResource(R.string.download_status_downloading)
                    } else {
                        stringResource(
                            R.string.action_download_format,
                            selectedFormat.extension.uppercase(Locale.ROOT)
                        )
                    },
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }
    }
}

@Composable
private fun PlaylistPreviewCard(
    playlist: PlaylistMetadata,
    selectedFormat: DownloadFormat,
    isDownloading: Boolean,
    onToggleItem: (Int) -> Unit,
    onToggleSelectAll: () -> Unit,
    onFormatSelected: (DownloadFormat) -> Unit,
    onDownloadClick: () -> Unit
) {
    val selectedCount = playlist.selectedCount

    ElevatedCard(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Cabecera compacta de la playlist
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .width(96.dp)
                        .aspectRatio(16f / 9f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center
                ) {
                    if (!playlist.thumbnailUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = ImageRequest.Builder(LocalContext.current)
                                .data(playlist.thumbnailUrl)
                                .crossfade(true)
                                .build(),
                            contentDescription = stringResource(R.string.cd_video_thumbnail, playlist.title),
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.PlaylistPlay,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(32.dp)
                        )
                    }

                    Surface(
                        color = Color.Black.copy(alpha = 0.72f),
                        shape = RoundedCornerShape(6.dp),
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(4.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.PlaylistPlay,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = playlist.entries.size.toString(),
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White
                            )
                        }
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = playlist.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    val subtitleParts = buildList {
                        playlist.uploader?.let { add(it) }
                        add(stringResource(R.string.playlist_video_count, playlist.entries.size))
                    }
                    Text(
                        text = subtitleParts.joinToString(" · "),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // Barra de conteo y seleccionar / deseleccionar todo
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(
                        R.string.playlist_selected_count,
                        selectedCount,
                        playlist.entries.size
                    ),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )

                TextButton(
                    onClick = onToggleSelectAll,
                    enabled = !isDownloading,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = stringResource(
                            if (playlist.allSelected) {
                                R.string.action_deselect_all
                            } else {
                                R.string.action_select_all
                            }
                        )
                    )
                }
            }

            // Lista desplazable de videos con checkbox para desmarcar los que no interesen
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainer,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp),
                    contentPadding = PaddingValues(vertical = 4.dp)
                ) {
                    itemsIndexed(
                        items = playlist.entries,
                        key = { index, item -> "${index}_${item.id}" }
                    ) { index, entry ->
                        PlaylistEntryRow(
                            index = index + 1,
                            entry = entry,
                            enabled = !isDownloading,
                            onToggle = { onToggleItem(index) }
                        )
                        if (index < playlist.entries.lastIndex) {
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 12.dp),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                            )
                        }
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            FormatSelectorSection(
                selectedFormat = selectedFormat,
                isDownloading = isDownloading,
                onFormatSelected = onFormatSelected
            )

            Button(
                onClick = onDownloadClick,
                enabled = !isDownloading && selectedCount > 0,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp),
                shape = RoundedCornerShape(16.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Download,
                    contentDescription = null
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = if (isDownloading) {
                        stringResource(R.string.download_status_downloading)
                    } else {
                        stringResource(
                            R.string.action_download_selected_format,
                            selectedCount,
                            selectedFormat.extension.uppercase(Locale.ROOT)
                        )
                    },
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }
    }
}

@Composable
private fun PlaylistEntryRow(
    index: Int,
    entry: PlaylistEntryItem,
    enabled: Boolean,
    onToggle: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled, onClick = onToggle)
            .padding(horizontal = 8.dp, vertical = 8.dp)
            .alpha(if (entry.isSelected) 1f else 0.52f),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Checkbox(
            checked = entry.isSelected,
            onCheckedChange = { onToggle() },
            enabled = enabled
        )

        Box(
            modifier = Modifier
                .width(76.dp)
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(8.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center
        ) {
            if (!entry.thumbnailUrl.isNullOrBlank()) {
                AsyncImage(
                    model = ImageRequest.Builder(LocalContext.current)
                        .data(entry.thumbnailUrl)
                        .crossfade(true)
                        .build(),
                    contentDescription = stringResource(R.string.cd_video_thumbnail, entry.title),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Icon(
                    imageVector = Icons.Rounded.Videocam,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }

            if (entry.durationSeconds > 0L) {
                Surface(
                    color = Color.Black.copy(alpha = 0.72f),
                    shape = RoundedCornerShape(4.dp),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(3.dp)
                ) {
                    Text(
                        text = formatDuration(entry.durationSeconds),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                    )
                }
            }
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = "$index. ${entry.title}",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (!entry.uploader.isNullOrBlank()) {
                Text(
                    text = entry.uploader,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun FormatSelectorSection(
    selectedFormat: DownloadFormat,
    isDownloading: Boolean,
    onFormatSelected: (DownloadFormat) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = stringResource(R.string.download_format_title),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            DownloadFormat.entries.forEach { format ->
                val icon = when (format) {
                    DownloadFormat.VIDEO_MP4 -> Icons.Rounded.Videocam
                    DownloadFormat.AUDIO_M4A -> Icons.Rounded.MusicNote
                    DownloadFormat.AUDIO_MP3 -> Icons.Rounded.AudioFile
                }
                FilterChip(
                    selected = selectedFormat == format,
                    onClick = { onFormatSelected(format) },
                    enabled = !isDownloading,
                    label = {
                        Text(
                            text = stringResource(format.labelRes),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        Text(
            text = stringResource(selectedFormat.descriptionRes),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun DownloadStatusSection(
    downloadState: DownloadProgressState,
    onCancelClick: () -> Unit,
    onRetryClick: () -> Unit
) {
    when (downloadState) {
        is DownloadProgressState.Idle -> Unit
        is DownloadProgressState.Downloading -> {
            DownloadProgressCard(
                progress = downloadState.progress,
                onCancelClick = onCancelClick
            )
        }
        is DownloadProgressState.Success -> {
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer
                ),
                shape = RoundedCornerShape(20.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(28.dp)
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = stringResource(R.string.download_saved_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            text = downloadState.fileName,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = downloadState.savedPath,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
        is DownloadProgressState.Error -> {
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.errorContainer
                ),
                shape = RoundedCornerShape(20.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ErrorOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onErrorContainer
                        )
                        Text(
                            text = stringResource(R.string.download_error_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                    Text(
                        text = downloadState.message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        maxLines = 6,
                        overflow = TextOverflow.Ellipsis
                    )
                    TextButton(onClick = onRetryClick) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.action_retry))
                    }
                }
            }
        }
    }
}

@Composable
private fun DownloadProgressCard(
    progress: DownloadProgress,
    onCancelClick: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = RoundedCornerShape(24.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = if (progress.isBatch) {
                            stringResource(
                                R.string.download_status_downloading_batch,
                                progress.currentItemIndex,
                                progress.totalItems
                            )
                        } else {
                            stringResource(R.string.download_status_downloading)
                        },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (progress.isBatch && progress.currentItemTitle.isNotBlank()) {
                        Text(
                            text = progress.currentItemTitle,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                FilledTonalIconButton(
                    onClick = onCancelClick,
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.StopCircle,
                        contentDescription = stringResource(R.string.cd_cancel_download),
                        tint = MaterialTheme.colorScheme.error
                    )
                }
            }

            if (progress.percent >= 0f) {
                LinearProgressIndicator(
                    progress = { (progress.percent / 100f).coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(8.dp))
                )
            } else {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(8.dp))
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                MetricItem(
                    label = stringResource(R.string.metric_progress),
                    value = if (progress.percent >= 0f) {
                        String.format(Locale.US, "%.1f%%", progress.percent)
                    } else {
                        "..."
                    }
                )
                MetricItem(
                    label = stringResource(R.string.metric_speed),
                    value = progress.speed.ifBlank { "--" }
                )
                MetricItem(
                    label = stringResource(R.string.metric_eta),
                    value = if (progress.etaSeconds >= 0L) {
                        formatDuration(progress.etaSeconds)
                    } else {
                        "--:--"
                    }
                )
            }

            if (progress.statusLine.isNotBlank()) {
                Text(
                    text = progress.statusLine,
                    style = MaterialTheme.typography.labelMedium,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun MetricItem(
    label: String,
    value: String
) {
    Column {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ThemeSettingsBottomSheet(
    themeMode: ThemeMode,
    dynamicColor: Boolean,
    onThemeModeChange: (ThemeMode) -> Unit,
    onDynamicColorChange: (Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = stringResource(R.string.sheet_theme_title),
                style = MaterialTheme.typography.titleLarge
            )

            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                ThemeMode.entries.forEachIndexed { index, mode ->
                    SegmentedButton(
                        selected = themeMode == mode,
                        onClick = { onThemeModeChange(mode) },
                        shape = SegmentedButtonDefaults.itemShape(
                            index = index,
                            count = ThemeMode.entries.size
                        )
                    ) {
                        Text(stringResource(mode.labelRes))
                    }
                }
            }

            val supportsMonet = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.theme_dynamic_color_title),
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = if (supportsMonet) {
                            stringResource(R.string.theme_dynamic_color_desc_supported)
                        } else {
                            stringResource(R.string.theme_dynamic_color_desc_unsupported)
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.width(12.dp))
                Switch(
                    checked = dynamicColor && supportsMonet,
                    onCheckedChange = onDynamicColorChange,
                    enabled = supportsMonet
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EngineUpdateBottomSheet(
    engineState: EngineState,
    selectedChannel: EngineUpdateChannel,
    isUpdating: Boolean,
    appUpdateState: AppUpdateState,
    onChannelSelected: (EngineUpdateChannel) -> Unit,
    onUpdateNow: () -> Unit,
    onCheckAppUpdate: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // --- Actualizaciones de Walrus ---
            Text(
                text = stringResource(R.string.app_update_title),
                style = MaterialTheme.typography.titleLarge
            )

            Text(
                text = stringResource(R.string.app_version_label, BuildConfig.VERSION_NAME),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            OutlinedButton(
                onClick = onCheckAppUpdate,
                enabled = appUpdateState !is AppUpdateState.Checking && appUpdateState !is AppUpdateState.Downloading,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shape = RoundedCornerShape(16.dp)
            ) {
                if (appUpdateState is AppUpdateState.Checking) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(stringResource(R.string.app_update_checking))
                } else {
                    Icon(Icons.Rounded.Refresh, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.action_check_app_updates))
                }
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

            // --- Actualizaciones del motor yt-dlp ---
            Text(
                text = stringResource(R.string.sheet_engine_title),
                style = MaterialTheme.typography.titleLarge
            )

            val currentVersion = (engineState as? EngineState.Ready)?.let {
                it.version ?: stringResource(R.string.engine_version_unknown)
            } ?: stringResource(R.string.engine_version_not_initialized)
            Text(
                text = stringResource(R.string.engine_installed_version, currentVersion),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Text(
                text = stringResource(R.string.engine_update_channel_title),
                style = MaterialTheme.typography.labelLarge
            )

            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                EngineUpdateChannel.entries.forEachIndexed { index, channel ->
                    SegmentedButton(
                        selected = selectedChannel == channel,
                        onClick = { onChannelSelected(channel) },
                        enabled = !isUpdating,
                        shape = SegmentedButtonDefaults.itemShape(
                            index = index,
                            count = EngineUpdateChannel.entries.size
                        )
                    ) {
                        Text(stringResource(channel.labelRes))
                    }
                }
            }

            Text(
                text = stringResource(selectedChannel.descriptionRes),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Button(
                onClick = onUpdateNow,
                enabled = engineState is EngineState.Ready && !isUpdating,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors()
            ) {
                if (isUpdating) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(stringResource(R.string.engine_updating))
                } else {
                    Icon(Icons.Rounded.SystemUpdateAlt, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        stringResource(
                            R.string.action_check_updates,
                            stringResource(selectedChannel.labelRes)
                        )
                    )
                }
            }
        }
    }
}

@Composable
private fun AppUpdateDialog(
    appUpdateState: AppUpdateState,
    onDownloadAndInstall: (AppReleaseInfo) -> Unit,
    onInstallApk: (File) -> Unit,
    onDismiss: () -> Unit
) {
    val activeReleaseInfo = when (appUpdateState) {
        is AppUpdateState.UpdateAvailable -> appUpdateState.releaseInfo
        is AppUpdateState.ReadyToInstall -> appUpdateState.releaseInfo
        else -> null
    }

    AlertDialog(
        onDismissRequest = {
            if (appUpdateState !is AppUpdateState.Downloading) {
                onDismiss()
            }
        },
        icon = {
            Icon(
                imageVector = Icons.Rounded.SystemUpdateAlt,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = {
            Text(
                text = stringResource(R.string.app_update_available_title),
                style = MaterialTheme.typography.headlineSmall,
                textAlign = TextAlign.Center
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (activeReleaseInfo != null) {
                    Text(
                        text = stringResource(
                            R.string.app_update_version_change,
                            BuildConfig.VERSION_NAME,
                            activeReleaseInfo.versionName
                        ),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )

                    if (activeReleaseInfo.changelog.isNotBlank()) {
                        Text(
                            text = stringResource(R.string.app_update_changelog_title),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(160.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                .padding(12.dp)
                                .verticalScroll(rememberScrollState())
                        ) {
                            Text(
                                text = activeReleaseInfo.changelog,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                when (appUpdateState) {
                    is AppUpdateState.Downloading -> {
                        Spacer(modifier = Modifier.height(8.dp))
                        val percent = appUpdateState.percent
                        if (percent >= 0f) {
                            LinearProgressIndicator(
                                progress = { percent / 100f },
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = stringResource(R.string.app_update_downloading, percent.toInt()),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.align(Alignment.CenterHorizontally)
                            )
                        } else {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = stringResource(R.string.download_status_downloading),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.align(Alignment.CenterHorizontally)
                            )
                        }
                    }
                    is AppUpdateState.ReadyToInstall -> {
                        Text(
                            text = stringResource(R.string.app_update_install_now),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    is AppUpdateState.Error -> {
                        Text(
                            text = appUpdateState.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                    else -> {}
                }
            }
        },
        confirmButton = {
            when (appUpdateState) {
                is AppUpdateState.UpdateAvailable -> {
                    Button(
                        onClick = { onDownloadAndInstall(appUpdateState.releaseInfo) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(stringResource(R.string.app_update_download_and_install))
                    }
                }
                is AppUpdateState.Downloading -> {
                    Button(
                        onClick = {},
                        enabled = false,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.download_status_downloading))
                    }
                }
                is AppUpdateState.ReadyToInstall -> {
                    Button(
                        onClick = { onInstallApk(appUpdateState.apkFile) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(stringResource(R.string.app_update_install_now))
                    }
                }
                else -> {
                    TextButton(onClick = onDismiss) {
                        Text(stringResource(R.string.action_cancel))
                    }
                }
            }
        },
        dismissButton = {
            if (appUpdateState !is AppUpdateState.Downloading) {
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.app_update_dismiss))
                }
            }
        }
    )
}
