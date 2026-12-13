package com.cleanvault.app

import android.Manifest
import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.speech.RecognizerIntent
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil.compose.AsyncImage
import com.cleanvault.app.data.VaultDocument
import com.cleanvault.app.data.VaultRepository
import com.cleanvault.app.data.CloudSyncMode
import com.cleanvault.app.data.LockCrypto
import com.cleanvault.app.theme.*
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.Scope
import com.google.mlkit.vision.documentscanner.GmsDocumentScannerOptions
import com.google.mlkit.vision.documentscanner.GmsDocumentScannerOptions.RESULT_FORMAT_JPEG
import com.google.mlkit.vision.documentscanner.GmsDocumentScannerOptions.RESULT_FORMAT_PDF
import com.google.mlkit.vision.documentscanner.GmsDocumentScannerOptions.SCANNER_MODE_FULL
import com.google.mlkit.vision.documentscanner.GmsDocumentScanning
import com.google.mlkit.vision.documentscanner.GmsDocumentScanningResult
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class AppScreen {
    HOME,
    FILE_IN,
    ESSENTIALS,
    TEMPORARY,
    LOCKED,
    FILE_CABINET
}

private sealed class PinAction {
    data class OpenDoc(val doc: VaultDocument) : PinAction()
    data class EditDoc(val doc: VaultDocument) : PinAction()
    data class DownloadDoc(val doc: VaultDocument) : PinAction()
    data class ShareDoc(val doc: VaultDocument) : PinAction()
    data class DeleteDoc(val doc: VaultDocument) : PinAction()
    data class LockDoc(val doc: VaultDocument) : PinAction()
    data class UnlockDoc(val doc: VaultDocument) : PinAction()
    object SaveNewLockedFile : PinAction()
    object ChangePinFromSettings : PinAction()
}

class MainActivity : ComponentActivity() {
    private val incomingIntentState = mutableStateOf<Intent?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(
                android.graphics.Color.TRANSPARENT,
                android.graphics.Color.TRANSPARENT
            ),
            navigationBarStyle = SystemBarStyle.light(
                android.graphics.Color.TRANSPARENT,
                android.graphics.Color.TRANSPARENT
            )
        )
        super.onCreate(savedInstanceState)
        incomingIntentState.value = intent
        setContent {
            val context = this
            val prefs = remember { context.getSharedPreferences("clean_vault_prefs", Context.MODE_PRIVATE) }
            var isHebrew by remember { mutableStateOf(prefs.getBoolean("KEY_HEBREW", false)) }
            val currentDensity = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(
                    density = currentDensity.density,
                    fontScale = 1.0f
                ),
                LocalLayoutDirection provides (if (isHebrew) LayoutDirection.Rtl else LayoutDirection.Ltr)
            ) {
                CleanVaultTheme {
                    MainScreen(
                        incomingIntent = incomingIntentState.value,
                        onIntentHandled = { incomingIntentState.value = null },
                        isHebrew = isHebrew,
                        onToggleHebrew = {
                            val next = !isHebrew
                            isHebrew = next
                            prefs.edit().putBoolean("KEY_HEBREW", next).apply()
                        }
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        incomingIntentState.value = intent
    }
}

fun getFileTypeIcon(doc: VaultDocument): String {
    val path = doc.filePath.lowercase()
    val name = doc.fileName.lowercase()
    val mime = doc.mimeType.lowercase()
    return when {
        path.endsWith(".txt") || name.endsWith(".txt") || mime.startsWith("text/") -> "📝"
        path.endsWith(".pdf") || name.endsWith(".pdf") || mime.contains("pdf") -> "📄"
        else -> "🖼️"
    }
}

@Composable
fun ScanReticleIcon(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val cornerLen = w * 0.25f
        val stroke = 3.dp.toPx()
        val white = Color.White
        val yellow = Color(0xFFFFD54F)

        // Corners
        drawLine(white, Offset(0f, cornerLen), Offset(0f, 0f), strokeWidth = stroke)
        drawLine(white, Offset(0f, 0f), Offset(cornerLen, 0f), strokeWidth = stroke)

        drawLine(white, Offset(w - cornerLen, 0f), Offset(w, 0f), strokeWidth = stroke)
        drawLine(white, Offset(w, 0f), Offset(w, cornerLen), strokeWidth = stroke)

        drawLine(white, Offset(0f, h - cornerLen), Offset(0f, h), strokeWidth = stroke)
        drawLine(white, Offset(0f, h), Offset(cornerLen, h), strokeWidth = stroke)

        drawLine(white, Offset(w - cornerLen, h), Offset(w, h), strokeWidth = stroke)
        drawLine(white, Offset(w, h), Offset(w, h - cornerLen), strokeWidth = stroke)

        // Inner dashed rect
        val inset = w * 0.22f
        drawRoundRect(
            color = white.copy(alpha = 0.85f),
            topLeft = Offset(inset, inset),
            size = Size(w - inset * 2, h - inset * 2),
            cornerRadius = CornerRadius(6.dp.toPx()),
            style = Stroke(
                width = 2.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f))
            )
        )

        // Laser scan line across center
        drawLine(
            color = yellow,
            start = Offset(w * 0.1f, h * 0.5f),
            end = Offset(w * 0.9f, h * 0.5f),
            strokeWidth = 3.dp.toPx()
        )
    }
}

