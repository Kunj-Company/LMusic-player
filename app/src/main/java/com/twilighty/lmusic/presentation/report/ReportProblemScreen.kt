package com.twilighty.lmusic.presentation.report

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.twilighty.lmusic.R
import com.twilighty.lmusic.data.crash.ReportPlatform
import com.twilighty.lmusic.data.crash.ReportSource
import com.twilighty.lmusic.presentation.yuyu.Yuyu
import com.twilighty.lmusic.presentation.yuyu.YuyuButton
import com.twilighty.lmusic.presentation.yuyu.YuyuButtonSize
import com.twilighty.lmusic.presentation.yuyu.YuyuButtonStyle
import com.twilighty.lmusic.presentation.yuyu.YuyuCallout
import com.twilighty.lmusic.presentation.yuyu.YuyuCard
import com.twilighty.lmusic.presentation.yuyu.YuyuChip
import com.twilighty.lmusic.presentation.yuyu.YuyuDivider
import com.twilighty.lmusic.presentation.yuyu.YuyuFieldLabel
import com.twilighty.lmusic.presentation.yuyu.YuyuIconButton
import com.twilighty.lmusic.presentation.yuyu.YuyuOverline
import com.twilighty.lmusic.presentation.yuyu.YuyuSettingRow
import com.twilighty.lmusic.presentation.yuyu.YuyuShapes
import com.twilighty.lmusic.presentation.yuyu.YuyuSwitch
import com.twilighty.lmusic.presentation.yuyu.YuyuTextField
import com.twilighty.lmusic.presentation.yuyu.YuyuTopBar
import com.twilighty.lmusic.presentation.yuyu.YuyuType

