package com.whytshadow.rootine.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.whytshadow.rootine.ui.theme.Pda
import com.whytshadow.rootine.update.Updater

/** Release notes + install flow for an available update. Shown from Settings or the update notification. */
@Composable
fun UpdateDialog(status: Updater.Status, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val release = when (status) {
        is Updater.Status.Available -> status.release
        is Updater.Status.Downloading -> status.release
        is Updater.Status.Installing -> status.release
        else -> null
    }
    var needsPermission by remember { mutableStateOf(false) }
    when {
        release != null -> PdaDialog(
            "UPDATE v${release.version}",
            onDismiss = onDismiss,
            confirm = when (status) {
                is Updater.Status.Downloading -> "${status.percent}%"
                is Updater.Status.Installing -> "INSTALLING…"
                else -> "INSTALL"
            },
            onConfirm = {
                if (status !is Updater.Status.Available) return@PdaDialog
                if (!Updater.canInstall(context)) {
                    needsPermission = true
                    context.startActivity(Updater.installPermissionIntent(context))
                } else {
                    needsPermission = false
                    Updater.downloadAndInstall(context, release)
                }
            },
        ) {
            Mini("// installed v${Updater.installedVersion(context)} → v${release.version}", Pda.Blue)
            Box(Modifier.fillMaxWidth().heightIn(max = 320.dp).verticalScroll(rememberScrollState()).padding(vertical = 6.dp)) {
                Text(release.notes.ifBlank { "No release notes." }, style = MaterialTheme.typography.bodyMedium)
            }
            if (needsPermission) Mini("// allow \"Install unknown apps\" for Rootine, then tap INSTALL again", Pda.Warn)
            if (status is Updater.Status.Installing) Mini("// Android may ask you to confirm the update", Pda.Dim)
        }
        status is Updater.Status.Failed -> PdaDialog("UPDATE FAILED", onDismiss = onDismiss, confirm = "OK", onConfirm = onDismiss) {
            Text(status.message, style = MaterialTheme.typography.bodyMedium)
        }
        status is Updater.Status.UpToDate -> PdaDialog("UP TO DATE", onDismiss = onDismiss, confirm = "OK", onConfirm = onDismiss) {
            Text("You're on the latest version (v${status.version}).", style = MaterialTheme.typography.bodyMedium)
        }
        status is Updater.Status.Checking -> PdaDialog("CHECKING…", onDismiss = onDismiss, confirm = "HIDE", onConfirm = onDismiss) {
            Mini("// asking GitHub for the latest release")
        }
    }
}
