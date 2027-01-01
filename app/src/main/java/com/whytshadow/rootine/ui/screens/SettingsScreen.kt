package com.whytshadow.rootine.ui.screens

import android.app.NotificationManager
import android.content.Intent
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.whytshadow.rootine.ui.UpdateDialog
import com.whytshadow.rootine.update.Updater
import kotlinx.coroutines.launch
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.whytshadow.rootine.data.AppState
import com.whytshadow.rootine.data.Prayer
import com.whytshadow.rootine.data.Repo
import com.whytshadow.rootine.data.SpanKind
import com.whytshadow.rootine.data.SpanSettings
import com.whytshadow.rootine.domain.fmt
import com.whytshadow.rootine.domain.spanEndMinute
import com.whytshadow.rootine.widget.TimelineRenderer
import androidx.compose.ui.graphics.Color
import com.whytshadow.rootine.ui.DayChips
import com.whytshadow.rootine.ui.Mini
import com.whytshadow.rootine.ui.Panel
import com.whytshadow.rootine.ui.SectionGap
import com.whytshadow.rootine.ui.Stepper
import com.whytshadow.rootine.ui.SwitchRow
import com.whytshadow.rootine.ui.TimeRow
import com.whytshadow.rootine.ui.ValueRow
import com.whytshadow.rootine.ui.pinWidget
import com.whytshadow.rootine.ui.theme.Pda

@Composable
fun SettingsScreen(state: AppState) {
    val context = LocalContext.current
    var resumes by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { resumes++ }
    val n = state.namaz

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp)) {
        Text("./settings", style = MaterialTheme.typography.titleLarge, color = Pda.Blue)
        Mini("// system parameters")
        SectionGap()

        key(resumes) { Panel("SYSTEM") {
            val nm = context.getSystemService(NotificationManager::class.java)
            val pm = context.getSystemService(PowerManager::class.java)
            ValueRow("Notifications", if (nm.areNotificationsEnabled()) "OK" else "OFF ›") {
                context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
            }
            ValueRow("Battery unrestricted", if (pm.isIgnoringBatteryOptimizations(context.packageName)) "OK" else "NO ›") {
                context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
            }
            ValueRow("Add widget to home", "PIN ›") { pinWidget(context) }
        } }
        SectionGap()

        val updateStatus by Updater.status.collectAsStateWithLifecycle()
        var showUpdate by remember { mutableStateOf(false) }
        val scope = rememberCoroutineScope()
        Panel("UPDATES") {
            SwitchRow("Check automatically", state.autoCheckUpdates, sub = "Once a day; notifies you when a new version is out") { on ->
                Repo.launchUpdate { it.copy(autoCheckUpdates = on) }
            }
            ValueRow("Check for updates", if (updateStatus is Updater.Status.Checking) "…" else "CHECK ›") {
                showUpdate = true
                scope.launch { Updater.checkNow(context) }
            }
            Mini("// installed v${Updater.installedVersion(context)} · from github.com/MD-1909/Rootine")
        }
        if (showUpdate) UpdateDialog(updateStatus) { showUpdate = false; Updater.status.value = Updater.Status.Idle }
        SectionGap()

        Panel("END-OF-DAY REVIEW") {
            SwitchRow(
                "Review unfinished tasks", state.review.enabled,
                sub = if (state.review.enabled) "Asks to move undone weekly tasks to tomorrow or cancel"
                else "Off: missed weekly tasks are simply missed",
            ) { on -> Repo.launchUpdate { it.copy(review = it.review.copy(enabled = on)) } }
            if (state.review.enabled) TimeRow("Review time", state.review.time) { m ->
                Repo.launchUpdate { it.copy(review = it.review.copy(time = m)) }
            }
        }
        SectionGap()

        SpanPanel(SpanKind.SLEEP, state.sleep, "Sleep", "Bedtime to wake-up; offline also ends at wake-up")
        SectionGap()
        SpanPanel(SpanKind.OFFLINE, state.offline, "Offline", "Screens down from this time until you wake up", wakeMinute = spanEndMinute(state, SpanKind.OFFLINE))
        SectionGap()
        SpanPanel(SpanKind.WORK, state.work, "Work hours", "Background context on weekdays, never \"now\", never alerts")
        SectionGap()
        Panel("NAMAZ") {
            SwitchRow("Namaz features", n.enabled, sub = "Timeline blocks + jamat alerts") { on ->
                Repo.launchUpdate { it.copy(namaz = it.namaz.copy(enabled = on)) }
            }
            if (n.enabled) {
                Mini("// JAMAT TIMINGS", Pda.Teal)
                listOf(Prayer.FAJR, Prayer.DHUHR, Prayer.ASR, Prayer.MAGHRIB, Prayer.ISHA).forEach { p ->
                    TimeRow(p.label, n.jamat[p.name] ?: 0) { m ->
                        Repo.launchUpdate { it.copy(namaz = it.namaz.copy(jamat = it.namaz.jamat + (p.name to m))) }
                    }
                }
                SwitchRow("Jumu'ah on Fridays", n.jumuahEnabled, sub = "Replaces Dhuhr on Friday") { on ->
                    Repo.launchUpdate { it.copy(namaz = it.namaz.copy(jumuahEnabled = on)) }
                }
                if (n.jumuahEnabled) TimeRow("Jumu'ah", n.jumuah) { m ->
                    Repo.launchUpdate { it.copy(namaz = it.namaz.copy(jumuah = m)) }
                }
                Stepper("Alert before", n.leadMinutes, "m", 5, 0..120) { v ->
                    Repo.launchUpdate { it.copy(namaz = it.namaz.copy(leadMinutes = v)) }
                }
                Stepper("Block length", n.durationMinutes, "m", 5, 5..90) { v ->
                    Repo.launchUpdate { it.copy(namaz = it.namaz.copy(durationMinutes = v)) }
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun SpanPanel(kind: SpanKind, cfg: SpanSettings, title: String, sub: String, wakeMinute: Int? = null) {
    fun update(f: (SpanSettings) -> SpanSettings) = Repo.launchUpdate { it.withSpan(kind, f(it.span(kind))) }
    val color = Color(TimelineRenderer.spanColor(kind))
    Panel(kind.label.uppercase()) {
        SwitchRow(title, cfg.enabled, sub = sub) { on -> update { it.copy(enabled = on) } }
        if (!cfg.enabled) return@Panel
        TimeRow(if (kind == SpanKind.SLEEP) "Bedtime" else "Start", cfg.start) { m -> update { it.copy(start = m) } }
        if (wakeMinute != null) Mini("// ends at wake-up · ${fmt(wakeMinute)} (set in SLEEP above)", color)
        else TimeRow(if (kind == SpanKind.SLEEP) "Wake up" else "End", cfg.end) { m -> update { it.copy(end = m) } }
        Spacer(Modifier.height(4.dp))
        DayChips(cfg.days) { d -> update { it.copy(days = d) } }
        Spacer(Modifier.height(4.dp))
        if (kind != SpanKind.WORK) {
            SwitchRow("Alert", cfg.notify, sub = if (cfg.notify) null else "Notify before it starts") { on -> update { it.copy(notify = on) } }
            if (cfg.notify) Stepper("Before", cfg.notifyBefore, "m", 5, 0..120) { v -> update { it.copy(notifyBefore = v) } }
        }
        SwitchRow("Show on widget", cfg.showOnWidget, sub = "Hatched band on the 4-hour timeline") { on -> update { it.copy(showOnWidget = on) } }
    }
}