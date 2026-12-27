package id.financeplus.mobile

import androidx.compose.ui.text.input.PasswordVisualTransformation
import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ListAlt
import androidx.compose.material.icons.outlined.Assessment
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.PieChart
import androidx.compose.material.icons.outlined.Receipt
import androidx.compose.material.icons.outlined.SyncAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfo
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffold
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffoldDefaults
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteType
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.financeplus.mobile.bridge.uniffi.FfiReceiptSource
import id.financeplus.mobile.bridge.uniffi.FfiWorkspaceMode
import id.financeplus.mobile.core.designsystem.AppSpacing
import id.financeplus.mobile.core.designsystem.ErrorBanner
import id.financeplus.mobile.core.designsystem.FinancePlusTheme
import id.financeplus.mobile.core.designsystem.ThemeMode
import id.financeplus.mobile.core.platform.BiometricLockHelper
import id.financeplus.mobile.core.platform.SafVaultInspection
import id.financeplus.mobile.ui.BudgetAndGoalsScreen
import id.financeplus.mobile.ui.BusinessActivityScreen
import id.financeplus.mobile.ui.BusinessCaptureSheet
import id.financeplus.mobile.ui.BusinessDocumentsScreen
import id.financeplus.mobile.ui.BusinessHomeScreen
import id.financeplus.mobile.ui.CameraReceiptDialog
import id.financeplus.mobile.ui.OnboardingScreen
import id.financeplus.mobile.ui.PersonalHomeScreen
import id.financeplus.mobile.ui.PosCashCountDialog
import id.financeplus.mobile.ui.QuickEntrySheet
import id.financeplus.mobile.ui.ReceiptReviewSheet
import id.financeplus.mobile.ui.ReceiptScannerDialog
import id.financeplus.mobile.ui.ReportsScreen
import id.financeplus.mobile.ui.SalarySetupSheet
import id.financeplus.mobile.ui.SettingsScreen
import id.financeplus.mobile.ui.StockOpnameDialog
import android.speech.RecognizerIntent
import id.financeplus.mobile.ui.WealthLabSheet
import id.financeplus.mobile.widget.FinanceWidgetStore
import id.financeplus.mobile.ui.TransactionsScreen
import id.financeplus.mobile.ui.TransferDataScreen
import id.financeplus.mobile.ui.WalletsScreen

