package com.twilighty.lmusic.presentation.components

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import androidx.annotation.ArrayRes
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MediumExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import com.twilighty.lmusic.R
import com.twilighty.lmusic.presentation.components.subcomps.SineWaveLine
import com.twilighty.lmusic.ui.theme.ExpTitleTypography
import com.twilighty.lmusic.ui.theme.GoogleSansRounded
import racra.compose.smooth_corner_rect_library.AbsoluteSmoothCornerShape

data class ChangelogSection(
    @StringRes val titleRes: Int,
    @ArrayRes val itemsRes: Int
)

data class ChangelogVersion(
    val version: String,
    val date: String,
    val sections: List<ChangelogSection>
)

// Plain data: built once, not on every recomposition of the sheet.
private val changelogVersions: List<ChangelogVersion> = listOf(
    ChangelogVersion(
        version = "1.5.3",
        date = "2026-12-03",
        sections = listOf(
            ChangelogSection(R.string.presentation_batch_g_changelog_sec_highlights, R.array.lmusic_changelog_153_highlights),
            ChangelogSection(R.string.presentation_batch_g_changelog_sec_fixes, R.array.lmusic_changelog_153_fixes)
        )
    ),
    ChangelogVersion(
        version = "1.5.2",
        date = "2026-12-03",
        sections = listOf(
            ChangelogSection(R.string.presentation_batch_g_changelog_sec_highlights, R.array.lmusic_changelog_152_highlights),
            ChangelogSection(R.string.presentation_batch_g_changelog_sec_improvements, R.array.lmusic_changelog_152_improvements)
        )
    ),
    ChangelogVersion(
        version = "1.5.1",
        date = "2026-12-03",
        sections = listOf(
            ChangelogSection(R.string.presentation_batch_g_changelog_sec_highlights, R.array.lmusic_changelog_151_highlights),
            ChangelogSection(R.string.presentation_batch_g_changelog_sec_improvements, R.array.lmusic_changelog_151_improvements)
        )
    ),
    ChangelogVersion(
        version = "1.5.0",
        date = "2026-12-03",
        sections = listOf(
            ChangelogSection(R.string.presentation_batch_g_changelog_sec_highlights, R.array.lmusic_changelog_150_highlights),
            ChangelogSection(R.string.presentation_batch_g_changelog_sec_improvements, R.array.lmusic_changelog_150_improvements)
        )
    ),
    ChangelogVersion(
        version = "1.4.0",
        date = "2026-10-18",
        sections = listOf(
            ChangelogSection(R.string.presentation_batch_g_changelog_sec_highlights, R.array.lmusic_changelog_140_highlights),
            ChangelogSection(R.string.presentation_batch_g_changelog_sec_improvements, R.array.lmusic_changelog_140_improvements)
        )
    ),
    ChangelogVersion(
        version = "1.3.0",
        date = "2026-10-18",
        sections = listOf(
            ChangelogSection(R.string.presentation_batch_g_changelog_sec_highlights, R.array.lmusic_changelog_130_highlights),
            ChangelogSection(R.string.presentation_batch_g_changelog_sec_improvements, R.array.lmusic_changelog_130_improvements)
        )
    ),
    ChangelogVersion(
        version = "1.2.1",
        date = "2026-10-17",
        sections = listOf(
            ChangelogSection(R.string.presentation_batch_g_changelog_sec_highlights, R.array.lmusic_changelog_120_highlights),
            ChangelogSection(R.string.presentation_batch_g_changelog_sec_improvements, R.array.lmusic_changelog_120_improvements)
        )
    ),
    ChangelogVersion(
        version = "1.1.0",
        date = "2026-10-17",
        sections = listOf(
            ChangelogSection(R.string.presentation_batch_g_changelog_sec_highlights, R.array.lmusic_changelog_110_highlights),
            ChangelogSection(R.string.presentation_batch_g_changelog_sec_improvements, R.array.lmusic_changelog_110_improvements)
        )
    ),
    ChangelogVersion(
        version = "1.0.0",
        date = "2026-10-17",
        sections = listOf(
            ChangelogSection(R.string.presentation_batch_g_changelog_sec_highlights, R.array.lmusic_changelog_100_highlights)
        )
    )
)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ChangelogBottomSheet(
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val changelogUrl = "https://github.com/twilighty-abhi/lmusic-player/releases"
    val changelog = changelogVersions

    val fabCornerRadius = 16.dp

    Box(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 0.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = stringResource(R.string.presentation_batch_g_changelog_title),
                fontFamily = GoogleSansRounded,
                style = ExpTitleTypography.displaySmall,
                color = MaterialTheme.colorScheme.onSurface
            )

            Spacer(modifier = Modifier.height(16.dp))

            SineWaveLine(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.CenterHorizontally)
                    .height(32.dp)
                    .padding(horizontal = 8.dp)
                    .padding(bottom = 4.dp),
                animate = true,
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.75f),
                alpha = 0.95f,
                strokeWidth = 4.dp,
                amplitude = 4.dp,
                waves = 7.6f,
                phase = 0f
            )

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 16.dp),
                contentPadding = PaddingValues(bottom = 120.dp)
            ) {
                // One lazy item per version header and per card, not one per version: a whole
                // version (two cards, up to twelve paragraphs) composed and measured in a single
                // frame as it scrolled in. The paddings keep the old spacing: 24 dp between
                // versions, 16 dp under a header, 14 dp between cards.
                changelog.forEachIndexed { versionIndex, version ->
                    item(key = "${version.version}_header", contentType = "version_header") {
                        ChangelogVersionHeader(
                            version = version,
                            modifier = Modifier.padding(top = if (versionIndex == 0) 0.dp else 24.dp)
                        )
                    }
                    version.sections.forEachIndexed { sectionIndex, section ->
                        item(
                            key = "${version.version}_section_$sectionIndex",
                            contentType = "version_section"
                        ) {
                            Box(modifier = Modifier.padding(top = if (sectionIndex == 0) 16.dp else 14.dp)) {
                                ChangelogCategory(section = section)
                            }
                        }
                    }
                }
            }
        }

        MediumExtendedFloatingActionButton(
            onClick = { openUrl(context, changelogUrl) },
            shape = AbsoluteSmoothCornerShape(
                cornerRadiusBR = fabCornerRadius,
                smoothnessAsPercentBR = 60,
                cornerRadiusBL = fabCornerRadius,
                smoothnessAsPercentBL = 60,
                cornerRadiusTR = fabCornerRadius,
                smoothnessAsPercentTR = 60,
                cornerRadiusTL = fabCornerRadius,
                smoothnessAsPercentTL = 60
            ),
            containerColor = MaterialTheme.colorScheme.tertiaryContainer,
            contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
            icon = {
                Icon(
                    painter = painterResource(id = R.drawable.github),
                    contentDescription = null
                )
            },
            text = { Text(text = stringResource(R.string.presentation_batch_g_changelog_view_github)) },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(horizontal = 24.dp, vertical = 24.dp)
        )

        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(30.dp)
                .background(
                    brush = Brush.verticalGradient(
                        listOf(
                            Color.Transparent,
                            MaterialTheme.colorScheme.surfaceContainerLow
                        )
                    )
                )
        ) {

        }
    }
}

