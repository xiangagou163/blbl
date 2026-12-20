@file:androidx.annotation.OptIn(markerClass = [androidx.media3.common.util.UnstableApi::class])

package blbl.cat3399.feature.player

import android.net.Uri
import android.os.SystemClock
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.TransferListener
import blbl.cat3399.core.log.AppLog
import java.io.IOException

internal enum class DebugStreamKind { VIDEO, AUDIO, MAIN }

internal class CdnFailoverState(
    val kind: DebugStreamKind,
    val candidates: List<Uri>,
    val requiredBytesPerSecond: Long = 0L,
) {
    @Volatile
    private var preferredIndex: Int = 0
    private val triedIndices = HashSet<Int>()

    @Synchronized
    fun getPreferredIndex(): Int {
        val last = candidates.lastIndex
        return preferredIndex.coerceIn(0, last.coerceAtLeast(0))
    }

    @Synchronized
    fun prefer(index: Int) {
        val last = candidates.lastIndex
        preferredIndex = index.coerceIn(0, last.coerceAtLeast(0))
    }

    /** Marks the current candidate as slow and advances to the next untried candidate. */
    @Synchronized
    fun advanceOnSlow(): Boolean = advanceToNextUntried()

    /** Marks the current candidate as failed and advances to the next untried candidate. */
    @Synchronized
    fun advanceOnFailure(): Boolean = advanceToNextUntried()

    private fun advanceToNextUntried(): Boolean {
        if (candidates.size <= 1) return false
        val last = candidates.lastIndex
        val current = preferredIndex.coerceIn(0, last)
        triedIndices.add(current)
        for (step in 1 until candidates.size) {
            val idx = (current + step) % candidates.size
            if (idx !in triedIndices) {
                preferredIndex = idx
                return true
            }
        }
        return false
    }
}

internal class CdnFailoverDataSourceFactory(
    private val upstreamFactory: DataSource.Factory,
    private val state: CdnFailoverState,
) : DataSource.Factory {
    override fun createDataSource(): DataSource = CdnFailoverDataSource(upstreamFactory, state)
}

internal class CdnFailoverDataSource(
    private val upstreamFactory: DataSource.Factory,
    private val state: CdnFailoverState,
) : DataSource {
    private var upstream: DataSource? = null
    private val transferListeners = ArrayList<TransferListener>(2)
    private val slowReadMonitor = CdnSlowReadMonitor(requiredBytesPerSecond = state.requiredBytesPerSecond)

    override fun addTransferListener(transferListener: TransferListener) {
        transferListeners.add(transferListener)
        upstream?.addTransferListener(transferListener)
    }

    override fun open(dataSpec: DataSpec): Long {
        closeQuietly()
        slowReadMonitor.reset()
        val candidates = state.candidates
        if (candidates.isEmpty()) throw IOException("No CDN candidates (kind=${state.kind})")

        val start = state.getPreferredIndex()
        var lastException: IOException? = null
        for (attempt in candidates.indices) {
            val idx = (start + attempt) % candidates.size
            val uri = candidates[idx]
            val ds = upstreamFactory.createDataSource()
            transferListeners.forEach { ds.addTransferListener(it) }
            val spec = dataSpec.buildUpon().setUri(uri).build()
            try {
                val openedLength = ds.open(spec)
                upstream = ds
                state.prefer(idx)
                return openedLength
            } catch (e: IOException) {
                runCatching { ds.close() }
                lastException = e
            }
        }
        throw lastException ?: IOException("Failed to open any CDN candidate (kind=${state.kind})")
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        val ds = upstream ?: throw IllegalStateException("read() before open() (kind=${state.kind})")
        val bytesRead =
            try {
                ds.read(buffer, offset, length)
            } catch (e: IOException) {
                if (!Thread.currentThread().isInterrupted && state.advanceOnFailure()) {
                    logSwitch(ds, event = "cdnReadErrorSwitch")
                    closeQuietly()
                }
                throw e
            }
        if (
            bytesRead > 0 &&
            state.requiredBytesPerSecond > 0L &&
            slowReadMonitor.onBytes(bytesRead, SystemClock.elapsedRealtime())
        ) {
            val fromHost = ds.uri?.host.orEmpty()
            if (state.advanceOnSlow()) {
                logSwitch(ds, event = "cdnSlowSwitch")
                closeQuietly()
                throw IOException("CDN too slow (kind=${state.kind}, host=$fromHost)")
            }
        }
        return bytesRead
    }

    override fun getUri(): Uri? = upstream?.uri

    override fun close() {
        closeQuietly()
    }

    private fun closeQuietly() {
        runCatching { upstream?.close() }
        upstream = null
    }

    private fun logSwitch(ds: DataSource, event: String) {
        val fromHost = ds.uri?.host.orEmpty()
        val toHost = state.candidates.getOrNull(state.getPreferredIndex())?.host.orEmpty()
        AppLog.w(
            "Player",
            "$event kind=${state.kind.name.lowercase()} host=$fromHost->$toHost " +
                "requiredBps=${state.requiredBytesPerSecond}",
        )
    }
}
