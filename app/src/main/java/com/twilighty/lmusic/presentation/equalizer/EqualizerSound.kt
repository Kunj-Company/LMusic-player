package com.twilighty.lmusic.presentation.equalizer

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.twilighty.lmusic.R
import com.twilighty.lmusic.data.dsp.EqLimits
import com.twilighty.lmusic.data.dsp.EqProfile
import kotlin.math.abs

/**
 * Preamp, stereo width, balance and mono. With [collapsible] (SIMPLE mode) it starts folded behind
 * "More options", so beginners see a calm screen.
 */
@Composable
internal fun SoundSection(
    profile: EqProfile,
    effectivePreampDb: Float,
    collapsible: Boolean,
    onUpdate: ((EqProfile) -> EqProfile) -> Unit,
    onCommit: () -> Unit,
    onEdit: ((EqProfile) -> EqProfile) -> Unit,
    modifier: Modifier = Modifier,
) {
    var expanded by rememberSaveable { mutableStateOf(false) }

    EqCard(modifier = modifier, contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)) {
        if (collapsible) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .clickable(
                        onClickLabel = stringResource(
                            if (expanded) R.string.equalizer_more_options_hide else R.string.equalizer_more_options_show,
                        ),
                        role = Role.Button,
                        onClick = { expanded = !expanded },
                    )
                    .heightIn(min = 56.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    EqSectionTitle(stringResource(R.string.equalizer_more_options))
                    Text(
                        text = stringResource(R.string.equalizer_more_options_summary),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Icon(
                    imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            EqSectionTitle(
                text = stringResource(R.string.equalizer_sound_title),
                modifier = Modifier.padding(vertical = 8.dp),
            )
        }

        AnimatedVisibility(visible = !collapsible || expanded) {
            SoundControls(
                profile = profile,
                effectivePreampDb = effectivePreampDb,
                onUpdate = onUpdate,
                onCommit = onCommit,
                onEdit = onEdit,
            )
        }
    }
}

@Composable
private fun SoundControls(
    profile: EqProfile,
    effectivePreampDb: Float,
    onUpdate: ((EqProfile) -> EqProfile) -> Unit,
    onCommit: () -> Unit,
    onEdit: ((EqProfile) -> EqProfile) -> Unit,
) {
    Column(modifier = Modifier.padding(bottom = 8.dp)) {
        EqSwitchRow(
            title = stringResource(R.string.equalizer_preamp_auto),
            subtitle = if (profile.autoPreamp) {
                stringResource(R.string.equalizer_preamp_auto_applied, formatDb(effectivePreampDb))
            } else {
                stringResource(R.string.equalizer_preamp_auto_off)
            },
            checked = profile.autoPreamp,
            onCheckedChange = { auto ->
                onEdit { current ->
                    if (auto) {
                        current.copy(autoPreamp = true)
                    } else {
                        // Start the manual slider where auto left it, so the volume does not jump.
                        val start = snapTo(effectivePreampDb, 0.5f)
                            .coerceIn(EqLimits.MIN_PREAMP_DB, EqLimits.MAX_PREAMP_DB)
                        current.copy(autoPreamp = false, preampDb = start)
                    }
                }
            },
        )
        if (!profile.autoPreamp) {
            EqSliderRow(
                label = stringResource(R.string.equalizer_preamp),
                valueText = formatDb(profile.preampDb),
                value = profile.preampDb,
                valueRange = EqLimits.MIN_PREAMP_DB..EqLimits.MAX_PREAMP_DB,
                onValueChange = { preamp -> onUpdate { it.copy(preampDb = preamp) } },
                onValueChangeFinished = onCommit,
                detent = 0f,
                step = 0.5f,
                spokenValue = spokenDb(profile.preampDb),
            )
            if (profile.preampDb > 0f) {
                Text(
                    text = stringResource(R.string.equalizer_preamp_limiter_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 8.dp),
                )
            }
        }

        EqSliderRow(
            label = stringResource(R.string.equalizer_stereo_width),
            valueText = formatPercent(profile.stereoWidth),
            value = profile.stereoWidth,
            valueRange = 0f..2f,
            onValueChange = { width -> onUpdate { it.copy(stereoWidth = width) } },
            onValueChangeFinished = onCommit,
            // Mono already folds both channels together, so width has nothing to work on.
            enabled = !profile.mono,
            detent = 1f,
            step = 0.05f,
        )

        val balanceText = balanceLabel(profile.balance)
        EqSliderRow(
            label = stringResource(R.string.equalizer_balance),
            valueText = balanceText,
            value = profile.balance,
            valueRange = -1f..1f,
            onValueChange = { balance -> onUpdate { it.copy(balance = balance) } },
            onValueChangeFinished = onCommit,
            detent = 0f,
            step = 0.05f,
        )

        EqSwitchRow(
            title = stringResource(R.string.equalizer_mono),
            subtitle = stringResource(R.string.equalizer_mono_summary),
            checked = profile.mono,
            onCheckedChange = { mono -> onEdit { it.copy(mono = mono) } },
        )
    }
}

/** "Centre", "Left 30%", "Right 30%". */
@Composable
private fun balanceLabel(balance: Float): String = when {
    abs(balance) < 0.025f -> stringResource(R.string.equalizer_balance_centre)
    balance < 0f -> stringResource(R.string.equalizer_balance_left, formatPercent(-balance))
    else -> stringResource(R.string.equalizer_balance_right, formatPercent(balance))
}
