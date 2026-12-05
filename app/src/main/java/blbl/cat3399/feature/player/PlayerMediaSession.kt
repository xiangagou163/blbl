@file:androidx.annotation.OptIn(markerClass = [androidx.media3.common.util.UnstableApi::class])

package blbl.cat3399.feature.player

import android.content.Context
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession

internal class PlayerMediaSession(
    context: Context,
    player: ExoPlayer,
    private val onSeekToNext: () -> Unit,
    private val onSeekToPrevious: () -> Unit,
) {
    private val mediaSession: MediaSession

    private val forwardingPlayer: Player =
        object : ForwardingPlayer(player) {
            override fun getAvailableCommands(): Player.Commands {
                return Player.Commands.Builder()
                    .addAll(super.getAvailableCommands())
                    .add(Player.COMMAND_SEEK_TO_NEXT)
                    .add(Player.COMMAND_SEEK_TO_PREVIOUS)
                    .build()
            }

            override fun seekToNext() {
                onSeekToNext()
            }

            override fun seekToPrevious() {
                onSeekToPrevious()
            }
        }

    init {
        mediaSession = MediaSession.Builder(context, forwardingPlayer).build()
    }

    fun release() {
        mediaSession.release()
    }
}