class MainActivity : FragmentActivity() {
    private val viewModel: FinanceViewModel by viewModels {
        val app = application as FinancePlusApplication
        FinanceViewModel.Factory(app.financeRepository, app.preferencesRepository, application.applicationContext)
    }
    private val widgetActionState = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        viewModel.onWidgetRefresh = { safe, status, needs, wants, ef ->
            FinanceWidgetStore.saveAndRefresh(this, safe, status, needs, wants, ef)
        }
        viewModel.refreshAiSettingsStatus(this)
        val initialSharedUris = extractSharedUris(intent)
        if (isWidgetAction(intent?.action)) {
            widgetActionState.value = intent.action
            setIntent(sanitizedMainIntent(intent))
        }
        setContent {
            val state by viewModel.uiState.collectAsStateWithLifecycle()
            LaunchedEffect(initialSharedUris, state.workspace?.id) {
                if (initialSharedUris.isNotEmpty() && state.workspace != null) {
                    viewModel.ingestReceiptUris(this@MainActivity, initialSharedUris, FfiReceiptSource.OS_SHARE)
                    setIntent(sanitizedMainIntent(intent))
                }
            }
            val isDark = when (state.prefs.themeMode) {
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
            }
            DisposableEffect(isDark) {
                enableEdgeToEdge(
                    statusBarStyle = if (isDark) {
                        SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(
                            android.graphics.Color.TRANSPARENT,
                            android.graphics.Color.TRANSPARENT,
                        )
                    },
                    navigationBarStyle = if (isDark) {
                        SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(
                            android.graphics.Color.TRANSPARENT,
                            android.graphics.Color.TRANSPARENT,
                        )
                    },
                )
                onDispose {}
            }
            FinancePlusTheme(
                palette = state.prefs.palette,
                themeMode = state.prefs.themeMode,
                useDynamicColor = state.prefs.useDynamicColor,
            ) {
                FinancePlusAppRoot(
                    activity = this,
                    state = state,
                    viewModel = viewModel,
                    pendingWidgetAction = widgetActionState.value,
                    onWidgetActionHandled = { widgetActionState.value = null },
                )
            }
        }
    }

    override fun onStop() {
        super.onStop()
        viewModel.flushSafSyncNow()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        val uris = extractSharedUris(intent)
        val action = intent.action
        setIntent(sanitizedMainIntent(intent))
        if (uris.isNotEmpty()) {
            viewModel.ingestReceiptUris(this, uris, FfiReceiptSource.OS_SHARE)
        } else if (isWidgetAction(action)) {
            widgetActionState.value = action
        }
    }

    private fun isWidgetAction(action: String?): Boolean =
        action == FinanceWidgetStore.ACTION_QUICK_ADD ||
            action == FinanceWidgetStore.ACTION_SCAN ||
            action == FinanceWidgetStore.ACTION_VOICE

    private fun sanitizedMainIntent(source: Intent?): Intent =
        Intent(source ?: Intent()).apply {
            action = Intent.ACTION_MAIN
            clipData = null
            removeExtra(Intent.EXTRA_STREAM)
        }

    @Suppress("DEPRECATION")
    private fun extractSharedUris(intent: Intent?): List<Uri> {
        if (intent == null) return emptyList()
        val fromExtras = when (intent.action) {
            Intent.ACTION_SEND -> {
                val uri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
                } else {
                    intent.getParcelableExtra(Intent.EXTRA_STREAM)
                }
                listOfNotNull(uri)
            }
            Intent.ACTION_SEND_MULTIPLE -> {
                val list = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java)
                } else {
                    intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM)
                }
                list?.filterNotNull()?.take(10) ?: emptyList()
            }
            else -> emptyList()
        }
        if (fromExtras.isNotEmpty()) return fromExtras
        val clip = intent.clipData ?: return emptyList()
        if (intent.action != Intent.ACTION_SEND && intent.action != Intent.ACTION_SEND_MULTIPLE) {
            return emptyList()
        }
        return (0 until clip.itemCount.coerceAtMost(10))
            .mapNotNull { clip.getItemAt(it).uri }
    }
}