/**
 * "Report a problem": the person describes the bug, sees exactly what will be sent (redacted),
 * and opens a prefilled GitHub issue (bug.yml), copies or shares the report. Nothing is sent
 * automatically.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReportProblemScreen(
    onBack: () -> Unit,
    bottomInset: Dp = 0.dp,
    viewModel: ReportProblemViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val preview by viewModel.preview.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var showPreview by rememberSaveable { mutableStateOf(false) }
    var showDescriptionError by rememberSaveable { mutableStateOf(false) }

    val sources = listOf(
        ReportSource.LOCAL to R.string.report_source_local,
        ReportSource.YOUTUBE_MUSIC to R.string.report_source_youtube,
        ReportSource.JIOSAAVN to R.string.report_source_jiosaavn,
        ReportSource.NOT_PLAYBACK to R.string.report_source_none,
    )
    val platforms = listOf(
        ReportPlatform.PHONE to R.string.report_platform_phone,
        ReportPlatform.WATCH to R.string.report_platform_watch,
        ReportPlatform.HANDOFF to R.string.report_platform_handoff,
    )

    fun requireDescription(): Boolean {
        val ok = state.description.isNotBlank() || (state.includeCrash && state.crash != null)
        if (!ok) {
            showDescriptionError = true
            Toast.makeText(context, R.string.report_need_description, Toast.LENGTH_SHORT).show()
        }
        return ok
    }

    Box(Modifier.fillMaxSize().background(Yuyu.canvas)) {
        LazyColumn(
            modifier = Modifier.fillMaxSize().statusBarsPadding(),
            // Room for the mini player, which floats over this screen while a song is loaded.
            contentPadding = PaddingValues(bottom = bottomInset + com.twilighty.lmusic.presentation.components.MiniPlayerHeight + 40.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item(key = "top") {
                YuyuTopBar(
                    title = stringResource(R.string.report_title),
                    kicker = stringResource(R.string.report_kicker),
                    titleStyle = YuyuType.h2,
                    navigationIcon = {
                        YuyuIconButton(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.report_back),
                            onClick = onBack,
                        )
                    },
                )
            }

            item(key = "intro") {
                YuyuCallout(
                    boldText = stringResource(R.string.report_intro_bold),
                    text = stringResource(R.string.report_intro),
                    icon = rememberVectorPainter(Icons.Outlined.BugReport),
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            }

            item(key = "form") {
                Column(
                    Modifier.padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    YuyuTextField(
                        value = state.description,
                        onValueChange = {
                            viewModel.setDescription(it)
                            if (it.isNotBlank()) showDescriptionError = false
                        },
                        label = stringResource(R.string.report_what_label),
                        placeholder = stringResource(R.string.report_what_placeholder),
                        singleLine = false,
                        minLines = 3,
                        maxLines = 8,
                        isError = showDescriptionError,
                        helper = if (showDescriptionError) stringResource(R.string.report_need_description) else null,
                    )
                    YuyuTextField(
                        value = state.steps,
                        onValueChange = viewModel::setSteps,
                        label = stringResource(R.string.report_steps_label),
                        placeholder = stringResource(R.string.report_steps_placeholder),
                        optional = true,
                        singleLine = false,
                        minLines = 2,
                        maxLines = 8,
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        YuyuFieldLabel(stringResource(R.string.report_source_label))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            sources.forEach { (source, label) ->
                                YuyuChip(
                                    text = stringResource(label),
                                    selected = state.source == source,
                                    onClick = { viewModel.setSource(if (state.source == source) null else source) },
                                )
                            }
                        }
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        YuyuFieldLabel(stringResource(R.string.report_platform_label))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            platforms.forEach { (platform, label) ->
                                YuyuChip(
                                    text = stringResource(label),
                                    selected = state.platform == platform,
                                    onClick = { viewModel.setPlatform(platform) },
                                )
                            }
                        }
                    }
                }
            }

            item(key = "attach") {
                YuyuCard(
                    modifier = Modifier.padding(horizontal = 16.dp).fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                ) {
                    YuyuSettingRow(
                        title = stringResource(R.string.report_include_diagnostics),
                        subtitle = stringResource(R.string.report_include_diagnostics_desc),
                        trailing = { YuyuSwitch(checked = state.includeDiagnostics, onCheckedChange = viewModel::setIncludeDiagnostics) },
                        onClick = { viewModel.setIncludeDiagnostics(!state.includeDiagnostics) },
                    )
                    state.crash?.let { crash ->
                        YuyuDivider()
                        YuyuSettingRow(
                            title = stringResource(R.string.report_include_crash),
                            subtitle = stringResource(
                                R.string.report_crash_found,
                                listOf(crash.exceptionShortType, crash.time.substringBeforeLast(' ').ifBlank { null })
                                    .filterNotNull().joinToString(" · "),
                            ),
                            trailing = { YuyuSwitch(checked = state.includeCrash, onCheckedChange = viewModel::setIncludeCrash) },
                            onClick = { viewModel.setIncludeCrash(!state.includeCrash) },
                        )
                    }
                    YuyuDivider()
                    val count = state.problems.size
                    YuyuSettingRow(
                        title = stringResource(R.string.report_include_problems),
                        subtitle = if (count == 0) {
                            stringResource(R.string.report_no_problems)
                        } else {
                            pluralStringResource(R.plurals.report_problems_detected, count, count)
                        },
                        trailing = {
                            YuyuSwitch(
                                checked = state.includeProblems && count > 0,
                                onCheckedChange = viewModel::setIncludeProblems,
                                enabled = count > 0,
                            )
                        },
                    )
                    if (count > 0) {
                        Column(
                            Modifier.fillMaxWidth().padding(bottom = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            state.problems.take(5).forEach { problem ->
                                Text(
                                    problem.summaryLine(),
                                    style = YuyuType.caption,
                                    color = Yuyu.textMuted,
                                    maxLines = 2,
                                )
                            }
                            YuyuButton(
                                text = stringResource(R.string.report_clear_problems),
                                onClick = viewModel::clearProblems,
                                style = YuyuButtonStyle.DangerQuiet,
                                size = YuyuButtonSize.Small,
                            )
                        }
                    }
                }
            }

            item(key = "preview") {
                Column(
                    Modifier.padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    YuyuButton(
                        text = stringResource(if (showPreview) R.string.report_preview_hide else R.string.report_preview_show),
                        onClick = { showPreview = !showPreview },
                        style = YuyuButtonStyle.Quiet,
                        size = YuyuButtonSize.Small,
                    )
                    if (showPreview) {
                        Text(stringResource(R.string.report_preview_note), style = YuyuType.caption, color = Yuyu.textMuted)
                        val report = preview
                        if (report == null) {
                            Text(stringResource(R.string.report_preview_loading), style = YuyuType.caption, color = Yuyu.textMuted)
                        } else {
                            if (report.trimmed) {
                                YuyuCallout(
                                    boldText = stringResource(R.string.report_preview_trimmed_bold),
                                    text = stringResource(R.string.report_preview_trimmed),
                                )
                            }
                            YuyuOverline(report.title)
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 420.dp)
                                    .background(Yuyu.subtle, YuyuShapes.md)
                                    .border(1.dp, Yuyu.border, YuyuShapes.md)
                                    .verticalScroll(rememberScrollState())
                                    .horizontalScroll(rememberScrollState())
                                    .padding(12.dp)
                            ) {
                                Text(
                                    report.fullText,
                                    style = YuyuType.caption.copy(fontFamily = FontFamily.Monospace, fontSize = 11.sp, lineHeight = 15.sp),
                                    color = Yuyu.text,
                                )
                            }
                        }
                    }
                }
            }

            item(key = "actions") {
                Column(
                    Modifier.padding(horizontal = 16.dp).fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Spacer(Modifier.height(4.dp))
                    YuyuButton(
                        text = stringResource(R.string.report_open_github),
                        onClick = {
                            if (requireDescription()) openGitHubIssue(context, viewModel.currentReport())
                        },
                        modifier = Modifier.fillMaxWidth(),
                        size = YuyuButtonSize.Large,
                        enabled = !state.loading,
                        icon = rememberVectorPainter(Icons.Outlined.BugReport),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        YuyuButton(
                            text = stringResource(R.string.report_copy),
                            onClick = { copyReport(context, viewModel.currentReport()) },
                            modifier = Modifier.weight(1f),
                            style = YuyuButtonStyle.Secondary,
                            enabled = !state.loading,
                            icon = rememberVectorPainter(Icons.Outlined.ContentCopy),
                        )
                        YuyuButton(
                            text = stringResource(R.string.report_share),
                            onClick = { shareReport(context, viewModel.currentReport()) },
                            modifier = Modifier.weight(1f),
                            style = YuyuButtonStyle.Secondary,
                            enabled = !state.loading,
                            icon = rememberVectorPainter(Icons.Outlined.Share),
                        )
                    }
                }
            }
        }
    }
}
