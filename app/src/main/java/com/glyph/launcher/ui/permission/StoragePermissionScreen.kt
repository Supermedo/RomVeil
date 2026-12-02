package com.glyph.launcher.ui.permission

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.glyph.launcher.ui.components.AppLogo
import com.glyph.launcher.ui.components.InitialFocus
import com.glyph.launcher.ui.components.PillButton
import com.glyph.launcher.ui.theme.GameMetadata
import com.glyph.launcher.ui.theme.GlyphBlack
import com.glyph.launcher.ui.theme.GlyphBrand
import com.glyph.launcher.ui.theme.GlyphTypography
import com.glyph.launcher.ui.theme.GlyphWhiteHigh
import com.glyph.launcher.ui.theme.GlyphWhiteMedium
import com.glyph.launcher.ui.theme.PlatformLabel

/**
 * Storage access gate.
 *
 * - Android 11+: needs "All files access" (MANAGE_EXTERNAL_STORAGE) so emulators can open
 *   ROMs by file path. Granted in system Settings; we re-check every time the app resumes.
 * - Android 8–10: needs the classic READ/WRITE storage runtime permissions (the old screen
 *   skipped this, so launches that copy ROMs to shared storage failed on those versions).
 */
@Composable
fun StoragePermissionScreen(
    onPermissionGranted: () -> Unit,
    onBack: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val granted by rememberUpdatedState(onPermissionGranted)
    var hasPermission by remember { mutableStateOf(hasStorageAccess(context)) }
    var deniedOnce by remember { mutableStateOf(false) }

    val legacyRequest = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        hasPermission = hasStorageAccess(context)
        if (!hasPermission && result.values.any { !it }) deniedOnce = true
    }

    BackHandler(enabled = onBack != null) { onBack?.invoke() }

    // Re-check whenever we come back from system Settings.
    LaunchedEffect(lifecycleOwner) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            hasPermission = hasStorageAccess(context)
        }
    }
    LaunchedEffect(hasPermission) {
        if (hasPermission) granted()
    }
    if (hasPermission) return

    val isAllFiles = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
    val button = remember { FocusRequester() }

    Box(
        Modifier
            .fillMaxSize()
            .background(GlyphBlack)
            .background(Brush.radialGradient(listOf(GlyphBrand.copy(alpha = 0.22f), GlyphBlack), radius = 1200f))
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 32.dp, vertical = 24.dp)
        ) {
            AppLogo(size = 84.dp)
            Spacer(Modifier.height(14.dp))
            Text("RomVeil", style = GlyphTypography.headlineLarge.copy(color = GlyphWhiteHigh))
            Spacer(Modifier.height(6.dp))
            Text("STORAGE ACCESS", style = PlatformLabel.copy(color = GlyphBrand))
            Spacer(Modifier.height(16.dp))
            Text(
                text = if (isAllFiles) {
                    "Emulators open your games by file path, so RomVeil needs \"All files access\".\n" +
                        "Tap Continue, find RomVeil, and turn the switch on. RomVeil only reads your ROM folders and never uploads files."
                } else {
                    "RomVeil needs storage access to find your games and hand them to emulators. " +
                        "It only reads your ROM folders and never uploads files."
                },
                style = GameMetadata.copy(color = GlyphWhiteMedium, letterSpacing = 0.2.sp, lineHeight = 21.sp),
                textAlign = TextAlign.Center,
                modifier = Modifier.widthIn(max = 520.dp)
            )
            if (deniedOnce) {
                Spacer(Modifier.height(10.dp))
                Text(
                    "Permission was denied. If the prompt no longer appears, allow Storage in App info.",
                    style = GameMetadata.copy(color = GlyphWhiteMedium, fontSize = 12.sp, letterSpacing = 0.2.sp),
                    textAlign = TextAlign.Center
                )
            }
            Spacer(Modifier.height(28.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (onBack != null) PillButton(text = "EXIT", onClick = onBack)
                PillButton(
                    text = "CONTINUE",
                    icon = Icons.Default.Lock,
                    primary = true,
                    modifier = Modifier.focusRequester(button),
                    onClick = {
                        when {
                            isAllFiles -> openAllFilesAccessSettings(context)
                            deniedOnce -> openAppDetails(context)
                            else -> legacyRequest.launch(LEGACY_PERMISSIONS)
                        }
                    }
                )
            }
        }
    }
    InitialFocus(button)
}

private val LEGACY_PERMISSIONS = arrayOf(
    Manifest.permission.READ_EXTERNAL_STORAGE,
    Manifest.permission.WRITE_EXTERNAL_STORAGE
)

/** True when RomVeil can read ROMs by path (and write launch copies to shared storage). */
fun hasStorageAccess(context: Context): Boolean =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        Environment.isExternalStorageManager()
    } else {
        LEGACY_PERMISSIONS.all { ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED }
    }

private fun openAllFilesAccessSettings(context: Context) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return
    val attempts = listOf(
        Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:${context.packageName}")),
        Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION),
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))
    )
    attempts.firstOrNull { runCatching { context.startActivity(it) }.isSuccess }
}

private fun openAppDetails(context: Context) {
    runCatching {
        context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}")))
    }
}
