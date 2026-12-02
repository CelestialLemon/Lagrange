package com.celestiallemon.lagrange.ui.system

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.celestiallemon.lagrange.data.UserPrefs
import com.celestiallemon.lagrange.digest.DigestService
import com.celestiallemon.lagrange.domain.digest.DigestKind
import com.celestiallemon.lagrange.harvest.HarvestTrigger
import com.celestiallemon.lagrange.ui.afterReady
import com.celestiallemon.lagrange.ui.graph
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class DigestSettingsViewModel(app: Application) : AndroidViewModel(app) {
    private val graph = app.graph

    val prefs: StateFlow<UserPrefs?> = graph.afterReady { preferences.prefs }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    // -- Reflection digests (the app graph reschedules the workers whenever these settings change) -----------------

    private val _digestMessage = MutableStateFlow<String?>(null)

    /** Result of the last "Send preview digest", shown under the buttons. */
    val digestMessage: StateFlow<String?> = _digestMessage.asStateFlow()

    fun setDailyDigestEnabled(enabled: Boolean) = launchIo { graph.preferences.setDailyDigest(enabled = enabled) }

    fun setDailyDigestMinute(minuteOfDay: Int) = launchIo { graph.preferences.setDailyDigest(minuteOfDay = minuteOfDay) }

    fun setWeeklyDigestEnabled(enabled: Boolean) = launchIo { graph.preferences.setWeeklyDigest(enabled = enabled) }

    fun setWeeklyDigestDay(dayOfWeek: Int) = launchIo { graph.preferences.setWeeklyDigest(dayOfWeek = dayOfWeek) }

    fun setWeeklyDigestMinute(minuteOfDay: Int) = launchIo { graph.preferences.setWeeklyDigest(minuteOfDay = minuteOfDay) }

    /** Posts what the digest would say right now; never counts as the real one for that day or week. */
    fun sendPreviewDigest(kind: DigestKind) = launchIo {
        _digestMessage.value = "Composing ${kind.label()} preview…"
        // Fresh numbers first, as the scheduled digest does.
        runCatching { graph.harvestAndDerive(HarvestTrigger.MANUAL, recomputeInline = true) }
            .onFailure { if (it is CancellationException) throw it }
        val outcome = try {
            graph.digests.sendTest(kind)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _digestMessage.value = "Couldn't compose the ${kind.label()} preview: ${e.message ?: e.javaClass.simpleName}"
            return@launchIo
        }
        _digestMessage.value = when (outcome) {
            DigestService.Outcome.POSTED -> "Preview ${kind.label()} digest posted."
            DigestService.Outcome.NOTIFICATIONS_OFF -> "Notifications are off for Lagrange, so nothing was posted."
            DigestService.Outcome.NOTHING_TO_SAY -> when (kind) {
                DigestKind.DAILY -> "Nothing to summarize yet: no recorded data for that day."
                DigestKind.WEEKLY -> "Nothing to summarize yet: no fully covered day in the last week."
            }
            DigestService.Outcome.ALREADY_POSTED -> "Already posted."
        }
    }

    fun clearDigestMessage() {
        _digestMessage.value = null
    }

    private fun DigestKind.label() = if (this == DigestKind.DAILY) "daily" else "weekly"

    private fun launchIo(block: suspend () -> Unit) = viewModelScope.launch {
        try {
            graph.awaitReady()
            withContext(Dispatchers.IO) { block() }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _digestMessage.value = e.message ?: "Could not save digest setting."
        }
    }

}
