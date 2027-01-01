package com.whytshadow.rootine.ui

import android.Manifest
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.whytshadow.rootine.data.Repo
import com.whytshadow.rootine.ui.screens.BlueprintScreen
import com.whytshadow.rootine.ui.screens.SettingsScreen
import com.whytshadow.rootine.ui.screens.DayScreen
import com.whytshadow.rootine.ui.theme.Pda
import com.whytshadow.rootine.ui.theme.RootineTheme
import com.whytshadow.rootine.widget.RootineWidgetReceiver
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import androidx.lifecycle.lifecycleScope
import com.whytshadow.rootine.update.Updater

class MainActivity : ComponentActivity() {
    companion object {
        const val EXTRA_REVIEW = "review"
        const val EXTRA_UPDATE = "update"
    }

    private val openReview = MutableStateFlow(false)
    private val openUpdate = MutableStateFlow(false)

    private fun handleUpdateIntent(intent: Intent) {
        if (!intent.getBooleanExtra(EXTRA_UPDATE, false)) return
        openUpdate.value = true
        lifecycleScope.launch { Updater.checkNow(this@MainActivity) }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        openReview.value = intent.getBooleanExtra(EXTRA_REVIEW, false)
        handleUpdateIntent(intent)
        setContent {
            RootineTheme {
                val state by Repo.state.collectAsStateWithLifecycle()
                val review by openReview.collectAsStateWithLifecycle()
                var tab by rememberSaveable { mutableStateOf(0) }
                NotificationPermission()
                val showUpdate by openUpdate.collectAsStateWithLifecycle()
                val updateStatus by Updater.status.collectAsStateWithLifecycle()
                if (showUpdate) UpdateDialog(updateStatus) { openUpdate.value = false; Updater.status.value = Updater.Status.Idle }
                Column(Modifier.fillMaxSize().background(Pda.Bg).statusBarsPadding().navigationBarsPadding()) {
                    Box(Modifier.weight(1f)) {
                        when (tab) {
                            0 -> DayScreen(state, review, onReviewClosed = { openReview.value = false }, onOpenReview = { openReview.value = true })
                            1 -> BlueprintScreen(state)
                            else -> SettingsScreen(state)
                        }
                    }
                    TabBar(tab) { tab = it }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.getBooleanExtra(EXTRA_REVIEW, false)) openReview.value = true
        handleUpdateIntent(intent)
    }
}

@Composable
private fun NotificationPermission() {
    if (Build.VERSION.SDK_INT < 33) return
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    LaunchedEffect(Unit) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}

@Composable
private fun TabBar(selected: Int, onSelect: (Int) -> Unit) {
    Row(
        Modifier.fillMaxWidth().background(Color(0xFF070B11)).padding(horizontal = 10.dp, vertical = 8.dp),
    ) {
        listOf("~/root/ine", "./blueprint", "./settings").forEachIndexed { i, label ->
            val on = i == selected
            Box(
                Modifier.weight(1f).padding(horizontal = 4.dp)
                    .border(1.dp, if (on) Pda.Blue else Pda.Border.copy(alpha = 0.5f), RoundedCornerShape(3.dp))
                    .background(if (on) Color(0xFF0B2A47) else Color.Transparent, RoundedCornerShape(3.dp))
                    .clickable { onSelect(i) }
                    .padding(vertical = 10.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    if (on) "[$label]" else label,
                    color = if (on) Pda.Blue else Pda.Dim,
                    style = MaterialTheme.typography.labelLarge, letterSpacing = 1.5.sp, maxLines = 1, softWrap = false,
                )
            }
        }
    }
}

fun hasWidget(context: android.content.Context): Boolean =
    AppWidgetManager.getInstance(context)
        .getAppWidgetIds(ComponentName(context, RootineWidgetReceiver::class.java)).isNotEmpty()

fun pinWidget(context: android.content.Context) {
    val mgr = AppWidgetManager.getInstance(context)
    if (mgr.isRequestPinAppWidgetSupported) {
        mgr.requestPinAppWidget(ComponentName(context, RootineWidgetReceiver::class.java), null, null)
    }
}

@Composable
fun SectionGap() = Spacer(Modifier.height(10.dp))
