package com.glyph.launcher.ui.settings

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.glyph.launcher.BuildConfig
import com.glyph.launcher.data.update.AvailableUpdate
import com.glyph.launcher.data.update.UpdateState
import com.glyph.launcher.ui.components.GlassPanel
import com.glyph.launcher.ui.components.PillButton
import com.glyph.launcher.ui.theme.GlassFill
import com.glyph.launcher.ui.theme.GlyphBrand
import com.glyph.launcher.ui.theme.GlyphDanger
import com.glyph.launcher.ui.theme.GlyphTypography
import com.glyph.launcher.ui.theme.GlyphWhiteHigh
import com.glyph.launcher.ui.theme.GlyphWhiteMedium

/** What the update card shows for one [UpdateState]. */
private class UpdateCard(
    val headline: String,
    val detail: String? = null,
    val notes: String? = null,
    val error: Boolean = false,
    /** 0..1 while downloading, -1 for "busy, amount unknown", null for no bar. */
    val progress: Float? = null,
    val action: String,
    val highlight: Boolean = false,
    val onAction: () -> Unit = {},
    val update: AvailableUpdate? = null
)

/**
 * The updater in Settings › About: says where things are and offers the one next step.
 *
 * The action button is always the same button with a changing label (it is never swapped for
 * another one), so D-pad focus stays on it while the update moves from step to step.
 */
@Composable
fun UpdatePanel(
    state: UpdateState,
    canInstall: Boolean,
    onCheck: () -> Unit,
    onDownload: () -> Unit,
    onCancel: () -> Unit,
    onInstall: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val card = when (state) {
        UpdateState.Idle -> UpdateCard(
            headline = "Version ${BuildConfig.VERSION_NAME}",
            detail = "New versions come from github.com/${BuildConfig.UPDATE_REPO}.",
            action = "CHECK FOR UPDATES", onAction = onCheck
        )
        UpdateState.Checking -> UpdateCard(headline = "Checking for updates…", progress = -1f, action = "CHECKING…")
        UpdateState.UpToDate -> UpdateCard(
            headline = "You have the latest version",
            detail = "Version ${BuildConfig.VERSION_NAME}.",
            action = "CHECK AGAIN", onAction = onCheck
        )
        is UpdateState.Available -> {
            val asset = state.update.asset
            if (asset != null) UpdateCard(
                headline = "Version ${state.update.version} is available",
                detail = "You have ${BuildConfig.VERSION_NAME}.",
                notes = state.update.notes,
                action = if (asset.size > 0) "DOWNLOAD · ${megabytes(asset.size)}" else "DOWNLOAD",
                highlight = true, onAction = onDownload, update = state.update
            ) else UpdateCard(
                headline = "Version ${state.update.version} is available",
                detail = "This release has no file RomVeil can install itself. Get it from the release page.",
                notes = state.update.notes,
                action = "CHECK AGAIN", onAction = onCheck, update = state.update
            )
        }
        is UpdateState.Downloading -> UpdateCard(
            headline = "Downloading version ${state.update.version}…",
            detail = state.fraction?.let { "${(it * 100).toInt()}%" },
            progress = state.fraction ?: -1f,
            action = "CANCEL", onAction = onCancel
        )
        is UpdateState.Ready -> UpdateCard(
            headline = "Version ${state.update.version} is ready to install",
            detail = listOfNotNull(
                state.note,
                "Android asks you to confirm. RomVeil closes while it updates; open it again afterwards.",
                "The first time, Android may also ask you to allow RomVeil to install apps.".takeIf { !canInstall }
            ).joinToString(" "),
            action = "INSTALL", highlight = true, onAction = onInstall, update = state.update
        )
        is UpdateState.Installing -> UpdateCard(
            headline = "Installing version ${state.update.version}…",
            detail = "Confirm the install on Android's screen. RomVeil closes while it updates; open it again afterwards.",
            progress = -1f, action = "WAITING…"
        )
        is UpdateState.Failed -> UpdateCard(
            headline = state.message, error = true,
            action = if (state.update?.asset != null) "TRY AGAIN" else "CHECK AGAIN",
            onAction = if (state.update?.asset != null) onDownload else onCheck,
            update = state.update
        )
    }

    GlassPanel(modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Text(card.headline, style = GlyphTypography.bodyLarge.copy(color = if (card.error) GlyphDanger else GlyphWhiteHigh))
            card.detail?.let {
                Spacer(Modifier.height(4.dp))
                Text(it, style = GlyphTypography.bodySmall.copy(color = GlyphWhiteMedium, lineHeight = 18.sp))
            }
            card.notes?.takeIf { it.isNotBlank() }?.let {
                Spacer(Modifier.height(10.dp))
                Text(
                    it,
                    style = GlyphTypography.bodySmall.copy(color = GlyphWhiteMedium, lineHeight = 18.sp),
                    maxLines = 10, overflow = TextOverflow.Ellipsis
                )
            }
            card.progress?.let { progress ->
                Spacer(Modifier.height(12.dp))
                val bar = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp))
                if (progress < 0f) LinearProgressIndicator(modifier = bar, color = GlyphBrand, trackColor = GlassFill)
                else LinearProgressIndicator(progress = { progress }, modifier = bar, color = GlyphBrand, trackColor = GlassFill)
            }
            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PillButton(text = card.action, primary = card.highlight, onClick = card.onAction)
                val page = card.update?.pageUrl?.takeIf { it.startsWith("https://") }
                if (page != null) {
                    PillButton(text = "RELEASE PAGE", onClick = {
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(page)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                        }.onFailure {
                            // TV boxes often have no browser.
                            Toast.makeText(
                                context, "No browser here. Open ${page.removePrefix("https://")} on another device.", Toast.LENGTH_LONG
                            ).show()
                        }
                    })
                }
            }
        }
    }
}

private fun megabytes(bytes: Long): String = "%.1f MB".format(bytes / (1024f * 1024f))