@Composable
private fun FinancePlusAppRoot(
    activity: FragmentActivity,
    state: FinanceUiState,
    viewModel: FinanceViewModel,
    pendingWidgetAction: String? = null,
    onWidgetActionHandled: () -> Unit = {},
) {
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }

    var pendingPassphrase by remember { mutableStateOf("") }
    var pendingSafPassphrase by remember { mutableStateOf("") }
    var pendingRestoreSafUri by remember { mutableStateOf<Uri?>(null) }
    var pendingSafRestoreDialog by remember { mutableStateOf(false) }
    var pendingRestoreDialog by remember { mutableStateOf(false) }
    var showBusinessImport by rememberSaveable { mutableStateOf(false) }
    var pendingPersonalFplusDialog by remember { mutableStateOf(false) }
    var pendingSyncV2ExportDialog by remember { mutableStateOf(false) }
    var pendingSyncV2ImportDialog by remember { mutableStateOf(false) }
    var showCameraCapture by remember { mutableStateOf(false) }

    val photoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia(),
    ) { uri: Uri? ->
        if (uri != null) viewModel.ingestReceiptUris(context, listOf(uri), FfiReceiptSource.AI_ON_DEVICE)
    }

    val batchPhotoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(10),
    ) { uris: List<Uri> ->
        if (uris.isNotEmpty()) viewModel.ingestReceiptUris(context, uris, FfiReceiptSource.AI_ON_DEVICE)
    }

    val documentPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri != null) viewModel.runOcrFromUri(context, uri)
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            showCameraCapture = true
        } else {
            photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        }
    }

    val exportPdfLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/pdf"),
    ) { uri -> if (uri != null) viewModel.exportPdfToUri(context, uri) }

    val exportReportCsvLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/csv"),
    ) { uri -> if (uri != null) viewModel.exportCsvToUri(context, uri, ledgerMode = false) }

    val exportLedgerCsvLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/csv"),
    ) { uri -> if (uri != null) viewModel.exportCsvToUri(context, uri, ledgerMode = true) }

    val exportBusinessFplusLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream"),
    ) { uri -> if (uri != null) viewModel.exportFplusToUri(context, uri, pendingPassphrase, isBusiness = true) }

    val exportPersonalFplusLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream"),
    ) { uri -> if (uri != null) viewModel.exportFplusToUri(context, uri, pendingPassphrase, isBusiness = false) }

    val exportRecapCsvLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/csv"),
    ) { uri -> if (uri != null) viewModel.exportMonthlyRecapCsvToUri(context, uri) }

    val exportRecapJsonLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri -> if (uri != null) viewModel.exportMonthlyRecapJsonToUri(context, uri) }

    val exportSyncV2Launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream"),
    ) { uri -> if (uri != null) viewModel.exportPersonalSyncV2ToUri(context, uri, pendingPassphrase) }

    val importSyncV2Launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri -> if (uri != null) viewModel.importPersonalSyncV2FromUri(context, uri, pendingPassphrase) }

    val importFplusLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri -> if (uri != null) viewModel.importFplusFromUri(context, uri, pendingPassphrase) }

    val importBusinessPackage: (String) -> Unit = { passphrase ->
        pendingPassphrase = passphrase
        importFplusLauncher.launch(arrayOf("*/*"))
    }

    val exportBackupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream"),
    ) { uri -> if (uri != null) viewModel.exportBackupToUri(context, uri, pendingPassphrase) }

    val restoreBackupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri -> if (uri != null) viewModel.restoreBackupFromUri(context, uri, pendingPassphrase) }

    val selectSafFolderLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree(),
    ) { uri ->
        val pass = pendingSafPassphrase
        pendingSafPassphrase = ""
        if (uri != null) {
            viewModel.connectSafFolder(context, uri, pass)
        }
    }

    val restoreSafFolderLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree(),
    ) { uri ->
        if (uri != null) {
            viewModel.inspectSafFolderForRestore(context, uri) { inspection ->
                when (inspection) {
                    is SafVaultInspection.Valid -> {
                        if (inspection.manifest.passphraseProtected) {
                            pendingRestoreSafUri = uri
                            pendingSafRestoreDialog = true
                        } else {
                            viewModel.restoreFromSafFolder(context, uri, null)
                        }
                    }
                    SafVaultInspection.Empty -> {
                        viewModel.reportError("Folder SAF yang dipilih belum berisi data FinancePlus.")
                    }
                    is SafVaultInspection.Invalid -> {
                        viewModel.reportError(inspection.reason)
                    }
                }
            }
        }
    }

    val exportQifLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream"),
    ) { uri -> if (uri != null) viewModel.exportQifToUri(context, uri) }

    val voiceLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        val matches = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
        val spoken = matches?.firstOrNull()
        if (!spoken.isNullOrBlank()) viewModel.applyVoiceTranscript(spoken)
    }

    val launchVoice: () -> Unit = {
        runCatching {
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "id-ID")
                putExtra(RecognizerIntent.EXTRA_PROMPT, "Contoh: Beli kopi 28 ribu pakai GoPay")
            }
            voiceLauncher.launch(intent)
        }
    }

    var showWealthLab by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(state.needsOnboarding, state.workspace?.id) {
        snackbarHostState.currentSnackbarData?.dismiss()
    }

    LaunchedEffect(state.statusBanner) {
        val msg = state.statusBanner ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(
            message = msg,
            withDismissAction = true,
            duration = SnackbarDuration.Short,
        )
        viewModel.clearMessages()
    }

    fun triggerOcrCapture() {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED
        if (granted) {
            showCameraCapture = true
        } else {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    if (state.isLoading) {
        Surface(modifier = Modifier.fillMaxSize()) {
            Box(contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        }
        return
    }

    if (state.isLocked) {
        Surface(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier.fillMaxSize().padding(AppSpacing.lg),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(Icons.Outlined.Lock, contentDescription = null)
                Spacer(Modifier.height(AppSpacing.md))
                Text("FinancePlus Terkunci", style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(AppSpacing.md))
                Button(
                    onClick = {
                        if (BiometricLockHelper.canAuthenticate(activity)) {
                            BiometricLockHelper.authenticate(
                                activity = activity,
                                onSuccess = viewModel::unlock,
                                onError = { /* user can retry */ },
                            )
                        } else {
                            viewModel.unlock()
                        }
                    },
                    modifier = Modifier.heightIn(min = AppSpacing.minTouchTarget),
                ) { Text("Buka Kunci") }
            }
        }
        return
    }

    if (state.needsOnboarding || state.workspace == null) {
        OnboardingScreen(
            isBusy = state.isBusy,
            errorMessage = state.errorMessage,
            canCancel = state.workspace != null,
            onCreateWorkspace = viewModel::createWorkspace,
            onRestoreBackup = { pendingRestoreDialog = true },
            onRestoreSafFolder = { restoreSafFolderLauncher.launch(null) },
            onCancel = viewModel::cancelOnboardingIfActive,
        )
        if (pendingRestoreDialog) {
            PassphrasePromptDialog(
                title = "Pulihkan Cadangan (.fplusbak)",
                onDismiss = { pendingRestoreDialog = false },
                onConfirm = { pass ->
                    pendingPassphrase = pass
                    pendingRestoreDialog = false
                    restoreBackupLauncher.launch(arrayOf("*/*"))
                },
            )
        }
        if (pendingSafRestoreDialog) {
            PassphrasePromptDialog(
                title = "Kata Sandi Folder SAF",
                onDismiss = {
                    pendingSafRestoreDialog = false
                    pendingRestoreSafUri = null
                },
                onConfirm = { pass ->
                    val uri = pendingRestoreSafUri
                    pendingSafRestoreDialog = false
                    pendingRestoreSafUri = null
                    if (uri != null) {
                        viewModel.restoreFromSafFolder(context, uri, pass)
                    }
                },
            )
        }
        return
    }

    var personalTab by rememberSaveable { mutableStateOf(PersonalTab.RINGKASAN) }
    var businessTab by rememberSaveable { mutableStateOf(BusinessTab.RINGKASAN) }
    var showQuickEntry by rememberSaveable { mutableStateOf(false) }
    var showSalarySetup by rememberSaveable { mutableStateOf(false) }
    var showBusinessCapture by rememberSaveable { mutableStateOf(false) }
    var showPosDialog by rememberSaveable { mutableStateOf(false) }
    var showStockDialog by rememberSaveable { mutableStateOf(false) }
    var showWallets by rememberSaveable { mutableStateOf(false) }
    var showSettings by rememberSaveable { mutableStateOf(false) }

    val isBusiness = state.workspace.mode == FfiWorkspaceMode.BUSINESS
    val showNav = !showWallets && !showSettings && !showQuickEntry

    LaunchedEffect(pendingWidgetAction, isBusiness) {
        val action = pendingWidgetAction ?: return@LaunchedEffect
        if (!isBusiness) {
            when (action) {
                FinanceWidgetStore.ACTION_QUICK_ADD -> showQuickEntry = true
                FinanceWidgetStore.ACTION_SCAN -> triggerOcrCapture()
                FinanceWidgetStore.ACTION_VOICE -> {
                    showQuickEntry = true
                    launchVoice()
                }
            }
        }
        onWidgetActionHandled()
    }

    BackHandler(enabled = showWallets || showSettings) {
        when {
            showSettings -> showSettings = false
            showWallets -> showWallets = false
        }
    }

    val adaptiveInfo = currentWindowAdaptiveInfo()
    val layoutType = if (showNav) {
        NavigationSuiteScaffoldDefaults.calculateFromAdaptiveInfo(adaptiveInfo)
    } else {
        NavigationSuiteType.None
    }
    val navLabelStyle = if (LocalDensity.current.fontScale >= 1.75f) {
        MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, letterSpacing = (-0.3).sp)
    } else {
        MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.sp)
    }

    NavigationSuiteScaffold(
        layoutType = layoutType,
        navigationSuiteItems = {
            if (isBusiness) {
                listOf(
                    BusinessTab.RINGKASAN to Icons.Outlined.Home,
                    BusinessTab.AKTIVITAS to Icons.AutoMirrored.Outlined.ListAlt,
                    BusinessTab.DOKUMEN to Icons.Outlined.Description,
                    BusinessTab.TRANSFER to Icons.Outlined.SyncAlt,
                ).forEach { (tab, icon) ->
                    item(
                        selected = businessTab == tab,
                        onClick = { businessTab = tab },
                        icon = { Icon(icon, contentDescription = null) },
                        label = {
                            Text(
                                text = tab.label,
                                style = navLabelStyle,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                    )
                }
            } else {
                listOf(
                    PersonalTab.RINGKASAN to Icons.Outlined.Home,
                    PersonalTab.TRANSAKSI to Icons.Outlined.Receipt,
                    PersonalTab.ANGGARAN to Icons.Outlined.PieChart,
                    PersonalTab.LAPORAN to Icons.Outlined.Assessment,
                ).forEach { (tab, icon) ->
                    item(
                        selected = personalTab == tab,
                        onClick = { personalTab = tab },
                        icon = { Icon(icon, contentDescription = null) },
                        label = {
                            Text(
                                text = tab.label,
                                style = navLabelStyle,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                    )
                }
            }
        },
    ) {
        Scaffold(
            contentWindowInsets = when {
                showQuickEntry -> WindowInsets(0, 0, 0, 0)
                showNav -> WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
                else -> WindowInsets.safeDrawing
            },
            snackbarHost = { SnackbarHost(snackbarHostState) },
            containerColor = MaterialTheme.colorScheme.background,
        ) { padding ->
            Column(modifier = Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding)) {
                if (state.isBusy) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
                if (!showQuickEntry) {
                    state.errorMessage?.let { err ->
                        ErrorBanner(
                            message = err,
                            onDismiss = viewModel::clearError,
                            modifier = Modifier.padding(horizontal = AppSpacing.screen, vertical = AppSpacing.xs),
                        )
                    }
                }

                when {
                    showQuickEntry -> QuickEntrySheet(
                        state = state,
                        onDismiss = { showQuickEntry = false },
                        onClearError = viewModel::clearError,
                        onPickPhoto = {
                            photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                        onCaptureCamera = { triggerOcrCapture() },
                        onConfirmOcrEvidence = viewModel::confirmEvidenceReview,
                        onVoiceEntry = launchVoice,
                        onClearVoiceDraft = viewModel::clearVoiceDraft,
                        opportunityCostFv = viewModel::opportunityCostFv,
                        onSubmit = { kind, date, note, wallet, target, cat, splits, total, evId, idempotencyKey, bucketOverride ->
                            viewModel.postQuickEntry(
                                kind = kind,
                                localDate = date,
                                note = note,
                                walletCode = wallet,
                                targetWalletCode = target,
                                categoryCode = cat,
                                splits = splits,
                                totalMinor = total,
                                evidenceId = evId,
                                idempotencyKey = idempotencyKey,
                                bucketOverride = bucketOverride,
                                onSuccess = { showQuickEntry = false },
                            )
                        },
                    )
                    showSettings -> SettingsScreen(
                        state = state,
                        onBack = { showSettings = false },
                        onSelectPalette = viewModel::setPalette,
                        onSelectThemeMode = viewModel::setThemeMode,
                        onToggleDynamicColor = viewModel::setDynamicColor,
                        onToggleBiometric = viewModel::setBiometricLock,
                        onSwitchWorkspace = {
                            showSettings = false
                            viewModel.switchWorkspace(it)
                        },
                        onNewWorkspace = {
                            showSettings = false
                            viewModel.startNewWorkspace()
                        },
                        onExportBackup = { pass ->
                            pendingPassphrase = pass
                            exportBackupLauncher.launch("financeplus-${state.workspace.id}.fplusbak")
                        },
                        onRestoreBackup = { pass ->
                            pendingPassphrase = pass
                            restoreBackupLauncher.launch(arrayOf("*/*"))
                        },
                        onDeleteWorkspace = { workspaceId ->
                            if (workspaceId == state.workspace.id) {
                                showSettings = false
                            }
                            viewModel.deleteWorkspace(workspaceId)
                        },
                        onSetAiMode = viewModel::setAiProcessingMode,
                        onTogglePiiRedaction = viewModel::setPiiRedactionEnabled,
                        onSetRetentionDays = viewModel::setReceiptRetentionDays,
                        onSaveCloudConfig = { endpoint, key ->
                            viewModel.setCloudEndpointUrl(endpoint)
                            if (key.isNotBlank()) viewModel.saveCloudByokKey(context, key)
                        },
                        onClearCloudKey = { viewModel.saveCloudByokKey(context, "") },
                        onRunRetentionCleanup = viewModel::runImageRetentionCleanup,
                        onDeleteMerchantRule = viewModel::deleteMerchantRule,
                        onConnectSafFolder = { pass ->
                            pendingSafPassphrase = pass
                            selectSafFolderLauncher.launch(null)
                        },
                        onSyncSafNow = { viewModel.syncSafNow(context) },
                        onRestoreSafFolder = { restoreSafFolderLauncher.launch(null) },
                        onToggleSafAutoSync = viewModel::setSafAutoSyncEnabled,
                        onDisconnectSafFolder = { viewModel.disconnectSafFolder(context) },
                    )
                    showWallets -> WalletsScreen(
                        state = state,
                        onAddWallet = viewModel::addWallet,
                        onBack = { showWallets = false },
                    )
                    isBusiness -> when (businessTab) {
                        BusinessTab.RINGKASAN -> BusinessHomeScreen(
                            state = state,
                            onSelectBranch = viewModel::selectBranch,
                            onOpenCapture = { showBusinessCapture = true },
                            onOpenImport = { showBusinessImport = true },
                            onOpenPosCount = { showPosDialog = true },
                            onOpenStockOpname = { showStockDialog = true },
                            onOpenSettings = { showSettings = true },
                        )
                        BusinessTab.AKTIVITAS -> BusinessActivityScreen(
                            state = state,
                            onOpenCapture = { showBusinessCapture = true },
                        )
                        BusinessTab.DOKUMEN -> BusinessDocumentsScreen(
                            state = state,
                            onCaptureCamera = { triggerOcrCapture() },
                            onPickPhoto = {
                                photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            },
                        )
                        BusinessTab.TRANSFER -> TransferDataScreen(
                            state = state,
                            onExportFplus = { pass ->
                                pendingPassphrase = pass
                                exportBusinessFplusLauncher.launch("capture-${state.workspace.id}.fplus")
                            },
                            onImportFplus = importBusinessPackage,
                            onExportCsv = { exportLedgerCsvLauncher.launch("jurnal-${state.workspace.id}.csv") },
                            onExportPdf = { exportPdfLauncher.launch("laporan-${state.workspace.id}.pdf") },
                        )
                    }
                    else -> when (personalTab) {
                        PersonalTab.RINGKASAN -> PersonalHomeScreen(
                            state = state,
                            onToggleHideBalances = viewModel::toggleHideBalances,
                            onSelectPeriod = { viewModel.setReportPeriod(it) },
                            onOpenQuickEntry = {
                                viewModel.clearError()
                                showQuickEntry = true
                            },
                            onOpenWallets = { showWallets = true },
                            onOpenSettings = { showSettings = true },
                            onOpenTransactions = { personalTab = PersonalTab.TRANSAKSI },
                            onOpenSalarySetup = { showSalarySetup = true },
                            onExecutePaydaySplit = { viewModel.executePaydaySplit() },
                            onOpenReceiptScanner = { triggerOcrCapture() },
                            onReviewQueueItem = viewModel::openQueueItemForReview,
                        )
                        PersonalTab.TRANSAKSI -> TransactionsScreen(
                            state = state,
                            onSearchChange = viewModel::updateSearch,
                            onReverseJournal = viewModel::reverseJournal,
                            onOpenQuickEntry = {
                                viewModel.clearError()
                                showQuickEntry = true
                            },
                        )
                        PersonalTab.ANGGARAN -> BudgetAndGoalsScreen(
                            state = state,
                            onUpsertBudget = viewModel::upsertBudget,
                            onUpsertGoal = viewModel::upsertGoal,
                            onCreateReminder = viewModel::createReminder,
                            onOpenSalarySetup = { showSalarySetup = true },
                            onPayBill = viewModel::payRecurringBill,
                        )
                        PersonalTab.LAPORAN -> ReportsScreen(
                            state = state,
                            onSelectPeriod = { viewModel.setReportPeriod(it) },
                            onExportPdf = { exportPdfLauncher.launch("laporan-${state.workspace.id}.pdf") },
                            onExportReportCsv = { exportReportCsvLauncher.launch("ringkasan-${state.workspace.id}.csv") },
                            onExportLedgerCsv = { exportLedgerCsvLauncher.launch("jurnal-${state.workspace.id}.csv") },
                            onExportFplus = { pendingPersonalFplusDialog = true },
                            onExportRecapCsv = { exportRecapCsvLauncher.launch("rekap-${state.workspace.id}.csv") },
                            onExportRecapJson = { exportRecapJsonLauncher.launch("rekap-${state.workspace.id}.json") },
                            onExportSyncV2 = { pendingSyncV2ExportDialog = true },
                            onImportSyncV2 = { pendingSyncV2ImportDialog = true },
                            onPayBill = viewModel::payRecurringBill,
                            onOpenWealthLab = { showWealthLab = true },
                        )
                    }
                }
            }
        }
    }

    if (showWealthLab) {
        WealthLabSheet(
            state = state,
            onDismiss = { showWealthLab = false },
            onSaveEnvelope = viewModel::saveEnvelopeConfig,
            onSaveDebt = viewModel::saveDebt,
            onDeleteDebt = viewModel::deleteDebt,
            onSaveHolding = viewModel::saveHolding,
            onDeleteHolding = viewModel::deleteHolding,
            onExportQif = { exportQifLauncher.launch("financeplus-${state.workspace?.id ?: "pribadi"}.qif") },
            onToggleOppCost = viewModel::setShowOpportunityCostNudges,
        )
    }

    if (showSalarySetup) {
        SalarySetupSheet(
            state = state,
            onPreviewSplit = viewModel::previewSalarySplit,
            onSavePlan = { net, side, preset, custom, payday, efMult, cascade ->
                viewModel.saveSalaryPlan(
                    netIncomeMinor = net,
                    sideIncomeMinor = side,
                    preset = preset,
                    customBuckets = custom,
                    paydayDay = payday,
                    efMultiplierMonths = efMult,
                    autoCascadeEf = cascade,
                    onSuccess = { showSalarySetup = false },
                )
            },
            onSetCategoryBucket = viewModel::setCategoryBucket,
            onDismiss = { showSalarySetup = false },
        )
    }

    if (showBusinessCapture) {
        BusinessCaptureSheet(
            state = state,
            onDismiss = { showBusinessCapture = false },
            onSubmit = { kind, cc, cp, date, amt, acc, pay, note ->
                viewModel.saveBusinessCapture(
                    kind = kind,
                    costCenter = cc,
                    counterparty = cp,
                    localDate = date,
                    amountMinor = amt,
                    accountCode = acc,
                    paymentAccountCode = pay,
                    note = note,
                    evidenceId = state.pendingOcr?.evidenceId,
                    onSuccess = { showBusinessCapture = false },
                )
            },
        )
    }

    if (showPosDialog) {
        PosCashCountDialog(
            onDismiss = { showPosDialog = false },
            onSubmit = { date, op, sales, ref, oin, oout, phys, note ->
                viewModel.recordPosCashCount(date, op, sales, ref, oin, oout, phys, note) {
                    showPosDialog = false
                }
            },
        )
    }

    if (showStockDialog) {
        StockOpnameDialog(
            onDismiss = { showStockDialog = false },
            onSubmit = { wh, date, sku, name, qty, note ->
                viewModel.recordStockOpname(wh, date, sku, name, qty, note) {
                    showStockDialog = false
                }
            },
        )
    }

    if (showBusinessImport) {
        PassphrasePromptDialog(
            title = "Impor file .fplus",
            onDismiss = { showBusinessImport = false },
            onConfirm = { pass ->
                showBusinessImport = false
                importBusinessPackage(pass)
            },
        )
    }

    if (pendingPersonalFplusDialog) {
        PassphrasePromptDialog(
            title = "Ekspor Buku Besar Pribadi (.fplus)",
            onDismiss = { pendingPersonalFplusDialog = false },
            onConfirm = { pass ->
                pendingPassphrase = pass
                pendingPersonalFplusDialog = false
                exportPersonalFplusLauncher.launch("pribadi-${state.workspace.id}.fplus")
            },
        )
    }

    if (pendingSyncV2ExportDialog) {
        PassphrasePromptDialog(
            title = "Ekspor Sinkron Pribadi (.fplus v3)",
            onDismiss = { pendingSyncV2ExportDialog = false },
            onConfirm = { pass ->
                pendingPassphrase = pass
                pendingSyncV2ExportDialog = false
                exportSyncV2Launcher.launch("sync-v3-${state.workspace.id}.fplus")
            },
        )
    }

    if (pendingSyncV2ImportDialog) {
        PassphrasePromptDialog(
            title = "Impor Sinkron Pribadi (.fplus v2/v3)",
            onDismiss = { pendingSyncV2ImportDialog = false },
            onConfirm = { pass ->
                pendingPassphrase = pass
                pendingSyncV2ImportDialog = false
                importSyncV2Launcher.launch(arrayOf("*/*"))
            },
        )
    }

    if (showCameraCapture) {
        if (isBusiness) {
            CameraReceiptDialog(
                onDismiss = { showCameraCapture = false },
                onCapturedUri = { uri ->
                    showCameraCapture = false
                    viewModel.runOcrFromUri(context, uri)
                },
                onError = {
                    showCameraCapture = false
                    photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                },
            )
        } else {
            ReceiptScannerDialog(
                onDismiss = { showCameraCapture = false },
                onCapturedUris = { uris, thermalBoost ->
                    showCameraCapture = false
                    viewModel.ingestReceiptUris(
                        context = context,
                        uris = uris,
                        source = FfiReceiptSource.AI_ON_DEVICE,
                        thermalBoost = thermalBoost,
                        stitchAsSingleReceipt = uris.size > 1,
                    )
                },
                onPickGalleryBatch = {
                    showCameraCapture = false
                    batchPhotoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                },
                onError = {
                    showCameraCapture = false
                    photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                },
            )
        }
    }

    if (pendingSafRestoreDialog) {
        PassphrasePromptDialog(
            title = "Kata Sandi Folder SAF",
            onDismiss = {
                pendingSafRestoreDialog = false
                pendingRestoreSafUri = null
            },
            onConfirm = { pass ->
                val uri = pendingRestoreSafUri
                pendingSafRestoreDialog = false
                pendingRestoreSafUri = null
                if (uri != null) {
                    viewModel.restoreFromSafFolder(context, uri, pass)
                }
            },
        )
    }

    state.activeReceiptReview?.let { review ->
        ReceiptReviewSheet(
            state = state,
            review = review,
            onUpdateDraft = viewModel::updateActiveReviewDraft,
            onEnhanceCloud = {
                if (state.cloudByokConfigured) {
                    viewModel.enhanceActiveReviewWithCloud(context)
                } else {
                    viewModel.dismissActiveReceiptReview()
                    showSettings = true
                }
            },
            onConfirm = viewModel::confirmActiveReceiptReview,
            onDismiss = viewModel::dismissActiveReceiptReview,
        )
    }
}

@Composable
private fun PassphrasePromptDialog(
    title: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var pass by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = pass,
                onValueChange = { pass = it },
                label = { Text("Kata sandi paket (min. 6 karakter)") },
                visualTransformation = PasswordVisualTransformation(),
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            Button(onClick = { onConfirm(pass) }, enabled = pass.length >= 6) {
                Text("Lanjutkan")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Batal") } },
    )
}
