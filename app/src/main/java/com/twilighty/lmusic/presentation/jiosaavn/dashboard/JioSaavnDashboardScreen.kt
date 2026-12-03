package com.twilighty.lmusic.presentation.jiosaavn.dashboard

import android.content.Intent
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.hilt.navigation.compose.hiltViewModel
import com.twilighty.lmusic.data.jiosaavn.JioSaavnUris
import com.twilighty.lmusic.presentation.jiosaavn.auth.JioSaavnLoginActivity
import com.twilighty.lmusic.presentation.streaming.StreamingDashboardScreen
import com.twilighty.lmusic.presentation.viewmodel.PlayerViewModel

@Composable
fun JioSaavnDashboardScreen(
    onBack: () -> Unit,
    playerViewModel: PlayerViewModel,
    onOpenSettings: (() -> Unit)? = null,
    onNavigate: ((String) -> Unit)? = null,
    viewModel: JioSaavnDashboardViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    StreamingDashboardScreen(
        viewModel = viewModel,
        playerViewModel = playerViewModel,
        toSong = JioSaavnUris::toSong,
        searchLabel = "Search or paste a JioSaavn link",
        signInBody = "Open your liked songs and playlists. Feed, search, play, and download work without an account; " +
            "a Pro account also gets 320 kbps.",
        onSignIn = { context.startActivity(Intent(context, JioSaavnLoginActivity::class.java)) },
        onBack = onBack,
        brandColor = Color(0xFF2BC5B4),
        brandIcon = Icons.Rounded.MusicNote,
        onOpenSettings = onOpenSettings,
        onNavigate = onNavigate,
    )
}