@Composable
private fun ChangelogVersionHeader(version: ChangelogVersion, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        VersionBadge(versionNumber = version.version)
        Spacer(modifier = Modifier.weight(1f))
        Text(
            text = version.date,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
fun ChangelogVersionItem(version: ChangelogVersion) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        ChangelogVersionHeader(version = version)

        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            version.sections.forEach { section ->
                ChangelogCategory(section = section)
            }
        }
    }
}

@Composable
fun ChangelogCategory(section: ChangelogSection) {
    // Read and parse the bullets once per section, not on every recomposition: this used to load the
    // string array, compile a Regex and build an AnnotatedString per bullet each time.
    val resources = LocalResources.current
    val linkColor = MaterialTheme.colorScheme.primary
    val items = remember(resources, section.itemsRes, linkColor) {
        resources.getStringArray(section.itemsRes).map { item -> changelogItemText(item, linkColor) }
    }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = RoundedCornerShape(22.dp),
        tonalElevation = 6.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = stringResource(section.titleRes),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary
            )

            items.forEachIndexed { index, item ->
                Row(
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .padding(top = 6.dp)
                            .size(8.dp)
                            .background(MaterialTheme.colorScheme.primary, CircleShape)
                    )
                    Text(
                        text = item,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                if (index != items.lastIndex) {
                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 10.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
                    )
                }
            }
        }
    }
}

/** A run of changelog text: plain, or an `@username` mention that links to GitHub. */
internal data class ChangelogTextPart(val text: String, val mentionUsername: String? = null)

private val changelogMentionRegex = Regex("@(\\w+)")

/** Splits a changelog bullet into plain text and `@username` mentions, in order. */
internal fun splitChangelogMentions(item: String): List<ChangelogTextPart> {
    val parts = ArrayList<ChangelogTextPart>()
    var lastIndex = 0
    changelogMentionRegex.findAll(item).forEach { match ->
        if (match.range.first > lastIndex) {
            parts += ChangelogTextPart(item.substring(lastIndex, match.range.first))
        }
        parts += ChangelogTextPart(match.value, mentionUsername = match.groupValues[1])
        lastIndex = match.range.last + 1
    }
    if (lastIndex < item.length) {
        parts += ChangelogTextPart(item.substring(lastIndex))
    }
    return parts
}

private fun changelogItemText(item: String, linkColor: Color): AnnotatedString = buildAnnotatedString {
    splitChangelogMentions(item).forEach { part ->
        val username = part.mentionUsername
        if (username == null) {
            append(part.text)
        } else {
            withLink(
                LinkAnnotation.Url(
                    url = "https://github.com/$username",
                    styles = TextLinkStyles(
                        style = SpanStyle(color = linkColor)
                    )
                )
            ) {
                append(part.text)
            }
        }
    }
}

@Composable
fun VersionBadge(
    versionNumber: String
) {
    Box(
        modifier = Modifier
            .background(
                color = MaterialTheme.colorScheme.primaryContainer,
                shape = CircleShape
            )
    ) {
        Text(
            modifier = Modifier.padding(vertical = 6.dp, horizontal = 12.dp),
            text = versionNumber,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold
        )
    }
}

private fun openUrl(context: Context, url: String) {
    val uri = try { url.toUri() } catch (_: Throwable) { url.toUri() }
    val intent = Intent(Intent.ACTION_VIEW, uri)
    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    try {
        context.startActivity(intent)
    } catch (_: ActivityNotFoundException) {
    }
}