@Composable
fun NeonHandle(width: Dp, height: Dp) {
    Box(
        modifier = Modifier
            .width(width)
            .height(height)
            .clip(RoundedCornerShape(20.dp))
            .background(NeonAmberHandle),
        contentAlignment = Alignment.TopCenter
    ) {
        Box(
            modifier = Modifier
                .padding(top = 2.dp, start = 8.dp, end = 8.dp)
                .fillMaxWidth()
                .height(3.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(Color.White.copy(alpha = 0.7f))
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun StreamlinedDocCard(
    doc: VaultDocument,
    onOpen: () -> Unit,
    onDownload: () -> Unit,
    onEdit: () -> Unit,
    onTogglePin: () -> Unit,
    onToggleTemporary: () -> Unit,
    onToggleLock: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onOpen),
        shape = RoundedCornerShape(18.dp),
        color = CardWhite,
        shadowElevation = 2.5.dp,
        border = androidx.compose.foundation.BorderStroke(1.dp, if (doc.isLocked) LockBlue.copy(alpha = 0.35f) else BorderColor)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // Main Top Row: Icon, File Name (in Plus Jakarta Sans), Date and Cloud synced indicator
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = getFileTypeIcon(doc),
                        fontSize = 22.sp
                    )
                    Text(
                        text = doc.name,
                        fontFamily = PlusJakartaSans,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = TextDark,
                        letterSpacing = (-0.2).sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (doc.isLocked) {
                        Icon(
                            imageVector = Icons.Filled.Lock,
                            contentDescription = "Locked",
                            tint = LockBlue,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    modifier = Modifier.padding(start = 8.dp)
                ) {
                    if (doc.date.isNotBlank()) {
                        Text(
                            text = doc.date,
                            fontFamily = PlusJakartaSans,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            color = TextSubtle
                        )
                    }
                    if (doc.isSynced || doc.driveFileId != null) {
                        Text("☁️", fontSize = 13.sp)
                    }
                }
            }

            // Streamlined Centered Action Row: Download, Edit, Pin, Temporary, Lock, Share, Delete
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 2.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // 1. Download
                IconButton(
                    onClick = onDownload,
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Download,
                        contentDescription = "Download",
                        tint = PurpleDark,
                        modifier = Modifier.size(18.dp)
                    )
                }

                // 2. Edit
                IconButton(
                    onClick = onEdit,
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Edit,
                        contentDescription = "Edit",
                        tint = PurpleDark,
                        modifier = Modifier.size(17.dp)
                    )
                }

                // 3. Pin (RED when pinned!)
                IconButton(
                    onClick = onTogglePin,
                    modifier = Modifier.size(34.dp)
                ) {
                    if (doc.isPinned) {
                        Icon(
                            imageVector = Icons.Filled.PushPin,
                            contentDescription = "Pinned",
                            tint = RedPin,
                            modifier = Modifier.size(19.dp)
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Filled.PushPin,
                            contentDescription = "Unpinned",
                            tint = TextSubtle.copy(alpha = 0.35f),
                            modifier = Modifier.size(19.dp).rotate(45f)
                        )
                    }
                }

                // 4. Temporary (AMBER when marked temporary!)
                IconButton(
                    onClick = onToggleTemporary,
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.HourglassBottom,
                        contentDescription = if (doc.isTemporary) "Temporary" else "Mark Temporary",
                        tint = if (doc.isTemporary) AmberGold else TextSubtle.copy(alpha = 0.35f),
                        modifier = Modifier.size(19.dp)
                    )
                }

                // 5. Lock (BLUE when locked!)
                IconButton(
                    onClick = onToggleLock,
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(
                        imageVector = if (doc.isLocked) Icons.Filled.Lock else Icons.Filled.LockOpen,
                        contentDescription = if (doc.isLocked) "Locked" else "Lock file",
                        tint = if (doc.isLocked) LockBlue else TextSubtle.copy(alpha = 0.35f),
                        modifier = Modifier.size(18.dp)
                    )
                }

                // 6. Share
                IconButton(
                    onClick = onShare,
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Share,
                        contentDescription = "Share",
                        tint = PurpleDark,
                        modifier = Modifier.size(17.dp)
                    )
                }

                // 7. Delete
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Delete,
                        contentDescription = "Delete",
                        tint = RedPin.copy(alpha = 0.85f),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun MainScreen(
    incomingIntent: Intent? = null,
    onIntentHandled: () -> Unit = {},
    isHebrew: Boolean = false,
    onToggleHebrew: () -> Unit = {}
) {
    val context = LocalContext.current
    val repository = remember { VaultRepository(context) }
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current

    var documents by remember { mutableStateOf(repository.getDocuments()) }
    var isSyncing by remember { mutableStateOf(false) }
    var syncRequested by remember { mutableStateOf(false) }
    var cloudSyncStatus by remember { mutableStateOf(repository.getCloudSyncStatus()) }

    var currentScreen by remember { mutableStateOf(AppScreen.HOME) }

    var selectedTempFile by remember { mutableStateOf<File?>(null) }
    var selectedMimeType by remember { mutableStateOf("image/jpeg") }
    var scanAsPdf by remember { mutableStateOf(true) }

    var docNameText by remember { mutableStateOf("") }
    var labelsText by remember { mutableStateOf("") }
    var isPinned by remember { mutableStateOf(false) }
    var isTemporary by remember { mutableStateOf(false) }
    var isLocked by remember { mutableStateOf(false) }

    var showSettingsModal by remember { mutableStateOf(false) }
    var cabinetSearchQuery by remember { mutableStateOf("") }
    var cabinetFilterPinnedOnly by remember { mutableStateOf(false) }
    var cabinetFilterTempOnly by remember { mutableStateOf(false) }
    var cabinetFilterLockedOnly by remember { mutableStateOf(false) }
    var pendingPinAction by remember { mutableStateOf<PinAction?>(null) }
    var activeNotePin by remember { mutableStateOf<String?>(null) }
    var partnerInviteEmail by remember { mutableStateOf("") }
    var isInvitingPartner by remember { mutableStateOf(false) }
    var linkedCabinetOwnerEmail by remember { mutableStateOf(repository.getCabinetOwnerEmail()) }

    // Rename Dialog state
    var docToRename by remember { mutableStateOf<VaultDocument?>(null) }
    var docToDelete by remember { mutableStateOf<VaultDocument?>(null) }
    var showTrash by remember { mutableStateOf(false) }
    var trashedDocuments by remember { mutableStateOf(repository.getTrash()) }
    var isUpdatingTrash by remember { mutableStateOf(false) }

    // Quick Note Dialog & Reader state
    var showNoteDialog by remember { mutableStateOf(false) }
    var noteTitleInput by remember { mutableStateOf("") }
    var noteBodyInput by remember { mutableStateOf("") }
    var noteDocToView by remember { mutableStateOf<VaultDocument?>(null) }
    var noteEditText by remember { mutableStateOf("") }
    var isEditingNote by remember { mutableStateOf(false) }

    // System Back Gesture handling: if inside sub-screens, back returns to HOME
    BackHandler(enabled = currentScreen != AppScreen.HOME) {
        currentScreen = AppScreen.HOME
    }

    // Handle Incoming Shares (from other apps: PDFs, images, docs)
    LaunchedEffect(incomingIntent) {
        val intent = incomingIntent ?: return@LaunchedEffect
        val action = intent.action
        if (action == Intent.ACTION_SEND || action == Intent.ACTION_SEND_MULTIPLE) {
            handleIncomingShare(
                context = context,
                intent = intent,
                onFileSelected = { file, mime, name ->
                    selectedTempFile = file
                    selectedMimeType = mime
                    if (docNameText.isBlank() && name.isNotBlank()) {
                        docNameText = name
                    }
                    currentScreen = AppScreen.FILE_IN
                    Toast.makeText(context, "Received document: ${file.name}", Toast.LENGTH_SHORT).show()
                }
            )
            onIntentHandled()
        }
    }

    var hasFullDriveScope by remember { mutableStateOf(repository.hasFullDriveScope()) }
    var lastDriveFolderId by remember { mutableStateOf(repository.getGoogleFolderId()) }
    var lastDriveRemoteCount by remember { mutableStateOf(repository.getLastDriveRemoteCount()) }
    var pendingDriveConsentIntent by remember { mutableStateOf<Intent?>(null) }
    var launchDriveConsent: ((Intent) -> Unit)? = null

    // Cloud Sync Runner
    fun triggerSync(silent: Boolean = false) {
        val hasCloud = repository.hasCloudConnection()
        if (!hasCloud) {
            if (!silent) {
                Toast.makeText(context, "Connect Google Drive in Settings ⚙️ to sync", Toast.LENGTH_SHORT).show()
                showSettingsModal = true
            }
            return
        }
        if (isSyncing) {
            syncRequested = true
            return
        }

        isSyncing = true
        scope.launch {
            try {
                do {
                    syncRequested = false
                    val result = repository.syncWithCloud()
                    documents = repository.getDocuments()
                    cloudSyncStatus = repository.getCloudSyncStatus()
                    result.onSuccess { summary ->
                        hasFullDriveScope = summary.hasFullDriveScope
                        if (summary.folderId.isNotBlank()) {
                            lastDriveFolderId = summary.folderId
                        }
                        if (summary.remoteCount >= 0) {
                            lastDriveRemoteCount = summary.remoteCount
                        }
                        pendingDriveConsentIntent = summary.pendingConsentIntent
                    }
                    if (!silent) {
                        val consentIntent = result.getOrNull()?.pendingConsentIntent
                        if (consentIntent != null) {
                            Toast.makeText(context, "Grant full Google Drive access to sync Desktop files", Toast.LENGTH_LONG).show()
                            launchDriveConsent?.invoke(consentIntent)
                        } else {
                            val message = result.fold(
                                onSuccess = { summary ->
                                    when {
                                        summary.failed > 0 -> "Sync incomplete. ${summary.failed} files need retry."
                                        summary.downloaded > 0 || summary.uploaded > 0 ->
                                            "Synced ${summary.downloaded} new and ${summary.uploaded} uploaded"
                                        !summary.hasFullDriveScope ->
                                            "Synced ${summary.remoteCount} Drive files (limited access — grant full access in Settings)"
                                        else -> "Clean Filing up to date"
                                    }
                                },
                                onFailure = { "Sync failed. Tap Retry in the File Cabinet." }
                            )
                            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
                        }
                    }
                } while (syncRequested && repository.hasCloudConnection())
            } finally {
                isSyncing = false
            }
        }
    }

    fun isDocEffectivelyLocked(doc: VaultDocument): Boolean {
        return doc.isLocked || LockCrypto.isEncryptedFile(File(doc.filePath))
    }

    fun handleDocOpen(doc: VaultDocument) {
        if (isDocEffectivelyLocked(doc)) {
            pendingPinAction = PinAction.OpenDoc(doc)
        } else if (doc.filePath.endsWith(".txt", ignoreCase = true) || doc.fileName.endsWith(".txt", ignoreCase = true)) {
            activeNotePin = null
            isEditingNote = false
            noteDocToView = doc
        } else {
            scope.launch { openDocumentFile(context, doc, repository) }
        }
    }

    fun handleDocDownload(doc: VaultDocument) {
        if (isDocEffectivelyLocked(doc)) {
            pendingPinAction = PinAction.DownloadDoc(doc)
        } else {
            downloadDocumentToStorage(context, doc)
        }
    }

    fun handleDocEdit(doc: VaultDocument) {
        if (isDocEffectivelyLocked(doc)) {
            pendingPinAction = PinAction.EditDoc(doc)
        } else if (doc.filePath.endsWith(".txt", ignoreCase = true) || doc.fileName.endsWith(".txt", ignoreCase = true)) {
            activeNotePin = null
            isEditingNote = true
            noteDocToView = doc
        } else {
            docToRename = doc
        }
    }

    fun handleDocShare(doc: VaultDocument) {
        if (isDocEffectivelyLocked(doc)) {
            pendingPinAction = PinAction.ShareDoc(doc)
        } else {
            shareDocumentFile(context, doc)
        }
    }

    fun handleDocToggleLock(doc: VaultDocument) {
        pendingPinAction = if (isDocEffectivelyLocked(doc)) PinAction.UnlockDoc(doc) else PinAction.LockDoc(doc)
    }

    fun handleDocDelete(doc: VaultDocument) {
        if (isDocEffectivelyLocked(doc)) {
            pendingPinAction = PinAction.DeleteDoc(doc)
        } else {
            docToDelete = doc
        }
    }

    // Google Sign-In state & Launcher
    var googleAccountEmail by remember { mutableStateOf(repository.getGoogleEmail()) }

    val driveConsentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            pendingDriveConsentIntent = null
            Toast.makeText(context, "Google Drive permission updated! Syncing...", Toast.LENGTH_SHORT).show()
            triggerSync(silent = false)
        } else {
            Toast.makeText(context, "Full Google Drive permission was not granted.", Toast.LENGTH_SHORT).show()
        }
    }
    launchDriveConsent = { intent -> driveConsentLauncher.launch(intent) }

    val googleSignInLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val task = GoogleSignIn.getSignedInAccountFromIntent(result.data)
        try {
            val account = task.getResult(ApiException::class.java)
            if (account != null && account.email != null) {
                repository.setGoogleAccount(account.email)
                googleAccountEmail = account.email!!
                Toast.makeText(context, "Connected as ${account.email}! Syncing...", Toast.LENGTH_SHORT).show()
                triggerSync(silent = false)
            }
        } catch (e: ApiException) {
            Toast.makeText(context, "Sign in failed (${e.statusCode}): ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    fun startGoogleSignIn() {
        val gso = GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
            .requestEmail()
            .requestScopes(
                Scope("https://www.googleapis.com/auth/drive.file"),
                Scope("https://www.googleapis.com/auth/drive")
            )
            .build()
        val client = GoogleSignIn.getClient(context, gso)
        googleSignInLauncher.launch(client.signInIntent)
    }

    fun disconnectGoogleAccount() {
        val gso = GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
            .requestEmail()
            .requestScopes(
                Scope("https://www.googleapis.com/auth/drive.file"),
                Scope("https://www.googleapis.com/auth/drive")
            )
            .build()
        val client = GoogleSignIn.getClient(context, gso)
        val clearLocalState = {
            repository.setGoogleAccount(null, null)
            googleAccountEmail = ""
            hasFullDriveScope = false
            lastDriveFolderId = ""
            lastDriveRemoteCount = -1
            pendingDriveConsentIntent = null
            Toast.makeText(context, "Disconnected Google Drive", Toast.LENGTH_SHORT).show()
        }
        client.revokeAccess().addOnCompleteListener {
            client.signOut().addOnCompleteListener {
                clearLocalState()
            }
        }
    }

    // Auto sync on Open (ON_START) and on Close/Background (ON_STOP)
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> {
                    triggerSync(silent = true)
                }
                Lifecycle.Event.ON_STOP -> {
                    triggerSync(silent = true)
                }
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    // Speech recognition launchers
    val speechLauncherName = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        if (res.resultCode == Activity.RESULT_OK) {
            val spoken = res.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull() ?: ""
            if (spoken.isNotBlank()) {
                docNameText = if (docNameText.isBlank()) spoken else "$docNameText $spoken"
            }
        }
    }

    val speechLauncherLabels = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        if (res.resultCode == Activity.RESULT_OK) {
            val spoken = res.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull() ?: ""
            if (spoken.isNotBlank()) {
                labelsText = if (labelsText.isBlank()) spoken else "$labelsText $spoken"
            }
        }
    }

    fun startSpeech(isForName: Boolean) {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_PROMPT, if (isForName) "Speak Document Name" else "Speak Labels")
        }
        try {
            if (isForName) speechLauncherName.launch(intent) else speechLauncherLabels.launch(intent)
        } catch (_: Exception) {
            Toast.makeText(context, "Voice input not available", Toast.LENGTH_SHORT).show()
        }
    }

    val speechLauncherNote = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        if (res.resultCode == Activity.RESULT_OK) {
            val spoken = res.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull() ?: ""
            if (spoken.isNotBlank()) {
                noteBodyInput = if (noteBodyInput.isBlank()) spoken else "$noteBodyInput $spoken"
            }
        }
    }

    fun startSpeechNote() {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Speak Note Content")
        }
        try {
            speechLauncherNote.launch(intent)
        } catch (_: Exception) {
            Toast.makeText(context, "Voice input not available", Toast.LENGTH_SHORT).show()
        }
    }

    val speechLauncherNoteEdit = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        if (res.resultCode == Activity.RESULT_OK) {
            val spoken = res.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull() ?: ""
            if (spoken.isNotBlank()) {
                noteEditText = if (noteEditText.isBlank()) spoken else "$noteEditText $spoken"
            }
        }
    }

    fun startSpeechNoteEdit() {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Speak Note Content")
        }
        try {
            speechLauncherNoteEdit.launch(intent)
        } catch (_: Exception) {
            Toast.makeText(context, "Voice input not available", Toast.LENGTH_SHORT).show()
        }
    }

    // Safe Camera Launcher
    var cameraTempUri by remember { mutableStateOf<Uri?>(null) }
    var cameraTempFile by remember { mutableStateOf<File?>(null) }

    val cameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { success ->
        if (success && cameraTempFile != null && cameraTempFile!!.exists() && cameraTempFile!!.length() > 0) {
            selectedTempFile = cameraTempFile
            selectedMimeType = "image/jpeg"
        }
    }

    fun launchCamera() {
        try {
            val temp = File(context.cacheDir, "camera_snap_${System.currentTimeMillis()}.jpg")
            if (temp.exists()) temp.delete()
            temp.createNewFile()
            cameraTempFile = temp
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", temp)
            cameraTempUri = uri
            cameraLauncher.launch(uri)
        } catch (e: Exception) {
            Toast.makeText(context, "Camera error: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) {
            launchCamera()
        } else {
            Toast.makeText(context, "Camera permission needed to snap photos", Toast.LENGTH_SHORT).show()
        }
    }

    fun handleCameraClick() {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            launchCamera()
        } else {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    // Google Play Services ML Kit Document Scanner
    val scannerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { activityResult ->
        if (activityResult.resultCode == Activity.RESULT_OK) {
            val result = GmsDocumentScanningResult.fromActivityResultIntent(activityResult.data)
            val pdf = result?.pdf
            if (scanAsPdf && pdf != null) {
                try {
                    val tempPdf = File(context.cacheDir, "scan_${System.currentTimeMillis()}.pdf")
                    context.contentResolver.openInputStream(pdf.uri)?.use { input ->
                        FileOutputStream(tempPdf).use { output -> input.copyTo(output) }
                    }
                    selectedTempFile = tempPdf
                    selectedMimeType = "application/pdf"
                    if (docNameText.isBlank()) {
                        val timeStamp = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date())
                        docNameText = "Scan $timeStamp"
                    }
                    Toast.makeText(context, "Scanned ${pdf.pageCount} page(s) to PDF 📄", Toast.LENGTH_SHORT).show()
                } catch (e: Exception) {
                    Toast.makeText(context, "Failed to save PDF: ${e.message}", Toast.LENGTH_SHORT).show()
                }
            } else {
                val pageUri = result?.pages?.firstOrNull()?.imageUri
                if (pageUri != null) {
                    try {
                        val tempJpg = File(context.cacheDir, "scan_${System.currentTimeMillis()}.jpg")
                        context.contentResolver.openInputStream(pageUri)?.use { input ->
                            FileOutputStream(tempJpg).use { output -> input.copyTo(output) }
                        }
                        selectedTempFile = tempJpg
                        selectedMimeType = "image/jpeg"
                        if (docNameText.isBlank()) {
                            val timeStamp = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date())
                            docNameText = "Scan $timeStamp"
                        }
                        Toast.makeText(context, "Scanned & cropped image to JPG 🖼️", Toast.LENGTH_SHORT).show()
                    } catch (e: Exception) {
                        Toast.makeText(context, "Failed to save scan: ${e.message}", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
    }

    fun launchDocumentScanner() {
        try {
            val optionsBuilder = GmsDocumentScannerOptions.Builder()
                .setGalleryImportAllowed(true)
                .setScannerMode(SCANNER_MODE_FULL)

            if (scanAsPdf) {
                optionsBuilder.setPageLimit(100)
                optionsBuilder.setResultFormats(RESULT_FORMAT_PDF)
            } else {
                optionsBuilder.setPageLimit(1)
                optionsBuilder.setResultFormats(RESULT_FORMAT_JPEG)
            }

            val options = optionsBuilder.build()

            val activity = context as? Activity
            if (activity == null) {
                handleCameraClick()
                return
            }

            val client = GmsDocumentScanning.getClient(options)
            client.getStartScanIntent(activity)
                .addOnSuccessListener { intentSender ->
                    scannerLauncher.launch(
                        IntentSenderRequest.Builder(intentSender).build()
                    )
                }
                .addOnFailureListener { e ->
                    Toast.makeText(context, "Document scanner unavailable, using camera", Toast.LENGTH_SHORT).show()
                    handleCameraClick()
                }
        } catch (e: Exception) {
            handleCameraClick()
        }
    }

    // File Picker
    val filePickerLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) {
            try {
                val type = context.contentResolver.getType(uri) ?: "application/octet-stream"
                val ext = if (type.contains("pdf")) "pdf" else if (type.contains("png")) "png" else "jpg"
                val temp = File(context.cacheDir, "picked_file_${System.currentTimeMillis()}.$ext")
                context.contentResolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(temp).use { output -> input.copyTo(output) }
                }
                selectedTempFile = temp
                selectedMimeType = type
                if (docNameText.isBlank()) {
                    docNameText = uri.lastPathSegment?.substringAfterLast('/')?.substringBeforeLast('.') ?: ""
                }
            } catch (e: Exception) {
                Toast.makeText(context, "Could not open file", Toast.LENGTH_SHORT).show()
            }
        }
    }

    // Sync animation
    val infiniteTransition = rememberInfiniteTransition(label = "sync")
    val syncRotation by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(1000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "rotation"
    )

    Scaffold(
        containerColor = ClayAppBg,
        contentWindowInsets = WindowInsets(0, 0, 0, 0)
    ) { _ ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 6.dp)
        ) {
            when (currentScreen) {
                // ============================================
                // SCREEN 1: HOME (THE 3D CLAY CABINET)
                // ============================================
                AppScreen.HOME -> {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        // Professional App Header Card (App Icon, Clean Filing, STUDIO badge, Document filing system subheader)
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 8.dp),
                            shape = RoundedCornerShape(20.dp),
                            color = CardWhite,
                            shadowElevation = 3.dp,
                            border = androidx.compose.foundation.BorderStroke(1.dp, BorderColor)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                // Left: App Icon + Clean Filing + STUDIO badge + Subtitle
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Image(
                                        painter = painterResource(id = R.drawable.app_icon),
                                        contentDescription = "Clean Filing",
                                        modifier = Modifier
                                            .size(42.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .border(1.dp, BorderColor, RoundedCornerShape(12.dp)),
                                        contentScale = ContentScale.Crop
                                    )
                                    Column(verticalArrangement = Arrangement.Center) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(
                                                text = "Clean Filing",
                                                fontSize = 17.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = TextDark
                                            )
                                            Surface(
                                                shape = RoundedCornerShape(8.dp),
                                                color = PurpleAccent.copy(alpha = 0.15f),
                                                border = androidx.compose.foundation.BorderStroke(0.8.dp, PurpleAccent.copy(alpha = 0.5f))
                                            ) {
                                                Text(
                                                    text = "STUDIO",
                                                    fontSize = 9.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = PurpleDark,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.5.dp)
                                                )
                                            }
                                        }
                                        Text(
                                            text = if (isHebrew) "מערכת תיוק מסמכים" else "Document filing system",
                                            fontSize = 11.5.sp,
                                            color = TextSubtle,
                                            fontWeight = FontWeight.Medium
                                        )
                                    }
                                }

                                // Right: Language, Sync & Settings buttons
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    // Language Toggle Button (IL / US)
                                    IconButton(
                                        onClick = onToggleHebrew,
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Text(if (isHebrew) "🇺🇸" else "🇮🇱", fontSize = 16.sp)
                                    }

                                    val hasCloud = repository.hasCloudConnection()
                                    // Sync Button with animated rotation
                                    IconButton(
                                        onClick = { triggerSync(silent = false) },
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(
                                            Icons.Filled.Sync,
                                            contentDescription = "Sync",
                                            tint = if (isSyncing) AmberGold else if (hasCloud) EmeraldGreen else TextSubtle,
                                            modifier = if (isSyncing) Modifier.rotate(syncRotation) else Modifier
                                        )
                                    }

                                    // Settings Button
                                    IconButton(
                                        onClick = { showSettingsModal = true },
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(
                                            Icons.Filled.Settings,
                                            contentDescription = "Settings",
                                            tint = TextSubtle
                                        )
                                    }
                                }
                            }
                        }

                        // 3D Clay Cabinet Casing
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                                .padding(bottom = 6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .fillMaxHeight()
                                    .clip(RoundedCornerShape(38.dp))
                                    .background(ClayCabinetGradient)
                                    .border(1.5.dp, Color.White.copy(alpha = 0.35f), RoundedCornerShape(38.dp))
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                // Drawer 1: IN (Scan & File)
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .weight(1.25f)
                                        .clip(RoundedCornerShape(32.dp))
                                        .background(ClaySlotBg)
                                        .padding(4.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .clip(RoundedCornerShape(28.dp))
                                            .background(ClayDrawerGradient)
                                            .clickable { currentScreen = AppScreen.FILE_IN },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.Center
                                        ) {
                                            NeonHandle(width = 110.dp, height = 14.dp)
                                            Spacer(modifier = Modifier.height(6.dp))
                                            Text(
                                                text = if (isHebrew) "קליטה" else "IN",
                                                color = Color.White,
                                                fontSize = 16.sp,
                                                fontWeight = FontWeight.Black,
                                                letterSpacing = 2.5.sp
                                            )
                                            Text(
                                                text = if (isHebrew) "סריקה ותיוק" else "Scan & File",
                                                color = PillLavender,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                }

                                // Drawer 2: ESSENTIALS (Pinned)
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .weight(0.95f)
                                        .clip(RoundedCornerShape(32.dp))
                                        .background(ClaySlotBg)
                                        .padding(4.dp)
                                 ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .clip(RoundedCornerShape(28.dp))
                                            .background(ClayDrawerGradient)
                                            .clickable { currentScreen = AppScreen.ESSENTIALS },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.Center
                                        ) {
                                            NeonHandle(width = 80.dp, height = 12.dp)
                                            Spacer(modifier = Modifier.height(5.dp))
                                            Text(
                                                text = if (isHebrew) "📌 חשובים" else "📌 ESSENTIALS",
                                                color = Color.White,
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.Black,
                                                letterSpacing = 1.5.sp
                                            )
                                            Text(
                                                text = if (isHebrew) "${documents.count { it.isPinned }} קבצים נעוצים" else "${documents.count { it.isPinned }} pinned files",
                                                color = PillLavender,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                }

                                // Drawer 3: OUT (Archive / Cabinet)
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .weight(1.25f)
                                        .clip(RoundedCornerShape(32.dp))
                                        .background(ClaySlotBg)
                                        .padding(4.dp)
                                 ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .clip(RoundedCornerShape(28.dp))
                                            .background(ClayDrawerGradient)
                                            .clickable { currentScreen = AppScreen.FILE_CABINET },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.Center,
                                            modifier = Modifier.padding(bottom = 28.dp)
                                        ) {
                                            NeonHandle(width = 110.dp, height = 14.dp)
                                            Spacer(modifier = Modifier.height(6.dp))
                                            Text(
                                                text = if (isHebrew) "ארכיון" else "FILES",
                                                color = Color.White,
                                                fontSize = 16.sp,
                                                fontWeight = FontWeight.Black,
                                                letterSpacing = 2.5.sp
                                            )
                                            Text(
                                                text = if (isHebrew) "${documents.size} מסמכים" else "${documents.size} documents",
                                                color = PillLavender,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }

                                        // Tiny Rectangular Subdrawer on Bottom-Left Corner for Temporary Files (icon-only)
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.BottomStart)
                                                .padding(10.dp)
                                                .clip(RoundedCornerShape(16.dp))
                                                .background(ClaySlotBg)
                                                .padding(3.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .width(104.dp)
                                                    .clip(RoundedCornerShape(13.dp))
                                                    .background(ClayDrawerGradient)
                                                    .clickable { currentScreen = AppScreen.TEMPORARY }
                                                    .padding(vertical = 7.dp),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Column(
                                                    horizontalAlignment = Alignment.CenterHorizontally,
                                                    verticalArrangement = Arrangement.spacedBy(3.dp)
                                                ) {
                                                    NeonHandle(width = 48.dp, height = 4.dp)
                                                    Icon(
                                                        imageVector = Icons.Filled.HourglassBottom,
                                                        contentDescription = if (isHebrew) "קבצים זמניים" else "Temporary Files",
                                                        tint = NeonAmberTop,
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                }
                                            }
                                        }

                                        // Tiny Rectangular Subdrawer on Bottom-Right Corner for Locked Files (icon-only)
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.BottomEnd)
                                                .padding(10.dp)
                                                .clip(RoundedCornerShape(16.dp))
                                                .background(ClaySlotBg)
                                                .padding(3.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .width(104.dp)
                                                    .clip(RoundedCornerShape(13.dp))
                                                    .background(ClayDrawerGradient)
                                                    .clickable { currentScreen = AppScreen.LOCKED }
                                                    .padding(vertical = 7.dp),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Column(
                                                    horizontalAlignment = Alignment.CenterHorizontally,
                                                    verticalArrangement = Arrangement.spacedBy(3.dp)
                                                ) {
                                                    NeonHandle(width = 48.dp, height = 4.dp)
                                                    Icon(
                                                        imageVector = Icons.Filled.Lock,
                                                        contentDescription = if (isHebrew) "קבצים נעולים" else "Locked Files",
                                                        tint = LockIconGlow,
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // ============================================
                // SCREEN 2: "FILE" (CENTERED SCAN VIEW & INTAKE)
                // ============================================
                AppScreen.FILE_IN -> {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        // Sub-screen header
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = CardWhite,
                                shadowElevation = 3.dp,
                                modifier = Modifier
                                    .size(42.dp)
                                    .clickable {
                                        currentScreen = AppScreen.HOME
                                        selectedTempFile = null
                                    }
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text("✕", fontSize = 18.sp, fontWeight = FontWeight.Black, color = TextDark)
                                }
                            }
                            Text(
                                text = if (isHebrew) "תיוק מסמך" else "File",
                                fontSize = 22.sp,
                                fontWeight = FontWeight.Black,
                                color = TextDark
                            )
                        }

                        if (selectedTempFile == null) {
                            // Format Toggle Pill [ PDF | JPG ]
                            Box(
                                modifier = Modifier.fillMaxWidth(),
                                contentAlignment = Alignment.Center
                            ) {
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(24.dp))
                                        .background(PillLavender)
                                        .padding(4.dp)
                                        .width(160.dp),
                                    horizontalArrangement = Arrangement.SpaceEvenly
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(20.dp))
                                            .background(if (scanAsPdf) CardWhite else Color.Transparent)
                                            .clickable { scanAsPdf = true }
                                            .padding(vertical = 6.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            "PDF",
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Black,
                                            color = if (scanAsPdf) PurpleDark else ClaySlotBg
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(20.dp))
                                            .background(if (!scanAsPdf) CardWhite else Color.Transparent)
                                            .clickable { scanAsPdf = false }
                                            .padding(vertical = 6.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            "JPG",
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Black,
                                            color = if (!scanAsPdf) PurpleDark else ClaySlotBg
                                        )
                                    }
                                }
                            }

                            // Centered Large Scan Area
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f)
                                    .padding(vertical = 18.dp)
                                    .clip(RoundedCornerShape(38.dp))
                                    .background(ClayScanCardGradient)
                                    .clickable { launchDocumentScanner() },
                                contentAlignment = Alignment.Center
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(96.dp)
                                            .clip(RoundedCornerShape(30.dp))
                                            .background(Color.White.copy(alpha = 0.18f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        ScanReticleIcon(modifier = Modifier.size(48.dp))
                                    }
                                    Spacer(modifier = Modifier.height(16.dp))
                                    Text(
                                        text = if (isHebrew) "סריקת מסמך" else "Scan Document",
                                        fontSize = 22.sp,
                                        fontWeight = FontWeight.Black,
                                        color = Color.White
                                    )
                                }
                            }

                            // Clay Action Row: 📷 Quick Photo, 📁 Choose File, 📝 Quick Note
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 8.dp),
                                horizontalArrangement = Arrangement.SpaceAround
                            ) {
                                Surface(
                                    modifier = Modifier
                                        .size(72.dp)
                                        .clip(RoundedCornerShape(26.dp))
                                        .clickable { handleCameraClick() },
                                    shape = RoundedCornerShape(26.dp),
                                    color = CardWhite,
                                    shadowElevation = 4.dp
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text("📷", fontSize = 30.sp)
                                    }
                                }

                                Surface(
                                    modifier = Modifier
                                        .size(72.dp)
                                        .clip(RoundedCornerShape(26.dp))
                                        .clickable { filePickerLauncher.launch("*/*") },
                                    shape = RoundedCornerShape(26.dp),
                                    color = CardWhite,
                                    shadowElevation = 4.dp
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text("📁", fontSize = 30.sp)
                                    }
                                }

                                Surface(
                                    modifier = Modifier
                                        .size(72.dp)
                                        .clip(RoundedCornerShape(26.dp))
                                        .clickable {
                                            noteTitleInput = ""
                                            noteBodyInput = ""
                                            showNoteDialog = true
                                        },
                                    shape = RoundedCornerShape(26.dp),
                                    color = CardWhite,
                                    shadowElevation = 4.dp
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text("📝", fontSize = 30.sp)
                                    }
                                }
                            }
                        } else {
                            // File Intake Form (Expands viewing window to fill screen completely)
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f)
                                    .imePadding(),
                                verticalArrangement = Arrangement.SpaceBetween
                            ) {
                                // Viewing Window (Expanded to fill available space)
                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .weight(1f)
                                        .padding(bottom = 10.dp),
                                    shape = RoundedCornerShape(24.dp),
                                    color = CardWhite,
                                    shadowElevation = 3.dp
                                ) {
                                    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                                        if (selectedMimeType.startsWith("image/")) {
                                            AsyncImage(
                                                model = selectedTempFile,
                                                contentDescription = "Preview",
                                                modifier = Modifier.fillMaxSize().padding(8.dp),
                                                contentScale = ContentScale.Fit
                                            )
                                        } else {
                                            Column(
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                verticalArrangement = Arrangement.Center,
                                                modifier = Modifier.fillMaxSize().padding(16.dp)
                                            ) {
                                                Text(
                                                    if (selectedMimeType.contains("pdf")) "📄" else "📝",
                                                    fontSize = 56.sp
                                                )
                                                Spacer(Modifier.height(8.dp))
                                                val previewExt = selectedTempFile?.extension.orEmpty()
                                                val cleanPreviewLabel = docNameText.trim().let { typed ->
                                                    if (typed.isNotBlank()) {
                                                        if (previewExt.isNotBlank() && !typed.endsWith(".$previewExt", ignoreCase = true)) "$typed.$previewExt" else typed
                                                    } else if (selectedMimeType.contains("pdf")) {
                                                        if (isHebrew) "PDF סרוק" else "Scanned PDF"
                                                    } else if (selectedMimeType.contains("text")) {
                                                        if (isHebrew) "פתק מהיר" else "Quick Note"
                                                    } else {
                                                        if (isHebrew) "קובץ נבחר" else "Selected File"
                                                    }
                                                }
                                                Text(
                                                    cleanPreviewLabel,
                                                    fontSize = 13.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = TextDark,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                    }
                                }

                                // Input & Actions Container
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .verticalScroll(rememberScrollState()),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    // Document Name Input
                                    Surface(
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(20.dp),
                                        color = CardWhite,
                                        shadowElevation = 2.dp
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(if (isHebrew) "שם המסמך" else "Document Name", fontSize = 11.sp, color = TextSubtle, fontWeight = FontWeight.Bold)
                                                BasicTextField(
                                                    value = docNameText,
                                                    onValueChange = { docNameText = it },
                                                    textStyle = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Bold, color = TextDark),
                                                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                                    singleLine = true
                                                )
                                            }
                                            IconButton(onClick = { startSpeech(isForName = true) }) {
                                                Text("🎤", fontSize = 18.sp)
                                            }
                                        }
                                    }

                                    // Labels Input
                                    Surface(
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(20.dp),
                                        color = CardWhite,
                                        shadowElevation = 2.dp
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(if (isHebrew) "תגיות / תוויות" else "Labels / Tags", fontSize = 11.sp, color = TextSubtle, fontWeight = FontWeight.Bold)
                                                BasicTextField(
                                                    value = labelsText,
                                                    onValueChange = { labelsText = it },
                                                    textStyle = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Bold, color = TextDark),
                                                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                                    singleLine = true
                                                )
                                            }
                                            IconButton(onClick = { startSpeech(isForName = false) }) {
                                                Text("🎤", fontSize = 18.sp)
                                            }
                                        }
                                    }

                                    // Pin to Essentials Toggle
                                    Surface(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(20.dp))
                                            .clickable { isPinned = !isPinned },
                                        shape = RoundedCornerShape(20.dp),
                                        color = if (isPinned) Color(0xFFFFEBEE) else CardWhite,
                                        shadowElevation = 2.dp
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Filled.PushPin,
                                                    contentDescription = "Pin",
                                                    tint = if (isPinned) RedPin else TextSubtle.copy(alpha = 0.4f)
                                                )
                                                Text(
                                                    if (isHebrew) "נעץ לחשובים" else "Pin to Essentials",
                                                    fontSize = 13.5.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = if (isPinned) RedPin else TextSubtle
                                                )
                                            }
                                            Switch(
                                                checked = isPinned,
                                                onCheckedChange = { isPinned = it },
                                                colors = SwitchDefaults.colors(checkedThumbColor = RedPin)
                                            )
                                        }
                                    }

                                    // Mark as Temporary Toggle
                                    Surface(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(20.dp))
                                            .clickable { isTemporary = !isTemporary },
                                        shape = RoundedCornerShape(20.dp),
                                        color = if (isTemporary) Color(0xFFFFF8E1) else CardWhite,
                                        shadowElevation = 2.dp
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Filled.HourglassBottom,
                                                    contentDescription = "Temporary",
                                                    tint = if (isTemporary) AmberGold else TextSubtle.copy(alpha = 0.4f)
                                                )
                                                Text(
                                                    if (isHebrew) "סמן כזמני" else "Mark as Temporary",
                                                    fontSize = 13.5.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = if (isTemporary) AmberGold else TextSubtle
                                                )
                                            }
                                            Switch(
                                                checked = isTemporary,
                                                onCheckedChange = { isTemporary = it },
                                                colors = SwitchDefaults.colors(checkedThumbColor = AmberGold)
                                            )
                                        }
                                    }

                                    // Lock with 4-Digit PIN Toggle
                                    Surface(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(20.dp))
                                            .clickable { isLocked = !isLocked },
                                        shape = RoundedCornerShape(20.dp),
                                        color = if (isLocked) SoftBlueBg else CardWhite,
                                        shadowElevation = 2.dp
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Filled.Lock,
                                                    contentDescription = "Lock",
                                                    tint = if (isLocked) LockBlue else TextSubtle.copy(alpha = 0.4f)
                                                )
                                                Text(
                                                    if (isHebrew) "נעל עם קוד (4 ספרות)" else "Lock with 4-Digit PIN",
                                                    fontSize = 13.5.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = if (isLocked) LockBlue else TextSubtle
                                                )
                                            }
                                            Switch(
                                                checked = isLocked,
                                                onCheckedChange = { isLocked = it },
                                                colors = SwitchDefaults.colors(checkedThumbColor = LockBlue)
                                            )
                                        }
                                    }

                                    // Save to Vault Button
                                    Button(
                                        onClick = {
                                            val temp = selectedTempFile
                                            if (temp != null && temp.exists()) {
                                                if (isLocked) {
                                                    pendingPinAction = PinAction.SaveNewLockedFile
                                                } else {
                                                    val finalName = if (docNameText.isNotBlank()) docNameText.trim() else "Document ${SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())}"
                                                    scope.launch {
                                                        repository.saveFileToVault(
                                                            name = finalName,
                                                            notes = labelsText.trim(),
                                                            isPinned = isPinned,
                                                            isTemporary = isTemporary,
                                                            isLocked = false,
                                                            lockPin = null,
                                                            sourceFile = temp,
                                                            mimeType = selectedMimeType
                                                        )
                                                        documents = repository.getDocuments()
                                                        selectedTempFile = null
                                                        docNameText = ""
                                                        labelsText = ""
                                                        isPinned = false
                                                        isTemporary = false
                                                        isLocked = false
                                                        Toast.makeText(context, "Filed to Cabinet! 🗄️", Toast.LENGTH_SHORT).show()
                                                        currentScreen = AppScreen.FILE_CABINET
                                                        triggerSync(silent = true)
                                                    }
                                                }
                                            }
                                        },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(50.dp),
                                        shape = RoundedCornerShape(22.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = PurpleDark)
                                    ) {
                                        Text(if (isHebrew) "תייק לארכיון 🗄️" else "File to Cabinet 🗄️", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Color.White)
                                    }

                                    // Cancel Button
                                    OutlinedButton(
                                        onClick = { selectedTempFile = null },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(46.dp),
                                        shape = RoundedCornerShape(20.dp)
                                    ) {
                                        Text(if (isHebrew) "ביטול / צילום מחדש" else "Cancel / Retake", fontSize = 14.sp, color = TextSubtle)
                                    }
                                }
                            }
                        }
                    }
                }

                // ============================================
                // SCREEN 3: ESSENTIALS (PINNED DOCUMENTS)
                // ============================================
                AppScreen.ESSENTIALS -> {
                    val pinnedDocs = documents.filter { it.isPinned }
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        // Sub-screen header
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = CardWhite,
                                    shadowElevation = 3.dp,
                                    modifier = Modifier
                                        .size(42.dp)
                                        .clickable { currentScreen = AppScreen.HOME }
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text("‹", fontSize = 22.sp, fontWeight = FontWeight.Black, color = TextDark)
                                    }
                                }
                                Text(
                                    text = if (isHebrew) "📌 חשובים" else "📌 Essentials",
                                    fontSize = 22.sp,
                                    fontWeight = FontWeight.Black,
                                    color = TextDark
                                )
                            }
                            Text(
                                text = if (isHebrew) "${pinnedDocs.size} נעוצים" else "${pinnedDocs.size} pinned",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = TextSubtle
                            )
                        }

                        if (pinnedDocs.isEmpty()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text("📌", fontSize = 48.sp)
                                    Text(
                                        if (isHebrew) "אין מסמכים חשובים עדיין" else "No pinned essentials yet",
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = TextDark
                                    )
                                    Text(
                                        if (isHebrew) "הקש על סיכת הנעץ בכל מסמך בארכיון\nכדי לשמור אותו זמין כאן." else "Tap the pin icon on any file in your cabinet\nto keep it handy right here.",
                                        fontSize = 12.sp,
                                        color = TextSubtle,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        } else {
                            LazyColumn(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                items(pinnedDocs, key = { it.id }) { doc ->
                                    StreamlinedDocCard(
                                        doc = doc,
                                        onOpen = { handleDocOpen(doc) },
                                        onDownload = { handleDocDownload(doc) },
                                        onEdit = { handleDocEdit(doc) },
                                        onTogglePin = {
                                            scope.launch {
                                                documents = repository.togglePin(doc.id)
                                                triggerSync(silent = true)
                                            }
                                        },
                                        onToggleTemporary = {
                                            scope.launch {
                                                documents = repository.toggleTemporary(doc.id)
                                                triggerSync(silent = true)
                                            }
                                        },
                                        onToggleLock = { handleDocToggleLock(doc) },
                                        onShare = { handleDocShare(doc) },
                                        onDelete = { handleDocDelete(doc) }
                                    )
                                }
                            }
                        }
                    }
                }

                // ============================================
                // SCREEN 3B: TEMPORARY FILES
                // ============================================
                AppScreen.TEMPORARY -> {
                    val tempDocs = documents.filter { it.isTemporary }
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        // Sub-screen header
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = CardWhite,
                                    shadowElevation = 3.dp,
                                    modifier = Modifier
                                        .size(42.dp)
                                        .clickable { currentScreen = AppScreen.HOME }
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text("‹", fontSize = 22.sp, fontWeight = FontWeight.Black, color = TextDark)
                                    }
                                }
                                Text(
                                    text = if (isHebrew) "⏳ קבצים זמניים" else "⏳ Temporary",
                                    fontSize = 22.sp,
                                    fontWeight = FontWeight.Black,
                                    color = TextDark
                                )
                            }
                            Text(
                                text = if (isHebrew) "${tempDocs.size} זמניים" else "${tempDocs.size} temporary",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = TextSubtle
                            )
                        }

                        if (tempDocs.isEmpty()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text("⏳", fontSize = 48.sp)
                                    Text(
                                        if (isHebrew) "אין קבצים זמניים עדיין" else "No temporary files yet",
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = TextDark
                                    )
                                    Text(
                                        if (isHebrew) "הקש על אייקון שעון החול בכל מסמך בארכיון\nכדי לסמן קבצים זמניים כמו הזמנות לאירועים." else "Tap the hourglass icon on any file in your cabinet\nfor short-term items like invitations.",
                                        fontSize = 12.sp,
                                        color = TextSubtle,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        } else {
                            LazyColumn(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                items(tempDocs, key = { it.id }) { doc ->
                                    StreamlinedDocCard(
                                        doc = doc,
                                        onOpen = { handleDocOpen(doc) },
                                        onDownload = { handleDocDownload(doc) },
                                        onEdit = { handleDocEdit(doc) },
                                        onTogglePin = {
                                            scope.launch {
                                                documents = repository.togglePin(doc.id)
                                                triggerSync(silent = true)
                                            }
                                        },
                                        onToggleTemporary = {
                                            scope.launch {
                                                documents = repository.toggleTemporary(doc.id)
                                                triggerSync(silent = true)
                                            }
                                        },
                                        onToggleLock = { handleDocToggleLock(doc) },
                                        onShare = { handleDocShare(doc) },
                                        onDelete = { handleDocDelete(doc) }
                                    )
                                }
                            }
                        }
                    }
                }

                // ============================================
                // SCREEN 3C: LOCKED FILES (4-DIGIT PIN ENCRYPTED)
                // ============================================
                AppScreen.LOCKED -> {
                    val lockedDocs = documents.filter { it.isLocked }
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        // Sub-screen header
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = CardWhite,
                                    shadowElevation = 3.dp,
                                    modifier = Modifier
                                        .size(42.dp)
                                        .clickable { currentScreen = AppScreen.HOME }
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text("‹", fontSize = 22.sp, fontWeight = FontWeight.Black, color = TextDark)
                                    }
                                }
                                Text(
                                    text = if (isHebrew) "🔒 קבצים נעולים" else "🔒 Locked",
                                    fontSize = 22.sp,
                                    fontWeight = FontWeight.Black,
                                    color = TextDark
                                )
                            }
                            Text(
                                text = if (isHebrew) "${lockedDocs.size} נעולים" else "${lockedDocs.size} locked",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = TextSubtle
                            )
                        }

                        if (lockedDocs.isEmpty()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text("🔒", fontSize = 48.sp)
                                    Text(
                                        if (isHebrew) "אין קבצים נעולים עדיין" else "No locked files yet",
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = TextDark
                                    )
                                    Text(
                                        if (isHebrew) "הקש על אייקון המנעול בכל מסמך בארכיון\nכדי להצפין אותו עם קוד בן 4 ספרות." else "Tap the lock icon on any file in your cabinet\nto encrypt it with a 4-digit PIN.",
                                        fontSize = 12.sp,
                                        color = TextSubtle,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        } else {
                            LazyColumn(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                items(lockedDocs, key = { it.id }) { doc ->
                                    StreamlinedDocCard(
                                        doc = doc,
                                        onOpen = { handleDocOpen(doc) },
                                        onDownload = { handleDocDownload(doc) },
                                        onEdit = { handleDocEdit(doc) },
                                        onTogglePin = {
                                            scope.launch {
                                                documents = repository.togglePin(doc.id)
                                                triggerSync(silent = true)
                                            }
                                        },
                                        onToggleTemporary = {
                                            scope.launch {
                                                documents = repository.toggleTemporary(doc.id)
                                                triggerSync(silent = true)
                                            }
                                        },
                                        onToggleLock = { handleDocToggleLock(doc) },
                                        onShare = { handleDocShare(doc) },
                                        onDelete = { handleDocDelete(doc) }
                                    )
                                }
                            }
                        }
                    }
                }

                // ============================================
                // SCREEN 4: OUT (HIGH-DENSITY FILE CABINET)
                // ============================================
                AppScreen.FILE_CABINET -> {
                    val filteredDocs = documents.filter { doc ->
                        val matchesSearch = cabinetSearchQuery.isBlank() ||
                                doc.name.contains(cabinetSearchQuery, ignoreCase = true) ||
                                doc.notes.contains(cabinetSearchQuery, ignoreCase = true)
                        val matchesPinned = !cabinetFilterPinnedOnly || doc.isPinned
                        val matchesTemp = !cabinetFilterTempOnly || doc.isTemporary
                        val matchesLocked = !cabinetFilterLockedOnly || doc.isLocked
                        matchesSearch && matchesPinned && matchesTemp && matchesLocked
                    }

                    Column(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        // Sub-screen header
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = CardWhite,
                                    shadowElevation = 3.dp,
                                    modifier = Modifier
                                        .size(42.dp)
                                        .clickable { currentScreen = AppScreen.HOME }
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text("‹", fontSize = 22.sp, fontWeight = FontWeight.Black, color = TextDark)
                                    }
                                }
                                Text(
                                    text = if (isHebrew) "ארכיון מסמכים" else "File Cabinet",
                                    fontSize = 22.sp,
                                    fontWeight = FontWeight.Black,
                                    color = TextDark
                                )
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = if (isHebrew) "${documents.size} מסמכים" else "${documents.size} files",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = TextSubtle
                                )
                                IconButton(onClick = {
                                    trashedDocuments = repository.getTrash()
                                    showTrash = true
                                }) {
                                    Icon(Icons.Filled.Delete, contentDescription = "Open Trash", tint = TextSubtle)
                                }
                            }
                        }

                        if (repository.hasCloudConnection()) {
                            val pending = documents.count { !it.isSynced }
                            val status = when {
                                isSyncing -> "Syncing…"
                                cloudSyncStatus.needsRetry -> "Sync incomplete"
                                pending > 0 -> "$pending pending"
                                cloudSyncStatus.lastSuccess > 0 ->
                                    "Last synced ${java.text.DateFormat.getDateTimeInstance().format(Date(cloudSyncStatus.lastSuccess))}"
                                else -> "Ready to sync"
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(status, modifier = Modifier.weight(1f), fontSize = 12.sp, color = TextSubtle)
                                if (!isSyncing && (cloudSyncStatus.needsRetry || pending > 0)) {
                                    TextButton(onClick = { triggerSync() }) {
                                        Text(if (cloudSyncStatus.needsRetry) "Retry" else "Sync now")
                                    }
                                }
                            }
                        }

                        // Search Bar & Filter Pills
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(20.dp),
                                color = CardWhite,
                                shadowElevation = 2.dp
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text("🔍", fontSize = 14.sp)
                                    Box(modifier = Modifier.weight(1f)) {
                                        if (cabinetSearchQuery.isEmpty()) {
                                            Text(
                                                if (isHebrew) "חיפוש מסמכים, תגיות..." else "Search documents, tags...",
                                                fontSize = 14.sp,
                                                color = TextSubtle.copy(alpha = 0.6f)
                                            )
                                        }
                                        BasicTextField(
                                            value = cabinetSearchQuery,
                                            onValueChange = { cabinetSearchQuery = it },
                                            textStyle = TextStyle(
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = TextDark
                                            ),
                                            singleLine = true,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }
                                    if (cabinetSearchQuery.isNotEmpty()) {
                                        IconButton(
                                            onClick = { cabinetSearchQuery = "" },
                                            modifier = Modifier.size(20.dp)
                                        ) {
                                            Text("✕", fontSize = 12.sp, color = TextSubtle)
                                        }
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                // Pinned Filter Toggle Pill (Red Pin)
                                Surface(
                                    shape = RoundedCornerShape(20.dp),
                                    color = if (cabinetFilterPinnedOnly) Color(0xFFFFEBEE) else CardWhite,
                                    shadowElevation = 2.dp,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(20.dp))
                                        .clickable {
                                            val next = !cabinetFilterPinnedOnly
                                            cabinetFilterPinnedOnly = next
                                            if (next) {
                                                cabinetFilterTempOnly = false
                                                cabinetFilterLockedOnly = false
                                            }
                                        }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.PushPin,
                                            contentDescription = "Pinned",
                                            tint = if (cabinetFilterPinnedOnly) RedPin else TextSubtle.copy(alpha = 0.4f),
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            if (isHebrew) "חשובים" else "Pinned",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (cabinetFilterPinnedOnly) RedPin else TextSubtle
                                        )
                                    }
                                }

                                // Temporary Filter Toggle Pill (Amber Hourglass)
                                Surface(
                                    shape = RoundedCornerShape(20.dp),
                                    color = if (cabinetFilterTempOnly) Color(0xFFFFF8E1) else CardWhite,
                                    shadowElevation = 2.dp,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(20.dp))
                                        .clickable {
                                            val next = !cabinetFilterTempOnly
                                            cabinetFilterTempOnly = next
                                            if (next) {
                                                cabinetFilterPinnedOnly = false
                                                cabinetFilterLockedOnly = false
                                            }
                                        }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.HourglassBottom,
                                            contentDescription = "Temporary",
                                            tint = if (cabinetFilterTempOnly) AmberGold else TextSubtle.copy(alpha = 0.4f),
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            if (isHebrew) "זמניים" else "Temporary",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (cabinetFilterTempOnly) AmberGold else TextSubtle
                                        )
                                    }
                                }

                                // Locked Filter Toggle Pill (Blue Lock)
                                Surface(
                                    shape = RoundedCornerShape(20.dp),
                                    color = if (cabinetFilterLockedOnly) SoftBlueBg else CardWhite,
                                    shadowElevation = 2.dp,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(20.dp))
                                        .clickable {
                                            val next = !cabinetFilterLockedOnly
                                            cabinetFilterLockedOnly = next
                                            if (next) {
                                                cabinetFilterPinnedOnly = false
                                                cabinetFilterTempOnly = false
                                            }
                                        }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Lock,
                                            contentDescription = "Locked",
                                            tint = if (cabinetFilterLockedOnly) LockBlue else TextSubtle.copy(alpha = 0.4f),
                                            modifier = Modifier.size(15.dp)
                                        )
                                        Text(
                                            if (isHebrew) "נעולים" else "Locked",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (cabinetFilterLockedOnly) LockBlue else TextSubtle
                                        )
                                    }
                                }
                            }
                        }

                        // Streamlined Document List
                        if (filteredDocs.isEmpty()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    if (isHebrew) "לא נמצאו מסמכים" else "No documents found",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = TextSubtle
                                )
                            }
                        } else {
                            LazyColumn(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                items(filteredDocs, key = { it.id }) { doc ->
                                    StreamlinedDocCard(
                                        doc = doc,
                                        onOpen = { handleDocOpen(doc) },
                                        onDownload = { handleDocDownload(doc) },
                                        onEdit = { handleDocEdit(doc) },
                                        onTogglePin = {
                                            scope.launch {
                                                documents = repository.togglePin(doc.id)
                                                triggerSync(silent = true)
                                            }
                                        },
                                        onToggleTemporary = {
                                            scope.launch {
                                                documents = repository.toggleTemporary(doc.id)
                                                triggerSync(silent = true)
                                            }
                                        },
                                        onToggleLock = { handleDocToggleLock(doc) },
                                        onShare = { handleDocShare(doc) },
                                        onDelete = { handleDocDelete(doc) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // DIALOGS
    if (showSettingsModal) {
        BasicAlertDialog(
            onDismissRequest = { showSettingsModal = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            val dialogDensity = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(
                    density = dialogDensity.density,
                    fontScale = 1.0f
                ),
                LocalLayoutDirection provides (if (isHebrew) LayoutDirection.Rtl else LayoutDirection.Ltr)
            ) {
                Surface(
                    shape = RoundedCornerShape(26.dp),
                    color = CardWhite,
                    shadowElevation = 6.dp,
                    border = androidx.compose.foundation.BorderStroke(1.dp, BorderColor),
                    modifier = Modifier
                        .fillMaxWidth()
                        .systemBarsPadding()
                        .imePadding()
                        .padding(horizontal = 16.dp, vertical = 24.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 56.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        // Header
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("⚙️", fontSize = 20.sp)
                                Text(if (isHebrew) "הגדרות וגיבוי ענן" else "Settings & Cloud Backup", fontSize = 17.sp, fontWeight = FontWeight.Black, color = TextDark)
                            }
                            IconButton(onClick = { showSettingsModal = false }, modifier = Modifier.size(28.dp)) {
                                Icon(Icons.Filled.Close, contentDescription = null, tint = TextSubtle)
                            }
                        }

                        // Language Section
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(18.dp),
                            color = SurfaceRaised,
                            border = androidx.compose.foundation.BorderStroke(1.dp, BorderColor)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text("🌐", fontSize = 18.sp)
                                    Column {
                                        Text(
                                            text = if (isHebrew) "שפת ממשק" else "App Language",
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 14.sp,
                                            color = TextDark
                                        )
                                        Text(
                                            text = if (isHebrew) "עברית (RTL)" else "English (LTR)",
                                            fontSize = 11.5.sp,
                                            color = TextSubtle
                                        )
                                    }
                                }
                                Button(
                                    onClick = onToggleHebrew,
                                    shape = RoundedCornerShape(10.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = PurpleAccent),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                ) {
                                    Text(
                                        text = if (isHebrew) "Switch to English 🇺🇸" else "עבור לעברית 🇮🇱",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White
                                    )
                                }
                            }
                        }

                        // 4-Digit Lock PIN Section
                        val hasPinSet = repository.hasLockPin()
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(18.dp),
                            color = SurfaceRaised,
                            border = androidx.compose.foundation.BorderStroke(1.dp, BorderColor)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("🔒", fontSize = 18.sp)
                                    Column {
                                        Text(
                                            text = if (isHebrew) "קוד נעילה (4 ספרות)" else "Locked Files PIN",
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 14.sp,
                                            color = TextDark
                                        )
                                        Text(
                                            text = if (hasPinSet) {
                                                if (isHebrew) "מוגדר • הצפנה מלאה מקומי + Drive" else "Configured • Encrypted locally & on Drive"
                                            } else {
                                                if (isHebrew) "לא הוגדר עדיין" else "Not set yet"
                                            },
                                            fontSize = 11.5.sp,
                                            color = TextSubtle
                                        )
                                    }
                                }
                                Button(
                                    onClick = { pendingPinAction = PinAction.ChangePinFromSettings },
                                    shape = RoundedCornerShape(10.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = LockBlue),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                ) {
                                    Text(
                                        text = if (hasPinSet) (if (isHebrew) "שנה קוד" else "Change PIN") else (if (isHebrew) "הגדר קוד" else "Set PIN"),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White
                                    )
                                }
                            }
                        }

                        var activeCloudMode by remember { mutableStateOf(repository.getActiveCloudMode()) }

                        // ============================================
                        // OPTION 1: LOCAL ONLY (NO CLOUD SETUP)
                        // ============================================
                        val isLocalActive = (activeCloudMode == CloudSyncMode.LOCAL_ONLY)
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(18.dp),
                            color = if (isLocalActive) Color(0xFFF0FDF4) else SurfaceRaised,
                            border = androidx.compose.foundation.BorderStroke(1.dp, if (isLocalActive) EmeraldGreen.copy(alpha = 0.6f) else BorderColor)
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Text("📱", fontSize = 18.sp)
                                        Text("Local Only (Offline)", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = TextDark)
                                    }
                                    if (isLocalActive) {
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = EmeraldGreen.copy(alpha = 0.15f)
                                        ) {
                                            Text("ACTIVE", fontSize = 9.sp, fontWeight = FontWeight.Black, color = EmeraldGreen, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                                        }
                                    }
                                }
                                Text(
                                    "Everything stays private on this phone. Zero cloud connection or accounts required.",
                                    fontSize = 11.5.sp,
                                    color = TextSubtle,
                                    lineHeight = 16.sp
                                )
                                if (!isLocalActive) {
                                    OutlinedButton(
                                        onClick = {
                                            repository.setActiveCloudMode(CloudSyncMode.LOCAL_ONLY)
                                            activeCloudMode = CloudSyncMode.LOCAL_ONLY
                                            Toast.makeText(context, "Switched to Local Only (Offline)", Toast.LENGTH_SHORT).show()
                                        },
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.height(34.dp)
                                    ) {
                                        Text("Switch to Local Only", fontSize = 11.sp, color = TextDark)
                                    }
                                }
                            }
                        }

                        // ============================================
                        // OPTION 2: PRIVATE GOOGLE DRIVE (1-TAP)
                        // ============================================
                        val isDriveConnected = googleAccountEmail.isNotBlank()
                        val isDriveActive = (activeCloudMode == CloudSyncMode.GOOGLE_DRIVE)
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(18.dp),
                            color = if (isDriveActive) Color(0xFFFAF5FF) else SurfaceRaised,
                            border = androidx.compose.foundation.BorderStroke(1.dp, if (isDriveActive) PurpleAccent.copy(alpha = 0.6f) else BorderColor)
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Text("☁️", fontSize = 18.sp)
                                        Text("Google Drive Cabinet", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = TextDark)
                                    }
                                    if (isDriveActive) {
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = PurpleAccent.copy(alpha = 0.15f)
                                        ) {
                                            Text("ACTIVE", fontSize = 9.sp, fontWeight = FontWeight.Black, color = PurpleDark, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                                        }
                                    } else if (isDriveConnected) {
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = SurfaceHover
                                        ) {
                                            Text("CONNECTED", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = TextSubtle, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                                        }
                                    }
                                }
                                Text(
                                    "One-tap connection for your own private backup. Automatically stores and syncs your documents and notes in a 'Clean Filing' folder in your personal Google Drive.",
                                    fontSize = 11.5.sp,
                                    color = TextSubtle,
                                    lineHeight = 16.sp
                                )

                                if (isDriveConnected) {
                                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text("Account: $googleAccountEmail", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = EmeraldGreen)
                                        Text("Folder: Google Drive / Clean Filing", fontSize = 11.sp, color = TextFaint)
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        if (isDriveActive) {
                                            Button(
                                                onClick = { triggerSync(silent = false) },
                                                colors = ButtonDefaults.buttonColors(containerColor = PurpleDark),
                                                shape = RoundedCornerShape(12.dp),
                                                modifier = Modifier.weight(1f).height(38.dp)
                                            ) {
                                                Icon(Icons.Filled.Sync, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text("Sync Private Drive", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                                            }
                                        } else {
                                            Button(
                                                onClick = {
                                                    repository.setActiveCloudMode(CloudSyncMode.GOOGLE_DRIVE)
                                                    activeCloudMode = CloudSyncMode.GOOGLE_DRIVE
                                                    Toast.makeText(context, "Switched to Private Google Drive", Toast.LENGTH_SHORT).show()
                                                    triggerSync(silent = false)
                                                },
                                                colors = ButtonDefaults.buttonColors(containerColor = PurpleDark),
                                                shape = RoundedCornerShape(12.dp),
                                                modifier = Modifier.weight(1f).height(38.dp)
                                            ) {
                                                Text("Use Private Drive", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                                            }
                                        }
                                        OutlinedButton(
                                            onClick = {
                                                disconnectGoogleAccount()
                                                activeCloudMode = repository.getActiveCloudMode()
                                            },
                                            shape = RoundedCornerShape(12.dp),
                                            modifier = Modifier.height(38.dp),
                                            colors = ButtonDefaults.outlinedButtonColors(contentColor = RoseRed)
                                        ) {
                                            Text("Disconnect", fontSize = 11.sp)
                                        }
                                    }

                                    // Drive Sync Diagnostics
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = CardWhite,
                                        border = androidx.compose.foundation.BorderStroke(
                                            1.dp,
                                            if (hasFullDriveScope) EmeraldGreen.copy(alpha = 0.4f) else RoseRed.copy(alpha = 0.4f)
                                        ),
                                        modifier = Modifier.fillMaxWidth().padding(top = 2.dp)
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(10.dp),
                                            verticalArrangement = Arrangement.spacedBy(5.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    if (hasFullDriveScope) "✓ Full Drive Access (Desktop + Mobile)" else "⚠️ Limited Access (App Files Only — Desktop files hidden)",
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = if (hasFullDriveScope) EmeraldGreen else RoseRed,
                                                    modifier = Modifier.weight(1f)
                                                )
                                                Text(
                                                    "v${BuildConfig.VERSION_NAME}",
                                                    fontSize = 10.sp,
                                                    color = TextFaint,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                            }
                                            Text(
                                                "Folder ID: ${lastDriveFolderId.ifBlank { "Not synced yet" }}",
                                                fontSize = 10.5.sp,
                                                color = TextSubtle,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                "Drive files seen: ${if (lastDriveRemoteCount >= 0) lastDriveRemoteCount.toString() else "—"}",
                                                fontSize = 10.5.sp,
                                                color = TextSubtle
                                            )
                                            if (!hasFullDriveScope) {
                                                Button(
                                                    onClick = {
                                                        val intent = pendingDriveConsentIntent
                                                        if (intent != null) {
                                                            driveConsentLauncher.launch(intent)
                                                        } else {
                                                            startGoogleSignIn()
                                                        }
                                                    },
                                                    colors = ButtonDefaults.buttonColors(containerColor = PurpleDark),
                                                    shape = RoundedCornerShape(8.dp),
                                                    modifier = Modifier.fillMaxWidth().height(34.dp)
                                                ) {
                                                    Text("Grant Full Drive Access", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Color.White)
                                                }
                                            }
                                        }
                                    }

                                    // Direct Partner Sharing Section (Silent Background Sharing)
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = CardWhite,
                                        border = androidx.compose.foundation.BorderStroke(1.dp, BorderColor),
                                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp)
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(10.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Text("🤝", fontSize = 14.sp)
                                                Text("Share Cabinet with Partner / Wife", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = TextDark)
                                            }
                                            Text(
                                                "Grant your partner access directly by entering their Google email. Access is granted silently in the background (no Google emails sent). They just enter your email under 'Cabinet Source / Owner' below on their device to sync!",
                                                fontSize = 11.sp,
                                                color = TextSubtle,
                                                lineHeight = 15.sp
                                            )
                                            BasicTextField(
                                                value = partnerInviteEmail,
                                                onValueChange = { partnerInviteEmail = it },
                                                textStyle = TextStyle(color = TextDark, fontSize = 12.sp),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .background(ClayPageBg)
                                                    .border(1.dp, BorderColor, RoundedCornerShape(8.dp))
                                                    .padding(horizontal = 10.dp, vertical = 7.dp),
                                                singleLine = true,
                                                decorationBox = { innerTextField ->
                                                    if (partnerInviteEmail.isBlank()) {
                                                        Text("Partner's Gmail (e.g. spouse@gmail.com)", color = TextFaint, fontSize = 11.sp)
                                                    }
                                                    innerTextField()
                                                }
                                            )
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Button(
                                                    enabled = !isInvitingPartner && partnerInviteEmail.isNotBlank(),
                                                    onClick = {
                                                        isInvitingPartner = true
                                                        scope.launch {
                                                            val res = repository.shareGoogleDriveCabinet(partnerInviteEmail)
                                                            isInvitingPartner = false
                                                            if (res.isSuccess) {
                                                                val emailSent = partnerInviteEmail.trim()
                                                                partnerInviteEmail = ""
                                                                Toast.makeText(context, "Access granted to $emailSent! 🤝", Toast.LENGTH_LONG).show()
                                                            } else {
                                                                Toast.makeText(context, "Share failed: ${res.exceptionOrNull()?.message}", Toast.LENGTH_LONG).show()
                                                            }
                                                        }
                                                    },
                                                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldGreen),
                                                    shape = RoundedCornerShape(8.dp),
                                                    modifier = Modifier.weight(1f).height(36.dp)
                                                ) {
                                                    if (isInvitingPartner) {
                                                        CircularProgressIndicator(modifier = Modifier.size(16.dp), color = Color.White, strokeWidth = 2.dp)
                                                        Spacer(Modifier.width(6.dp))
                                                    }
                                                    Text("Grant Access 🤝", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                                }

                                                val folderId = repository.getGoogleFolderId()
                                                OutlinedButton(
                                                    onClick = {
                                                        val shareUrl = if (folderId.isNotBlank()) "https://drive.google.com/drive/folders/$folderId" else "https://drive.google.com"
                                                        val shareText = "Here is our shared Clean Filing cabinet on Google Drive:\n$shareUrl\n\nInstall Clean Filing on your phone and tap 'Sign in with Google' to sync!"
                                                        val intent = Intent(Intent.ACTION_SEND).apply {
                                                            type = "text/plain"
                                                            putExtra(Intent.EXTRA_TEXT, shareText)
                                                        }
                                                        context.startActivity(Intent.createChooser(intent, "Share Cabinet Link"))
                                                    },
                                                    shape = RoundedCornerShape(8.dp),
                                                    modifier = Modifier.height(36.dp)
                                                ) {
                                                    Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(14.dp), tint = PurpleDark)
                                                    Spacer(Modifier.width(4.dp))
                                                    Text("Share Link", fontSize = 11.sp, color = PurpleDark, fontWeight = FontWeight.SemiBold)
                                                }
                                            }
                                        }
                                    }

                                    // Linked Cabinet Owner (Optional - for partner devices)
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = CardWhite,
                                        border = androidx.compose.foundation.BorderStroke(1.dp, BorderColor),
                                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp)
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(10.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Text("📂", fontSize = 14.sp)
                                                Text("Cabinet Source / Owner", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = TextDark)
                                            }
                                            Text(
                                                "Leave blank to use your own private cabinet. If a partner shared their cabinet with you, enter their Gmail address below to bind directly to theirs.",
                                                fontSize = 11.sp,
                                                color = TextSubtle,
                                                lineHeight = 15.sp
                                            )
                                            BasicTextField(
                                                value = linkedCabinetOwnerEmail,
                                                onValueChange = {
                                                    linkedCabinetOwnerEmail = it
                                                    repository.setCabinetOwnerEmail(it)
                                                },
                                                textStyle = TextStyle(color = TextDark, fontSize = 12.sp),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .background(ClayPageBg)
                                                    .border(1.dp, BorderColor, RoundedCornerShape(8.dp))
                                                    .padding(horizontal = 10.dp, vertical = 7.dp),
                                                singleLine = true,
                                                decorationBox = { innerTextField ->
                                                    if (linkedCabinetOwnerEmail.isBlank()) {
                                                        Text("Owner's Gmail (e.g. owner@gmail.com)", color = TextFaint, fontSize = 11.sp)
                                                    }
                                                    innerTextField()
                                                }
                                            )
                                            if (linkedCabinetOwnerEmail.isNotBlank()) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    modifier = Modifier.fillMaxWidth()
                                                ) {
                                                    Text(
                                                        "Connecting to: ${linkedCabinetOwnerEmail.trim()}",
                                                        fontSize = 10.5.sp,
                                                        color = EmeraldGreen,
                                                        fontWeight = FontWeight.SemiBold
                                                    )
                                                    TextButton(
                                                        onClick = {
                                                            linkedCabinetOwnerEmail = ""
                                                            repository.setCabinetOwnerEmail("")
                                                            Toast.makeText(context, "Reset to your own private cabinet", Toast.LENGTH_SHORT).show()
                                                        },
                                                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                                                        modifier = Modifier.height(26.dp)
                                                    ) {
                                                        Text("Reset to Mine", fontSize = 10.5.sp, color = RoseRed)
                                                    }
                                                }
                                            }
                                        }
                                    }
                                } else {
                                    Button(
                                        onClick = { startGoogleSignIn() },
                                        colors = ButtonDefaults.buttonColors(containerColor = PurpleDark),
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.fillMaxWidth().height(42.dp)
                                    ) {
                                        Icon(Icons.Filled.AccountCircle, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(8.dp))
                                        Text("Sign in with Google", fontWeight = FontWeight.Bold, color = Color.White, fontSize = 13.5.sp)
                                    }
                                }
                            }
                        }

                        Spacer(Modifier.height(24.dp))
                    }
                }
            }
        }
    }

    // RENAME DOCUMENT DIALOG

    if (docToRename != null) {
        val target = docToRename!!
        var editName by remember(target) { mutableStateOf(target.name) }
        var editLabels by remember(target) { mutableStateOf(target.notes) }

        BasicAlertDialog(
            onDismissRequest = { docToRename = null },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            val dialogDensity = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(
                    density = dialogDensity.density,
                    fontScale = 1.0f
                ),
                LocalLayoutDirection provides (if (isHebrew) LayoutDirection.Rtl else LayoutDirection.Ltr)
            ) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = SurfaceColor,
                    border = androidx.compose.foundation.BorderStroke(1.dp, BorderHighlight),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Text("Rename & Edit Labels", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = TextMain)

                        // Edit Name
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("Document Name", fontSize = 11.5.sp, color = TextMuted)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(SurfaceRaised)
                                    .border(1.dp, BorderColor, RoundedCornerShape(10.dp))
                                    .padding(horizontal = 10.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                BasicTextField(
                                    value = editName,
                                    onValueChange = { editName = it },
                                    singleLine = true,
                                    textStyle = TextStyle(color = TextMain, fontSize = 12.sp),
                                    cursorBrush = SolidColor(AmberGold),
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }

                        // Edit Labels
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("Labels", fontSize = 11.5.sp, color = TextMuted)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(SurfaceRaised)
                                    .border(1.dp, BorderColor, RoundedCornerShape(10.dp))
                                    .padding(horizontal = 10.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                BasicTextField(
                                    value = editLabels,
                                    onValueChange = { editLabels = it },
                                    singleLine = true,
                                    textStyle = TextStyle(color = TextMain, fontSize = 12.sp),
                                    cursorBrush = SolidColor(AccentMid),
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { docToRename = null },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Cancel", fontSize = 11.5.sp)
                            }

                            Button(
                                onClick = {
                                    val name = editName.trim()
                                    val labels = editLabels.trim()
                                    docToRename = null
                                    scope.launch {
                                        documents = repository.renameDocument(target.id, name, labels)
                                        triggerSync(silent = true)
                                        Toast.makeText(context, "Document updated", Toast.LENGTH_SHORT).show()
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = AccentColor),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Save", fontWeight = FontWeight.Bold, color = Color.White, fontSize = 11.5.sp)
                            }
                        }
                    }
                }
            }
        }
    }

    // FILE CABINET FULL SCREEN MODAL / DIALOG (WIDE, SPACIOUS, NOT THIN)

    
    if (showTrash) {
        AlertDialog(
            onDismissRequest = { if (!isUpdatingTrash) showTrash = false },
            containerColor = CardWhite,
            title = { Text("Trash", color = TextDark, fontWeight = FontWeight.Bold) },
            text = {
                if (trashedDocuments.isEmpty()) {
                    Text("Trash is empty.", color = TextSubtle)
                } else {
                    LazyColumn(
                        modifier = Modifier.heightIn(max = 360.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(trashedDocuments, key = { it.document.id }) { entry ->
                            val document = entry.document
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(document.name, color = TextDark, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    val date = java.text.DateFormat.getDateInstance().format(Date(entry.trashedAt))
                                    Text("Moved to Trash $date", fontSize = 12.sp, color = TextSubtle)
                                }
                                TextButton(
                                    enabled = !isUpdatingTrash,
                                    onClick = {
                                        isUpdatingTrash = true
                                        scope.launch {
                                            try {
                                                if (repository.restoreFromTrash(document.id)) {
                                                    documents = repository.getDocuments()
                                                    trashedDocuments = repository.getTrash()
                                                    Toast.makeText(context, "Restored \"${document.name}\"", Toast.LENGTH_SHORT).show()
                                                    triggerSync(silent = true)
                                                } else {
                                                    Toast.makeText(context, "The local file is missing.", Toast.LENGTH_LONG).show()
                                                }
                                            } finally {
                                                isUpdatingTrash = false
                                            }
                                        }
                                    }
                                ) {
                                    Text("Restore")
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(enabled = !isUpdatingTrash, onClick = { showTrash = false }) {
                    Text("Done")
                }
            }
        )
    }

    // MOVE TO TRASH CONFIRMATION DIALOG
    if (docToDelete != null) {
        val target = docToDelete!!
        AlertDialog(
            onDismissRequest = { if (!isUpdatingTrash) docToDelete = null },
            shape = RoundedCornerShape(24.dp),
            containerColor = CardWhite,
            title = {
                Text("Move to Trash", fontWeight = FontWeight.Bold, color = TextDark)
            },
            text = {
                Text(
                    "Move \"${target.name}\" to Trash? You can restore it from the File Cabinet on this device.",
                    color = TextSubtle,
                    fontSize = 14.sp
                )
            },
            confirmButton = {
                Button(
                    enabled = !isUpdatingTrash,
                    onClick = {
                        isUpdatingTrash = true
                        scope.launch {
                            try {
                                if (repository.moveToTrash(target.id)) {
                                    documents = repository.getDocuments()
                                    docToDelete = null
                                    Toast.makeText(context, "Moved to Trash", Toast.LENGTH_SHORT).show()
                                    triggerSync(silent = true)
                                } else {
                                    Toast.makeText(context, "Could not save a recoverable copy. Try syncing and try again.", Toast.LENGTH_LONG).show()
                                }
                            } finally {
                                isUpdatingTrash = false
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = RedPin),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text("Move to Trash", color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    enabled = !isUpdatingTrash,
                    onClick = { docToDelete = null },
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text("Cancel", color = TextSubtle, fontWeight = FontWeight.SemiBold)
                }
            }
        )
    }

    if (showNoteDialog) {
        BasicAlertDialog(
            onDismissRequest = { showNoteDialog = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            val dialogDensity = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(
                    density = dialogDensity.density,
                    fontScale = 1.0f
                ),
                LocalLayoutDirection provides (if (isHebrew) LayoutDirection.Rtl else LayoutDirection.Ltr)
            ) {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = SurfaceColor,
                    border = androidx.compose.foundation.BorderStroke(1.dp, BorderHighlight),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Filled.EditNote, contentDescription = null, tint = AmberGold)
                                Text("Write Note", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = TextMain)
                            }
                            IconButton(onClick = { showNoteDialog = false }, modifier = Modifier.size(28.dp)) {
                                Icon(Icons.Filled.Close, contentDescription = null, tint = TextMuted)
                            }
                        }

                        // Note Title (Optional)
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("Note Title (optional)", fontSize = 11.5.sp, color = TextMuted)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(SurfaceRaised)
                                    .border(1.dp, BorderColor, RoundedCornerShape(10.dp))
                                    .padding(horizontal = 10.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                                    if (noteTitleInput.isEmpty()) {
                                        Text("e.g. WiFi password, Insurance details...", color = TextFaint, fontSize = 12.sp)
                                    }
                                    BasicTextField(
                                        value = noteTitleInput,
                                        onValueChange = { noteTitleInput = it },
                                        singleLine = true,
                                        textStyle = TextStyle(color = TextMain, fontSize = 12.sp),
                                        cursorBrush = SolidColor(AccentColor),
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }
                        }

                        // Note Body
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Note Content", fontSize = 11.5.sp, color = TextMuted)
                                Surface(
                                    shape = CircleShape,
                                    color = SurfaceRaised,
                                    border = androidx.compose.foundation.BorderStroke(1.dp, BorderColor),
                                    onClick = { startSpeechNote() },
                                    modifier = Modifier.size(24.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(Icons.Filled.Mic, contentDescription = "Dictate Note", tint = AmberGold, modifier = Modifier.size(13.dp))
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 120.dp, max = 220.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(SurfaceRaised)
                                    .border(1.dp, BorderColor, RoundedCornerShape(10.dp))
                                    .padding(10.dp)
                            ) {
                                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopStart) {
                                    if (noteBodyInput.isEmpty()) {
                                        Text("Type or dictate your note here...", color = TextFaint, fontSize = 12.5.sp)
                                    }
                                    BasicTextField(
                                        value = noteBodyInput,
                                        onValueChange = { noteBodyInput = it },
                                        textStyle = TextStyle(color = TextMain, fontSize = 12.5.sp, lineHeight = 18.sp),
                                        cursorBrush = SolidColor(AccentColor),
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                            }
                        }

                        // Action Buttons: Cancel and Attach
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = { showNoteDialog = false },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.weight(1f).height(38.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                            ) {
                                Text("Cancel", fontSize = 12.sp)
                            }

                            Button(
                                onClick = {
                                    if (noteBodyInput.isBlank() && noteTitleInput.isBlank()) {
                                        Toast.makeText(context, "Note is empty", Toast.LENGTH_SHORT).show()
                                        return@Button
                                    }
                                    try {
                                        val timeStamp = java.text.SimpleDateFormat("yyyy-MM-dd_HHmm", java.util.Locale.US).format(java.util.Date())
                                        val cleanTitle = noteTitleInput.trim().replace(Regex("[^a-zA-Z0-9\\u0590-\\u05FF._ -]"), "_")
                                        val fileName = if (cleanTitle.isNotBlank()) "${cleanTitle}.txt" else "Note_${timeStamp}.txt"
                                        val noteFile = File(context.cacheDir, fileName)
                                        val fullText = if (noteTitleInput.isNotBlank()) "${noteTitleInput.trim()}\n\n${noteBodyInput.trim()}" else noteBodyInput.trim()
                                        noteFile.writeText(fullText)

                                        selectedTempFile = noteFile
                                        selectedMimeType = "text/plain"
                                        if (docNameText.isBlank()) {
                                            docNameText = if (cleanTitle.isNotBlank()) cleanTitle else "Note $timeStamp"
                                        }

                                        noteTitleInput = ""
                                        noteBodyInput = ""
                                        showNoteDialog = false
                                        Toast.makeText(context, "Note attached! 📝", Toast.LENGTH_SHORT).show()
                                    } catch (e: Exception) {
                                        Toast.makeText(context, "Failed to save note: ${e.message}", Toast.LENGTH_SHORT).show()
                                    }
                                },
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = AmberGold),
                                modifier = Modifier.weight(1.5f).height(38.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                            ) {
                                Icon(Icons.Filled.Check, contentDescription = null, tint = Color.Black, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Attach Note", fontWeight = FontWeight.Bold, color = Color.Black, fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
        }
    }

    // EMBEDDED NOTE VIEWER & EDITOR DIALOG

    noteDocToView?.let { noteDoc ->
        var noteTitleEdit by remember(noteDoc) { mutableStateOf(noteDoc.name) }
        var noteLabelsEdit by remember(noteDoc) { mutableStateOf(noteDoc.notes) }

        LaunchedEffect(noteDoc.id) {
            if (!noteDoc.isLocked) {
                repository.readNoteContent(noteDoc, null).onSuccess { text ->
                    noteEditText = text
                }
            }
        }

        BasicAlertDialog(
            onDismissRequest = {
                noteDocToView = null
                activeNotePin = null
                isEditingNote = false
            },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            val dialogDensity = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(
                    density = dialogDensity.density,
                    fontScale = 1.0f
                ),
                LocalLayoutDirection provides (if (isHebrew) LayoutDirection.Rtl else LayoutDirection.Ltr)
            ) {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = CardWhite,
                    shadowElevation = 6.dp,
                    border = androidx.compose.foundation.BorderStroke(1.dp, BorderColor),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        // Dialog Header
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
                                Text("📝", fontSize = 20.sp)
                                Text(
                                    text = if (isEditingNote) "Edit Note" else noteDoc.name,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = TextDark,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (isEditingNote) {
                                    Surface(
                                        shape = CircleShape,
                                        color = SurfaceRaised,
                                        border = androidx.compose.foundation.BorderStroke(1.dp, BorderColor),
                                        onClick = { startSpeechNoteEdit() },
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text("🎤", fontSize = 16.sp)
                                        }
                                    }
                                    Spacer(Modifier.width(6.dp))
                                }
                                IconButton(
                                    onClick = {
                                        noteDocToView = null
                                        activeNotePin = null
                                        isEditingNote = false
                                    },
                                    modifier = Modifier.size(28.dp)
                                ) {
                                    Icon(Icons.Filled.Close, contentDescription = null, tint = TextSubtle)
                                }
                            }
                        }

                        // Content Area
                        if (!isEditingNote) {
                            if (noteDoc.notes.isNotBlank()) {
                                Text("🏷️ ${noteDoc.notes}", color = TextSubtle, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }

                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 100.dp, max = 300.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(SurfaceRaised)
                                    .border(1.dp, BorderColor, RoundedCornerShape(14.dp))
                                    .padding(14.dp)
                                    .verticalScroll(rememberScrollState())
                            ) {
                                Text(
                                    text = noteEditText.ifEmpty { "Empty note" },
                                    color = TextDark,
                                    fontSize = 14.sp,
                                    lineHeight = 20.sp
                                )
                            }
                        } else {
                            // EDIT MODE: Title, Labels, and Content are all editable!
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .verticalScroll(rememberScrollState()),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                // Title Field
                                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Text("Note Title", fontSize = 11.sp, color = TextSubtle, fontWeight = FontWeight.Bold)
                                    BasicTextField(
                                        value = noteTitleEdit,
                                        onValueChange = { noteTitleEdit = it },
                                        textStyle = TextStyle(color = TextDark, fontSize = 14.sp, fontWeight = FontWeight.Bold),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(SurfaceRaised)
                                            .border(1.dp, BorderColor, RoundedCornerShape(12.dp))
                                            .padding(horizontal = 12.dp, vertical = 8.dp),
                                        singleLine = true
                                    )
                                }

                                // Labels Field
                                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Text("Labels / Tags", fontSize = 11.sp, color = TextSubtle, fontWeight = FontWeight.Bold)
                                    BasicTextField(
                                        value = noteLabelsEdit,
                                        onValueChange = { noteLabelsEdit = it },
                                        textStyle = TextStyle(color = TextDark, fontSize = 13.sp, fontWeight = FontWeight.SemiBold),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(SurfaceRaised)
                                            .border(1.dp, BorderColor, RoundedCornerShape(12.dp))
                                            .padding(horizontal = 12.dp, vertical = 8.dp),
                                        singleLine = true
                                    )
                                }

                                // Content Field
                                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Text("Note Content", fontSize = 11.sp, color = TextSubtle, fontWeight = FontWeight.Bold)
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 120.dp, max = 220.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(SurfaceRaised)
                                            .border(1.dp, PurpleDark.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
                                            .padding(12.dp)
                                            .verticalScroll(rememberScrollState())
                                    ) {
                                        BasicTextField(
                                            value = noteEditText,
                                            onValueChange = { noteEditText = it },
                                            textStyle = TextStyle(color = TextDark, fontSize = 13.5.sp, lineHeight = 19.sp),
                                            cursorBrush = SolidColor(PurpleDark),
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }
                                }
                            }
                        }

                        // Bottom Action Buttons
                        if (!isEditingNote) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                // 1. Copy
                                OutlinedButton(
                                    onClick = {
                                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                        val clip = ClipData.newPlainText(noteDoc.name, noteEditText)
                                        clipboard.setPrimaryClip(clip)
                                        Toast.makeText(context, "Copied note to clipboard! 📋", Toast.LENGTH_SHORT).show()
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.weight(1f).height(38.dp),
                                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp)
                                ) {
                                    Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(14.dp), tint = PurpleDark)
                                    Spacer(Modifier.width(4.dp))
                                    Text("Copy", fontSize = 11.5.sp, color = PurpleDark)
                                }

                                // 2. Share
                                OutlinedButton(
                                    onClick = {
                                        if (noteDoc.isLocked) {
                                            val pin = activeNotePin
                                            if (pin != null) {
                                                scope.launch {
                                                    repository.prepareDecryptedTempFile(context, noteDoc, pin)
                                                        .onSuccess { tempFile ->
                                                            shareResolvedFile(context, tempFile, noteDoc.name, noteDoc.notes, noteDoc.mimeType)
                                                        }
                                                        .onFailure {
                                                            Toast.makeText(context, it.message ?: "Failed to decrypt note", Toast.LENGTH_SHORT).show()
                                                        }
                                                }
                                            }
                                        } else {
                                            shareDocumentFile(context, noteDoc)
                                        }
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.weight(1f).height(38.dp),
                                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp)
                                ) {
                                    Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(14.dp), tint = PurpleDark)
                                    Spacer(Modifier.width(4.dp))
                                    Text("Share", fontSize = 11.5.sp, color = PurpleDark)
                                }

                                // 3. Edit (Pencil)
                                Button(
                                    onClick = {
                                        noteTitleEdit = noteDoc.name
                                        noteLabelsEdit = noteDoc.notes
                                        isEditingNote = true
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = PurpleDark),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.weight(1.1f).height(38.dp),
                                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp)
                                ) {
                                    Icon(Icons.Filled.Edit, contentDescription = "Edit", tint = Color.White, modifier = Modifier.size(14.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Edit", fontSize = 11.5.sp, color = Color.White, fontWeight = FontWeight.Bold)
                                }
                            }
                        } else {
                            // In Edit Mode: Cancel & Save Note
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        noteTitleEdit = noteDoc.name
                                        noteLabelsEdit = noteDoc.notes
                                        scope.launch {
                                            repository.readNoteContent(noteDoc, activeNotePin).onSuccess { text ->
                                                noteEditText = text
                                            }
                                            isEditingNote = false
                                        }
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.weight(1f).height(40.dp)
                                ) {
                                    Text("Cancel", fontSize = 12.sp)
                                }

                                Button(
                                    onClick = {
                                        val updatedName = noteTitleEdit.trim().ifBlank { noteDoc.name }
                                        val updatedNotes = noteLabelsEdit.trim()
                                        val content = noteEditText
                                        scope.launch {
                                            try {
                                                val updated = repository.updateNote(noteDoc.id, updatedName, updatedNotes, content, lockPin = activeNotePin)
                                                if (updated != null) {
                                                    noteDocToView = updated
                                                    documents = repository.getDocuments()
                                                    isEditingNote = false
                                                    triggerSync(silent = true)
                                                    Toast.makeText(context, "Note saved", Toast.LENGTH_SHORT).show()
                                                }
                                            } catch (e: java.io.IOException) {
                                                Toast.makeText(context, "Failed to save: ${e.message}", Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = PurpleDark),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.weight(1.3f).height(40.dp)
                                ) {
                                    Icon(Icons.Filled.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Save Note", fontWeight = FontWeight.Bold, color = Color.White, fontSize = 12.5.sp)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // 4-DIGIT PIN PAD DIALOG HOST
    pendingPinAction?.let { action ->
        val hasPin = repository.hasLockPin()
        val isChangeMode = (action is PinAction.ChangePinFromSettings) && hasPin
        val isSetupMode = !hasPin && (action is PinAction.LockDoc || action is PinAction.SaveNewLockedFile || action is PinAction.ChangePinFromSettings)

        PinCodeDialog(
            isSetupMode = isSetupMode,
            isChangeMode = isChangeMode,
            isHebrew = isHebrew,
            onDismiss = { pendingPinAction = null },
            onVerifyCurrentPin = { currentPin -> repository.verifyLockPin(currentPin) },
            onSubmitPin = { oldPin, pin, onError ->
                scope.launch {
                    when (action) {
                        is PinAction.OpenDoc -> {
                            val doc = action.doc
                            if (doc.filePath.endsWith(".txt", ignoreCase = true) || doc.fileName.endsWith(".txt", ignoreCase = true)) {
                                repository.readNoteContent(doc, pin).fold(
                                    onSuccess = { text ->
                                        noteEditText = text
                                        activeNotePin = pin
                                        isEditingNote = false
                                        noteDocToView = doc
                                        pendingPinAction = null
                                    },
                                    onFailure = { err ->
                                        onError(if (err is SecurityException) (if (isHebrew) "קוד שגוי" else "Incorrect PIN") else (err.message ?: "Error"))
                                    }
                                )
                            } else {
                                repository.prepareDecryptedTempFile(context, doc, pin).fold(
                                    onSuccess = { tempFile ->
                                        pendingPinAction = null
                                        openResolvedFile(context, tempFile, doc.mimeType)
                                    },
                                    onFailure = { err ->
                                        onError(if (err is SecurityException) (if (isHebrew) "קוד שגוי" else "Incorrect PIN") else (err.message ?: "Error"))
                                    }
                                )
                            }
                        }

                        is PinAction.EditDoc -> {
                            val doc = action.doc
                            if (doc.filePath.endsWith(".txt", ignoreCase = true) || doc.fileName.endsWith(".txt", ignoreCase = true)) {
                                repository.readNoteContent(doc, pin).fold(
                                    onSuccess = { text ->
                                        noteEditText = text
                                        activeNotePin = pin
                                        isEditingNote = true
                                        noteDocToView = doc
                                        pendingPinAction = null
                                    },
                                    onFailure = { err ->
                                        onError(if (err is SecurityException) (if (isHebrew) "קוד שגוי" else "Incorrect PIN") else (err.message ?: "Error"))
                                    }
                                )
                            } else {
                                if (repository.hasLockPin() && !repository.verifyLockPin(pin)) {
                                    onError(if (isHebrew) "קוד שגוי" else "Incorrect PIN")
                                    return@launch
                                }
                                if (!repository.hasLockPin() || File(doc.filePath).exists()) {
                                    repository.prepareDecryptedTempFile(context, doc, pin).fold(
                                        onSuccess = { tempFile ->
                                            tempFile.delete()
                                            pendingPinAction = null
                                            docToRename = doc
                                        },
                                        onFailure = { err ->
                                            onError(if (err is SecurityException) (if (isHebrew) "קוד שגוי" else "Incorrect PIN") else (err.message ?: "Error"))
                                        }
                                    )
                                } else {
                                    pendingPinAction = null
                                    docToRename = doc
                                }
                            }
                        }

                        is PinAction.DownloadDoc -> {
                            val doc = action.doc
                            repository.prepareDecryptedTempFile(context, doc, pin).fold(
                                onSuccess = { tempFile ->
                                    pendingPinAction = null
                                    downloadResolvedFile(context, tempFile, doc.name, doc.mimeType)
                                    tempFile.delete()
                                },
                                onFailure = { err ->
                                    onError(if (err is SecurityException) (if (isHebrew) "קוד שגוי" else "Incorrect PIN") else (err.message ?: "Error"))
                                }
                            )
                        }

                        is PinAction.ShareDoc -> {
                            val doc = action.doc
                            repository.prepareDecryptedTempFile(context, doc, pin).fold(
                                onSuccess = { tempFile ->
                                    pendingPinAction = null
                                    shareResolvedFile(context, tempFile, doc.name, doc.notes, doc.mimeType)
                                },
                                onFailure = { err ->
                                    onError(if (err is SecurityException) (if (isHebrew) "קוד שגוי" else "Incorrect PIN") else (err.message ?: "Error"))
                                }
                            )
                        }

                        is PinAction.DeleteDoc -> {
                            val doc = action.doc
                            if (repository.hasLockPin() && !repository.verifyLockPin(pin)) {
                                onError(if (isHebrew) "קוד שגוי" else "Incorrect PIN")
                                return@launch
                            }
                            if (!repository.hasLockPin() || File(doc.filePath).exists()) {
                                repository.prepareDecryptedTempFile(context, doc, pin).fold(
                                    onSuccess = { tempFile ->
                                        tempFile.delete()
                                        pendingPinAction = null
                                        docToDelete = doc
                                    },
                                    onFailure = { err ->
                                        onError(if (err is SecurityException) (if (isHebrew) "קוד שגוי" else "Incorrect PIN") else (err.message ?: "Error"))
                                    }
                                )
                            } else {
                                pendingPinAction = null
                                docToDelete = doc
                            }
                        }

                        is PinAction.LockDoc -> {
                            if (repository.hasLockPin() && !repository.verifyLockPin(pin)) {
                                onError(if (isHebrew) "קוד שגוי" else "Incorrect PIN")
                                return@launch
                            }
                            if (!repository.hasLockPin()) repository.setLockPin(pin)
                            repository.lockDocument(action.doc.id, pin).fold(
                                onSuccess = { updated ->
                                    documents = updated
                                    pendingPinAction = null
                                    triggerSync(silent = true)
                                    Toast.makeText(context, if (isHebrew) "🔒 הקובץ ננעל והוצפן" else "🔒 File locked & encrypted", Toast.LENGTH_SHORT).show()
                                },
                                onFailure = { err ->
                                    onError(err.message ?: "Lock failed")
                                }
                            )
                        }

                        is PinAction.UnlockDoc -> {
                            repository.unlockDocument(action.doc.id, pin).fold(
                                onSuccess = { updated ->
                                    documents = updated
                                    pendingPinAction = null
                                    triggerSync(silent = true)
                                    Toast.makeText(context, if (isHebrew) "🔓 הנעילה הוסרה" else "🔓 File unlocked", Toast.LENGTH_SHORT).show()
                                },
                                onFailure = { err ->
                                    onError(if (err is SecurityException) (if (isHebrew) "קוד שגוי" else "Incorrect PIN") else (err.message ?: "Unlock failed"))
                                }
                            )
                        }

                        is PinAction.SaveNewLockedFile -> {
                            if (repository.hasLockPin() && !repository.verifyLockPin(pin)) {
                                onError(if (isHebrew) "קוד שגוי" else "Incorrect PIN")
                                return@launch
                            }
                            val temp = selectedTempFile
                            if (temp == null || !temp.exists()) {
                                pendingPinAction = null
                                return@launch
                            }
                            if (!repository.hasLockPin()) repository.setLockPin(pin)
                            val finalName = if (docNameText.isNotBlank()) docNameText.trim() else "Document ${SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())}"
                            repository.saveFileToVault(
                                name = finalName,
                                notes = labelsText.trim(),
                                isPinned = isPinned,
                                isTemporary = isTemporary,
                                isLocked = true,
                                lockPin = pin,
                                sourceFile = temp,
                                mimeType = selectedMimeType
                            )
                            documents = repository.getDocuments()
                            selectedTempFile = null
                            docNameText = ""
                            labelsText = ""
                            isPinned = false
                            isTemporary = false
                            isLocked = false
                            pendingPinAction = null
                            Toast.makeText(context, if (isHebrew) "🔒 נשמר וננעל בארכיון!" else "🔒 Filed & encrypted in Cabinet!", Toast.LENGTH_SHORT).show()
                            currentScreen = AppScreen.FILE_CABINET
                            triggerSync(silent = true)
                        }

                        is PinAction.ChangePinFromSettings -> {
                            if (oldPin == null) {
                                repository.setLockPin(pin)
                                pendingPinAction = null
                                Toast.makeText(context, if (isHebrew) "🔒 הקוד נשמר" else "🔒 PIN saved", Toast.LENGTH_SHORT).show()
                            } else {
                                repository.changeLockPin(oldPin, pin).fold(
                                    onSuccess = { count ->
                                        documents = repository.getDocuments()
                                        pendingPinAction = null
                                        if (count > 0) triggerSync(silent = true)
                                        Toast.makeText(context, if (isHebrew) "🔒 הקוד שונה ($count קבצים עודכנו)" else "🔒 PIN changed ($count files re-encrypted)", Toast.LENGTH_SHORT).show()
                                    },
                                    onFailure = { err ->
                                        onError(err.message ?: "Failed to change PIN")
                                    }
                                )
                            }
                        }
                    }
                }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PinCodeDialog(
    isSetupMode: Boolean,
    isChangeMode: Boolean,
    isHebrew: Boolean,
    onDismiss: () -> Unit,
    onVerifyCurrentPin: (String) -> Boolean,
    onSubmitPin: (oldPin: String?, pin: String, onError: (String) -> Unit) -> Unit
) {
    // stage: 0 = verify current (change mode), 1 = enter pin / new pin, 2 = confirm new pin
    var stage by remember(isSetupMode, isChangeMode) {
        mutableStateOf(if (isChangeMode) 0 else 1)
    }
    var verifiedOldPin by remember { mutableStateOf<String?>(null) }
    var firstPin by remember { mutableStateOf("") }
    var currentInput by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var isBusy by remember { mutableStateOf(false) }

    val title = when (stage) {
        0 -> if (isHebrew) "הזן קוד נוכחי" else "Enter Current PIN"
        1 -> when {
            isChangeMode -> if (isHebrew) "הזן קוד חדש (4 ספרות)" else "Enter New 4-Digit PIN"
            isSetupMode -> if (isHebrew) "צור קוד נעילה (4 ספרות)" else "Create 4-Digit PIN"
            else -> if (isHebrew) "הזן קוד (4 ספרות)" else "Enter 4-Digit PIN"
        }
        else -> if (isHebrew) "אשר את הקוד החדש" else "Confirm 4-Digit PIN"
    }

    fun handleDigit(d: Char) {
        if (isBusy || currentInput.length >= 4) return
        errorMsg = null
        val updated = currentInput + d
        currentInput = updated
        if (updated.length < 4) return

        when (stage) {
            0 -> {
                if (onVerifyCurrentPin(updated)) {
                    verifiedOldPin = updated
                    currentInput = ""
                    stage = 1
                } else {
                    currentInput = ""
                    errorMsg = if (isHebrew) "קוד נוכחי שגוי" else "Incorrect current PIN"
                }
            }
            1 -> {
                if (isSetupMode || isChangeMode) {
                    firstPin = updated
                    currentInput = ""
                    stage = 2
                } else {
                    isBusy = true
                    onSubmitPin(null, updated) { err ->
                        isBusy = false
                        currentInput = ""
                        errorMsg = err
                    }
                }
            }
            else -> {
                if (updated != firstPin) {
                    currentInput = ""
                    errorMsg = if (isHebrew) "הקודים אינם תואמים" else "PINs do not match"
                } else {
                    isBusy = true
                    onSubmitPin(verifiedOldPin, updated) { err ->
                        isBusy = false
                        currentInput = ""
                        errorMsg = err
                    }
                }
            }
        }
    }

    BasicAlertDialog(
        onDismissRequest = { if (!isBusy) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        val dialogDensity = LocalDensity.current
        CompositionLocalProvider(
            LocalDensity provides Density(density = dialogDensity.density, fontScale = 1.0f),
            LocalLayoutDirection provides LayoutDirection.Ltr
        ) {
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = CardWhite,
                shadowElevation = 8.dp,
                border = androidx.compose.foundation.BorderStroke(1.dp, BorderColor),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp)
            ) {
                Column(
                    modifier = Modifier.padding(22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(SoftBlueBg),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Filled.Lock, contentDescription = null, tint = LockBlue, modifier = Modifier.size(24.dp))
                    }

                    Text(
                        text = title,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Black,
                        color = TextDark,
                        textAlign = TextAlign.Center
                    )

                    // 4 PIN Dots
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        repeat(4) { idx ->
                            val filled = idx < currentInput.length
                            Box(
                                modifier = Modifier
                                    .size(16.dp)
                                    .clip(CircleShape)
                                    .background(if (filled) LockBlue else Color.Transparent)
                                    .border(2.dp, if (filled) LockBlue else TextSubtle.copy(alpha = 0.4f), CircleShape)
                            )
                        }
                    }

                    if (!errorMsg.isNullOrBlank()) {
                        Text(
                            text = errorMsg!!,
                            color = RoseRed,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center
                        )
                    } else if (isBusy) {
                        CircularProgressIndicator(modifier = Modifier.size(22.dp), color = LockBlue, strokeWidth = 2.5.dp)
                    } else {
                        Spacer(modifier = Modifier.height(16.dp))
                    }

                    // Numeric Keypad
                    val rows = listOf(
                        listOf("1", "2", "3"),
                        listOf("4", "5", "6"),
                        listOf("7", "8", "9"),
                        listOf("C", "0", "⌫")
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        rows.forEach { row ->
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                row.forEach { key ->
                                    Surface(
                                        modifier = Modifier
                                            .size(64.dp)
                                            .clip(CircleShape)
                                            .clickable(enabled = !isBusy) {
                                                when (key) {
                                                    "C" -> { currentInput = ""; errorMsg = null }
                                                    "⌫" -> if (currentInput.isNotEmpty()) currentInput = currentInput.dropLast(1)
                                                    else -> handleDigit(key[0])
                                                }
                                            },
                                        shape = CircleShape,
                                        color = SurfaceRaised
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text(
                                                text = key,
                                                fontSize = if (key == "C" || key == "⌫") 16.sp else 20.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = if (key == "C") RoseRed else TextDark
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    TextButton(
                        onClick = onDismiss,
                        enabled = !isBusy
                    ) {
                        Text(if (isHebrew) "ביטול" else "Cancel", color = TextSubtle, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

fun openResolvedFile(context: Context, file: File, mimeType: String, forceChooser: Boolean = false) {
    try {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mimeType)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (forceChooser) {
            val chooserIntent = Intent.createChooser(intent, "Open with...").apply {
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooserIntent)
        } else {
            context.startActivity(intent)
        }
    } catch (e: Exception) {
        Toast.makeText(context, "No app found to open this file", Toast.LENGTH_SHORT).show()
    }
}

fun shareResolvedFile(context: Context, file: File, docName: String, docNotes: String, mimeType: String) {
    try {
        if (!file.exists()) {
            Toast.makeText(context, "File not found locally to share", Toast.LENGTH_SHORT).show()
            return
        }
        val ext = VaultRepository.extFromMimeOrPath(mimeType, file.name)
        val cleanBase = VaultRepository.sanitizeFileBaseName(docName, ext)
        val desiredName = "$cleanBase.$ext"
        val shareFile = if (file.name == desiredName) {
            file
        } else {
            val stageRoot = File(context.cacheDir, "share_staging")
            val stageDir = File(stageRoot, "${System.currentTimeMillis()}_${System.nanoTime() % 100000}").apply { mkdirs() }
            val staged = File(stageDir, desiredName)
            file.copyTo(staged, overwrite = true)
            staged
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", shareFile)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, docName)
            putExtra(Intent.EXTRA_TEXT, "$docName\n$docNotes")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(Intent.createChooser(intent, "Share Document"))
    } catch (e: Exception) {
        Toast.makeText(context, "Could not share file", Toast.LENGTH_SHORT).show()
    }
}

fun downloadResolvedFile(context: Context, srcFile: File, docName: String, mimeType: String) {
    try {
        if (!srcFile.exists() || srcFile.length() == 0L) {
            Toast.makeText(context, "File not found on device to download", Toast.LENGTH_SHORT).show()
            return
        }

        val ext = VaultRepository.extFromMimeOrPath(mimeType, srcFile.name)
        val safeName = VaultRepository.sanitizeFileBaseName(docName, ext)
        val displayName = "$safeName.$ext"

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, displayName)
                put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
                put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            if (uri != null) {
                resolver.openOutputStream(uri)?.use { out ->
                    srcFile.inputStream().use { it.copyTo(out) }
                }
                Toast.makeText(context, "Saved to Downloads: $displayName 📥", Toast.LENGTH_LONG).show()
            } else {
                Toast.makeText(context, "Failed to create download entry", Toast.LENGTH_SHORT).show()
            }
        } else {
            val downloadsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
            downloadsDir.mkdirs()
            var destFile = File(downloadsDir, displayName)
            var counter = 2
            while (destFile.exists()) {
                destFile = File(downloadsDir, "$safeName ($counter).$ext")
                counter++
            }
            srcFile.copyTo(destFile, overwrite = true)
            Toast.makeText(context, "Saved to Downloads: ${destFile.name} 📥", Toast.LENGTH_LONG).show()
        }
    } catch (e: Exception) {
        Toast.makeText(context, "Download failed: ${e.message}", Toast.LENGTH_SHORT).show()
    }
}

suspend fun openDocumentFile(context: Context, doc: VaultDocument, repository: VaultRepository, forceChooser: Boolean = false) {
    try {
        var file = File(doc.filePath)
        // If file missing locally, attempt on-demand retrieval from Google Drive or browser fallback
        if (!file.exists() || file.length() == 0L) {
            val fileId = doc.driveFileId.orEmpty()
            if (repository.getActiveCloudMode() == CloudSyncMode.GOOGLE_DRIVE && fileId.isNotBlank()) {
                Toast.makeText(context, "Fetching file from Google Drive...", Toast.LENGTH_SHORT).show()
                val downloadedPath = repository.downloadGoogleDriveFile(fileId, doc.fileName)
                if (downloadedPath != null) {
                    file = File(downloadedPath)
                }
            }
        }

        if (!file.exists() || file.length() == 0L) {
            // Direct Cloud Fallback: Open in Google Drive / Chrome
            if (repository.getActiveCloudMode() == CloudSyncMode.GOOGLE_DRIVE && !doc.driveFileUrl.isNullOrBlank()) {
                val browserIntent = Intent(Intent.ACTION_VIEW, Uri.parse(doc.driveFileUrl)).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(browserIntent)
                return
            }
            Toast.makeText(context, "File not found locally or in Drive", Toast.LENGTH_SHORT).show()
            return
        }

        openResolvedFile(context, file, doc.mimeType, forceChooser)
    } catch (e: Exception) {
        Toast.makeText(context, "No app found to open this file", Toast.LENGTH_SHORT).show()
    }
}

fun shareDocumentFile(context: Context, doc: VaultDocument) {
    shareResolvedFile(context, File(doc.filePath), doc.name, doc.notes, doc.mimeType)
}

fun downloadDocumentToStorage(context: Context, doc: VaultDocument) {
    downloadResolvedFile(context, File(doc.filePath), doc.name, doc.mimeType)
}

private fun handleIncomingShare(
    context: Context,
    intent: Intent,
    onFileSelected: (file: File, mimeType: String, suggestedName: String) -> Unit
) {
    val action = intent.action ?: return
    try {
        if (action == Intent.ACTION_SEND) {
            val uri: Uri? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
            } else {
                @Suppress("DEPRECATION")
                intent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)
            } ?: intent.data ?: intent.clipData?.let { cd ->
                if (cd.itemCount > 0) cd.getItemAt(0).uri else null
            }

            if (uri != null) {
                val rawType = intent.type ?: context.contentResolver.getType(uri) ?: "application/octet-stream"
                val displayName = getFileNameFromUri(context, uri) ?: "shared_doc"
                val ext = when {
                    rawType.contains("pdf", ignoreCase = true) || displayName.endsWith(".pdf", ignoreCase = true) -> "pdf"
                    rawType.contains("png", ignoreCase = true) || displayName.endsWith(".png", ignoreCase = true) -> "png"
                    rawType.contains("jpeg", ignoreCase = true) || rawType.contains("jpg", ignoreCase = true) || displayName.endsWith(".jpg", ignoreCase = true) || displayName.endsWith(".jpeg", ignoreCase = true) -> "jpg"
                    else -> displayName.substringAfterLast('.', "dat")
                }
                val mimeType = if (ext == "pdf") "application/pdf" else if (ext == "png") "image/png" else if (ext == "jpg") "image/jpeg" else rawType

                val tempFile = File(context.cacheDir, "shared_${System.currentTimeMillis()}.$ext")
                context.contentResolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(tempFile).use { output -> input.copyTo(output) }
                }

                val suggestedName = displayName.substringBeforeLast('.')
                onFileSelected(tempFile, mimeType, suggestedName)
            }
        } else if (action == Intent.ACTION_SEND_MULTIPLE) {
            val uris: ArrayList<Uri>? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java)
            } else {
                @Suppress("DEPRECATION")
                intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM)
            }

            if (!uris.isNullOrEmpty()) {
                if (uris.size == 1) {
                    val uri = uris[0]
                    val rawType = intent.type ?: context.contentResolver.getType(uri) ?: "application/octet-stream"
                    val displayName = getFileNameFromUri(context, uri) ?: "shared_doc"
                    val ext = if (rawType.contains("pdf")) "pdf" else if (rawType.contains("png")) "png" else "jpg"
                    val tempFile = File(context.cacheDir, "shared_${System.currentTimeMillis()}.$ext")
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        FileOutputStream(tempFile).use { output -> input.copyTo(output) }
                    }
                    onFileSelected(tempFile, if (ext == "pdf") "application/pdf" else "image/jpeg", displayName.substringBeforeLast('.'))
                } else {
                    val tempPdf = File(context.cacheDir, "shared_multi_${System.currentTimeMillis()}.pdf")
                    val converted = convertImagesToPdf(context, uris, tempPdf)
                    if (converted) {
                        val dateStr = SimpleDateFormat("yyyyMMdd_HHmm", Locale.getDefault()).format(Date())
                        onFileSelected(tempPdf, "application/pdf", "Multi-page Document $dateStr")
                    } else {
                        val uri = uris[0]
                        val displayName = getFileNameFromUri(context, uri) ?: "shared_doc"
                        val tempFile = File(context.cacheDir, "shared_${System.currentTimeMillis()}.jpg")
                        context.contentResolver.openInputStream(uri)?.use { input ->
                            FileOutputStream(tempFile).use { output -> input.copyTo(output) }
                        }
                        onFileSelected(tempFile, "image/jpeg", displayName.substringBeforeLast('.'))
                    }
                }
            }
        }
    } catch (e: Exception) {
        Toast.makeText(context, "Error reading shared file: ${e.message}", Toast.LENGTH_SHORT).show()
    }
}

private fun convertImagesToPdf(context: Context, uris: List<Uri>, destFile: File): Boolean {
    val pdfDoc = PdfDocument()
    try {
        var pageNum = 1
        for (uri in uris) {
            val bitmap = context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream)
            } ?: continue

            val pageInfo = PdfDocument.PageInfo.Builder(bitmap.width, bitmap.height, pageNum).create()
            val page = pdfDoc.startPage(pageInfo)
            page.canvas.drawBitmap(bitmap, 0f, 0f, null)
            pdfDoc.finishPage(page)
            bitmap.recycle()
            pageNum++
        }
        if (pageNum == 1) return false
        destFile.outputStream().use { out ->
            pdfDoc.writeTo(out)
        }
        return true
    } catch (_: Exception) {
        return false
    } finally {
        pdfDoc.close()
    }
}

private fun getFileNameFromUri(context: Context, uri: Uri): String? {
    var result: String? = null
    if (uri.scheme == "content") {
        try {
            val cursor = context.contentResolver.query(uri, null, null, null, null)
            cursor?.use {
                if (it.moveToFirst()) {
                    val idx = it.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) {
                        result = it.getString(idx)
                    }
                }
            }
        } catch (_: Exception) {}
    }
    if (result == null) {
        result = uri.path
        val cut = result?.lastIndexOf('/') ?: -1
        if (cut != -1) {
            result = result?.substring(cut + 1)
        }
    }
    return result
}
