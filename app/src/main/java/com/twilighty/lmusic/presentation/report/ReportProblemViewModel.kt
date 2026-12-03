package com.twilighty.lmusic.presentation.report

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.twilighty.lmusic.BuildConfig
import com.twilighty.lmusic.data.crash.CrashReport
import com.twilighty.lmusic.data.crash.CrashReportStore
import com.twilighty.lmusic.data.crash.Diagnostics
import com.twilighty.lmusic.data.crash.DiagnosticsCollector
import com.twilighty.lmusic.data.crash.ErrorReporter
import com.twilighty.lmusic.data.crash.IssueReport
import com.twilighty.lmusic.data.crash.IssueReportInput
import com.twilighty.lmusic.data.crash.ProblemEntry
import com.twilighty.lmusic.data.crash.RecentLogBuffer
import com.twilighty.lmusic.data.crash.Redactor
import com.twilighty.lmusic.data.crash.ReportPlatform
import com.twilighty.lmusic.data.crash.ReportSource
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

data class ReportProblemUiState(
    val description: String = "",
    val steps: String = "",
    val source: ReportSource? = null,
    val platform: ReportPlatform = ReportPlatform.PHONE,
    val includeDiagnostics: Boolean = true,
    val includeCrash: Boolean = true,
    val includeProblems: Boolean = true,
    val loading: Boolean = true,
    val diagnostics: Diagnostics? = null,
    val crash: CrashReport? = null,
    val problems: List<ProblemEntry> = emptyList(),
    /** Recent app log, already redacted. */
    val logTail: String = "",
)

@HiltViewModel
class ReportProblemViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val diagnosticsCollector: DiagnosticsCollector,
) : ViewModel() {

    private val _state = MutableStateFlow(ReportProblemUiState(problems = ErrorReporter.recent()))
    val state: StateFlow<ReportProblemUiState> = _state.asStateFlow()

    /** The report as it would be sent now (for the preview), rebuilt shortly after each change. */
    @OptIn(FlowPreview::class)
    val preview: StateFlow<IssueReport?> = _state
        .debounce(250)
        .map { if (it.loading) null else buildReport(it) }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    init {
        viewModelScope.launch {
            val diagnostics = runCatching { diagnosticsCollector.collect() }.getOrNull()
            val (crash, log) = withContext(Dispatchers.IO) {
                val crash = runCatching { CrashReportStore.read(context) }.getOrNull()
                crash to Redactor.redact(RecentLogBuffer.snapshot())
            }
            _state.update {
                it.copy(
                    loading = false,
                    diagnostics = diagnostics,
                    crash = crash,
                    problems = ErrorReporter.recent(),
                    logTail = log,
                )
            }
        }
    }

    fun setDescription(value: String) = _state.update { it.copy(description = value) }
    fun setSteps(value: String) = _state.update { it.copy(steps = value) }
    fun setSource(value: ReportSource?) = _state.update { it.copy(source = value) }
    fun setPlatform(value: ReportPlatform) = _state.update { it.copy(platform = value) }
    fun setIncludeDiagnostics(value: Boolean) = _state.update { it.copy(includeDiagnostics = value) }
    fun setIncludeCrash(value: Boolean) = _state.update { it.copy(includeCrash = value) }
    fun setIncludeProblems(value: Boolean) = _state.update { it.copy(includeProblems = value) }

    fun clearProblems() {
        ErrorReporter.clear()
        _state.update { it.copy(problems = emptyList()) }
    }

    /** The report for the current state, built now (for the buttons). */
    fun currentReport(): IssueReport = buildReport(_state.value)

    companion object {
        fun buildReport(s: ReportProblemUiState): IssueReport {
            val diag = s.diagnostics
            return IssueReport.build(
                IssueReportInput(
                    description = s.description,
                    steps = s.steps,
                    source = s.source,
                    platform = s.platform,
                    appVersion = diag?.appVersion ?: "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                    device = if (s.includeDiagnostics) diag?.device else null,
                    diagnostics = if (s.includeDiagnostics) diag?.toText() else null,
                    crash = if (s.includeCrash) s.crash else null,
                    problems = if (s.includeProblems) s.problems else emptyList(),
                    logTail = if (s.includeDiagnostics) s.logTail.ifBlank { null } else null,
                    safeMode = diag?.safeMode == true,
                )
            )
        }
    }
}
