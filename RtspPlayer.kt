package com.godeye.jarvis.ui.camera

import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.rtsp.RtspMediaSource
import androidx.media3.ui.PlayerView
import com.godeye.jarvis.ui.theme.*

/**
 * Media3 ExoPlayer + RTSP canlı kamera oynatıcı.
 * Yerel ağ (LAN) RTSP URL'lerini destekler.
 */
@Composable
fun RtspLivePlayer(
    rtspUrl: String,
    cameraName: String,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var isBuffering by remember { mutableStateOf(true) }

    val exoPlayer = remember {
        ExoPlayer.Builder(context).build().apply {
            val mediaItem = MediaItem.fromUri(rtspUrl)
            val mediaSource = RtspMediaSource.Factory()
                .setForceUseRtpTcp(true) // birçok IP kamera için daha güvenilir
                .createMediaSource(mediaItem)
            setMediaSource(mediaSource)
            prepare()
            playWhenReady = true
            addListener(object : Player.Listener {
                override fun onPlaybackStateChanged(playbackState: Int) {
                    isBuffering = playbackState == Player.STATE_BUFFERING ||
                        playbackState == Player.STATE_IDLE
                }
                override fun onPlayerError(error: PlaybackException) {
                    errorMsg = "Oynatma hatası: ${error.message ?: error.errorCodeName}"
                    isBuffering = false
                }
            })
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            exoPlayer.stop()
            exoPlayer.release()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(VoidBlack)
    ) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    player = exoPlayer
                    useController = true
                    layoutParams = FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                }
            },
            modifier = Modifier.fillMaxSize()
        )

        // Üst bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(DeepNavy.copy(alpha = 0.85f))
                .padding(8.dp)
                .align(Alignment.TopCenter),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onClose) {
                Icon(Icons.Default.ArrowBack, contentDescription = "Geri", tint = NeonCyan)
            }
            Text(
                text = cameraName,
                color = BrightText,
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = onClose) {
                Icon(Icons.Default.Close, contentDescription = "Kapat", tint = AlertRed)
            }
        }

        if (isBuffering && errorMsg == null) {
            CircularProgressIndicator(
                color = NeonCyan,
                modifier = Modifier.align(Alignment.Center)
            )
        }

        errorMsg?.let { msg ->
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(msg, color = AlertRed)
                Spacer(Modifier.height(12.dp))
                Text(
                    "RTSP URL'yi ve yerel ağ bağlantısını kontrol edin.\nÖrnek: rtsp://192.168.1.10:554/stream1",
                    color = SubtleText
                )
                Spacer(Modifier.height(12.dp))
                Button(onClick = {
                    errorMsg = null
                    isBuffering = true
                    exoPlayer.prepare()
                    exoPlayer.playWhenReady = true
                }) {
                    Text("Tekrar Dene")
                }
            }
        }
    }
}
