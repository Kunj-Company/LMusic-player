package com.twilighty.lmusic.presentation.ytmusic.dashboard

import android.content.Intent
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.hilt.navigation.compose.hiltViewModel
import com.twilighty.lmusic.data.ytmusic.YouTubeMusicUris
import com.twilighty.lmusic.presentation.streaming.StreamingDashboardScreen
import com.twilighty.lmusic.presentation.viewmodel.PlayerViewModel
import com.twilighty.lmusic.presentation.ytmusic.auth.YouTubeMusicLoginActivity

@Composable
fun YouTubeMusicDashboardScreen(
    onBack: () -> Unit,
    playerViewModel: PlayerViewModel,
    onOpenSettings: (() -> Unit)? = null,
    onNavigate: ((String) -> Unit)? = null,
    viewModel: YouTubeMusicDashboardViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    StreamingDashboardScreen(
        viewModel = viewModel,
        playerViewModel = playerViewModel,
        toSong = YouTubeMusicUris::toSong,
        searchLabel = "Search or paste a YouTube link",
        signInBody = "Open your library and playlists. Feed, search, play, and download work without an account.",
        onSignIn = { context.startActivity(Intent(context, YouTubeMusicLoginActivity::class.java)) },
        onBack = onBack,
        brandColor = Color(0xFFFF0033),
        brandIcon = Icons.Rounded.PlayArrow,
        onOpenSettings = onOpenSettings,
        onNavigate = onNavigate,
    )
}
