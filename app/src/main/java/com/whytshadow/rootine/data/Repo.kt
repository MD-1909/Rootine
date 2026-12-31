package com.whytshadow.rootine.data

import android.content.Context
import com.whytshadow.rootine.notify.AlarmScheduler
import com.whytshadow.rootine.widget.RootineWidget
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.File
import java.time.LocalDate
import java.util.UUID

/** Single source of truth, persisted as one JSON file. Every change refreshes alarms and the widget. */
object Repo {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val mutex = Mutex()
    private lateinit var file: File
    private lateinit var appContext: Context
    private val _state = MutableStateFlow(AppState())
    val state: StateFlow<AppState> get() = _state
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    fun init(context: Context) {
        if (::file.isInitialized) return
        appContext = context.applicationContext
        file = File(appContext.filesDir, "state.json")
        _state.value = runCatching { json.decodeFromString<AppState>(file.readText()) }.getOrElse { AppState() }
    }

    suspend fun update(transform: (AppState) -> AppState) {
        mutex.withLock {
            val next = transform(_state.value)
            if (next == _state.value) return
            _state.value = next
            withContext(Dispatchers.IO) {
                val tmp = File(file.parentFile, "state.json.tmp")
                tmp.writeText(json.encodeToString(AppState.serializer(), next))
                if (!tmp.renameTo(file)) { file.delete(); tmp.renameTo(file) }
            }
        }
        refresh()
    }

    fun launchUpdate(transform: (AppState) -> AppState) { scope.launch { update(transform) } }

    suspend fun refresh() {
        AlarmScheduler.reschedule(appContext)
        RootineWidget.refresh(appContext)
    }

    /** Drops stale history: struck-off reminders from earlier days and old weekly bookkeeping. */
    suspend fun prune(today: LocalDate = LocalDate.now()) = update { s ->
        val day = today.toEpochDay()
        val keep: (String) -> Boolean = { (it.substringAfter('@').toLongOrNull() ?: day) >= day - 14 }
        s.copy(
            reminders = s.reminders.filter { it.doneDay == null || it.doneDay >= day },
            weeklyDone = s.weeklyDone.filter(keep).toSet(),
            weeklyCancelled = s.weeklyCancelled.filter(keep).toSet(),
            deferrals = s.deferrals.filter { it.toDay >= day - 14 },
        )
    }

    fun newId(): String = UUID.randomUUID().toString().take(8)
}
