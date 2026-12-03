package com.twilighty.lmusic.presentation.components

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.stringResource
import com.twilighty.lmusic.R
import com.twilighty.lmusic.presentation.jellyfin.auth.JellyfinLoginActivity
import com.twilighty.lmusic.presentation.navidrome.auth.NavidromeLoginActivity
import com.twilighty.lmusic.presentation.netease.auth.NeteaseLoginActivity
import com.twilighty.lmusic.presentation.qqmusic.auth.QqMusicLoginActivity
import com.twilighty.lmusic.presentation.telegram.auth.TelegramLoginActivity
import com.twilighty.lmusic.ui.theme.GoogleSansRounded
import kotlinx.coroutines.launch

/**
 * Bottom sheet that lets the user choose between streaming providers.
 * Uses a segmented Material 3 Expressive list that matches the other bottom sheets.
 * Order: the built-in services first, then Telegram, then accounts that need a
 * server or sign-in.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StreamingProviderSheet(
    onDismissRequest: () -> Unit,
    isNeteaseLoggedIn: Boolean = false,
    onNavigateToNeteaseDashboard: () -> Unit = {},
    isQqMusicLoggedIn: Boolean = false,
    onNavigateToQqMusicDashboard: () -> Unit = {},
    isNavidromeLoggedIn: Boolean = false,
    onNavigateToNavidromeDashboard: () -> Unit = {},
    isJellyfinLoggedIn: Boolean = false,
    onNavigateToJellyfinDashboard: () -> Unit = {},
    isYouTubeMusicLoggedIn: Boolean = false,
    onNavigateToYouTubeMusicDashboard: () -> Unit = {},
    isJioSaavnLoggedIn: Boolean = false,
    onNavigateToJioSaavnDashboard: () -> Unit = {},
    sheetState: SheetState = rememberModalBottomSheetState(
        skipPartiallyExpanded = true
    )
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    // Not Compose state: flipping it must not recompose the sheet as it starts to slide away.
    val isClosing = remember { booleanArrayOf(false) }
    // A row's destination opens only after the sheet has slid away. Removing the sheet in the same
    // frame as the navigation (or an Activity start) cut its exit animation short and made the
    // destination's first, heaviest frames compete with it.
    val closeThen: (() -> Unit) -> Unit = { action ->
        if (!isClosing[0]) {
            isClosing[0] = true
            scope.launch { sheetState.hide() }.invokeOnCompletion {
                isClosing[0] = false
                if (!sheetState.isVisible) {
                    onDismissRequest()
                    action()
                }
            }
        }
    }

    com.twilighty.lmusic.presentation.haptics.HapticBottomSheetEffect(sheetState)
    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        sheetState = sheetState,
        shape = SheetShape,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        dragHandle = { BottomSheetDefaults.DragHandle() }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                // The list is taller than the sheet on small screens: scroll, don't squash the last row.
                // Only then: a scroll container with nothing to scroll made swiping the sheet away hitch
                // on release (see verticalScrollIfOverflowing).
                .verticalScrollIfOverflowing()
                .padding(horizontal = 24.dp)
                .padding(bottom = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = stringResource(R.string.presentation_batch_g_music_sources_title),
                style = MaterialTheme.typography.headlineSmall,
                fontFamily = GoogleSansRounded,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )

            Spacer(Modifier.height(6.dp))

            Text(
                text = stringResource(R.string.presentation_batch_g_music_sources_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                fontFamily = GoogleSansRounded,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )

            Spacer(Modifier.height(18.dp))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                ProviderRow(
                    iconPainter = painterResource(R.drawable.ic_music_placeholder),
                    iconTint = Color(0xFFFF0033),
                    title = "YouTube Music",
                    subtitle = if (isYouTubeMusicLoggedIn) "Connected" else "Feed, library, and downloads",
                    shape = FirstRowShape,
                    isConnected = isYouTubeMusicLoggedIn,
                    onClick = {
                        // Search, play and download work signed out; sign-in lives on the Library tab.
                        closeThen { onNavigateToYouTubeMusicDashboard() }
                    }
                )

                ProviderRow(
                    iconPainter = painterResource(R.drawable.ic_music_placeholder),
                    iconTint = Color(0xFF2BC5B4),
                    title = "JioSaavn",
                    subtitle = if (isJioSaavnLoggedIn) "Connected" else "Feed, library, and downloads",
                    shape = MiddleRowShape,
                    isConnected = isJioSaavnLoggedIn,
                    onClick = {
                        // Search, play and download work signed out; sign-in lives on the Library tab.
                        closeThen { onNavigateToJioSaavnDashboard() }
                    }
                )

                ProviderRow(
                    iconPainter = painterResource(R.drawable.telegram),
                    iconTint = Color(0xFF2AABEE),
                    title = "Telegram",
                    subtitle = "Stream from channels & chats",
                    shape = MiddleRowShape,
                    onClick = {
                        closeThen {
                            context.startActivity(Intent(context, TelegramLoginActivity::class.java))
                        }
                    }
                )

                ProviderRow(
                    iconPainter = painterResource(R.drawable.ic_navidrome_md3),
                    iconTint = Color(0xFFE8A54B),
                    title = "Subsonic",
                    subtitle = if (isNavidromeLoggedIn) "Connected · Navidrome/Airsonic" else "Connect Navidrome & others",
                    shape = MiddleRowShape,
                    isConnected = isNavidromeLoggedIn,
                    onClick = {
                        closeThen {
                            if (isNavidromeLoggedIn) {
                                onNavigateToNavidromeDashboard()
                            } else {
                                context.startActivity(Intent(context, NavidromeLoginActivity::class.java))
                            }
                        }
                    }
                )

                ProviderRow(
                    iconPainter = painterResource(R.drawable.ic_jellyfin),
                    iconTint = Color(0xFF00A4DC),
                    title = "Jellyfin",
                    subtitle = if (isJellyfinLoggedIn) "Connected" else "Connect your Jellyfin server",
                    shape = MiddleRowShape,
                    isConnected = isJellyfinLoggedIn,
                    onClick = {
                        closeThen {
                            if (isJellyfinLoggedIn) {
                                onNavigateToJellyfinDashboard()
                            } else {
                                context.startActivity(Intent(context, JellyfinLoginActivity::class.java))
                            }
                        }
                    }
                )

                ProviderRow(
                    iconPainter = painterResource(R.drawable.netease_cloud_music_logo_icon_206716__1_),
                    iconTint = Color(0xFFE85959),
                    title = "Netease Cloud Music",
                    subtitle = if (isNeteaseLoggedIn) "Connected" else "Sign in to stream",
                    shape = MiddleRowShape,
                    isConnected = isNeteaseLoggedIn,
                    onClick = {
                        closeThen {
                            if (isNeteaseLoggedIn) {
                                onNavigateToNeteaseDashboard()
                            } else {
                                context.startActivity(Intent(context, NeteaseLoginActivity::class.java))
                            }
                        }
                    }
                )

                ProviderRow(
                    iconPainter = painterResource(R.drawable.qq_music),
                    iconTint = Color(0xFF31C27C),
                    title = "QQ Music",
                    subtitle = if (isQqMusicLoggedIn) "Connected" else "Sign in to stream",
                    shape = LastRowShape,
                    isConnected = isQqMusicLoggedIn,
                    onClick = {
                        closeThen {
                            if (isQqMusicLoggedIn) {
                                onNavigateToQqMusicDashboard()
                            } else {
                                context.startActivity(Intent(context, QqMusicLoginActivity::class.java))
                            }
                        }
                    }
                )
            }
        }
    }
}

@Composable
private fun ProviderRow(
    iconPainter: Painter,
    iconTint: Color,
    title: String,
    subtitle: String,
    shape: RoundedCornerShape,
    isConnected: Boolean = false,
    onClick: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val containerColor = if (isConnected) colors.surfaceContainerHighest else colors.surfaceContainerHigh
    val subtitleColor = if (isConnected) colors.primary else colors.onSurfaceVariant
    val arrowContainerColor = if (isConnected) colors.primaryContainer else colors.surfaceBright
    val arrowTint = if (isConnected) colors.onPrimaryContainer else colors.onSurfaceVariant.copy(alpha = 0.72f)

    // The clickable Surface clips its ripple to [shape] itself; no extra clip modifier is needed.
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = shape,
        color = containerColor
    ) {
        ListItem(
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            headlineContent = {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge,
                    fontFamily = GoogleSansRounded,
                    fontWeight = FontWeight.Medium,
                    color = colors.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            },
            supportingContent = {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = GoogleSansRounded,
                    color = subtitleColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            },
            leadingContent = {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .background(iconTint.copy(alpha = 0.14f), IconTileShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        painter = iconPainter,
                        contentDescription = null,
                        modifier = Modifier.size(22.dp),
                        tint = iconTint
                    )
                }
            },
            trailingContent = {
                Box(
                    modifier = Modifier
                        .background(arrowContainerColor, CircleShape)
                        .padding(6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = null,
                        modifier = Modifier.size(26.dp),
                        tint = arrowTint
                    )
                }
            }
        )
    }
}

// One segmented group: 20 dp outer corners, 8 dp between rows. The shapes are on the rows themselves, so
// the group needs no wrapping Surface and no second clip.
private val FirstRowShape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomStart = 8.dp, bottomEnd = 8.dp)
private val MiddleRowShape = RoundedCornerShape(8.dp)
private val LastRowShape = RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp, bottomStart = 20.dp, bottomEnd = 20.dp)
private val SheetShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
private val IconTileShape = RoundedCornerShape(14.dp)
