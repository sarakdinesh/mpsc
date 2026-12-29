package com.universalremote.core.hardware

import com.universalremote.core.database.user.NetworkTv
import com.universalremote.core.model.CommandError
import com.universalremote.core.model.CommandResult
import com.universalremote.core.model.ControllerState
import com.universalremote.core.model.DeviceCommand
import com.universalremote.core.model.DeviceController
import com.universalremote.protocols.androidtv.AndroidTvConnection
import com.universalremote.protocols.androidtv.TvCommand
import com.universalremote.protocols.androidtv.TvException
import com.universalremote.protocols.androidtv.TvIdentity
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Controls a paired Android TV, reconnecting whenever the connection was lost. */
class AndroidTvController internal constructor(
    private val tv: NetworkTv,
    private val identity: suspend () -> TvIdentity,
    /** Finds the addresses of all Android TVs at home. */
    private val findHosts: suspend () -> List<String>,
    private val onMoved: suspend (String) -> Unit,
    private val open: suspend (String, TvIdentity, String?) -> AndroidTvConnection,
) : DeviceController {
    private val _state = MutableStateFlow(ControllerState.CONNECTING)
    override val state: StateFlow<ControllerState> = _state.asStateFlow()

    // The protocol doesn't acknowledge commands.
    override val confirmsCommands = false

    private val mutex = Mutex()
    private var host = tv.host

    @Volatile
    private var connection: AndroidTvConnection? = null

    override suspend fun connect(): CommandError? = attempt { connected() }

    override suspend fun press(command: DeviceCommand): CommandResult =
        attempt { send(command as TvCommand) }?.let(CommandResult::Failed) ?: CommandResult.Sent

    override suspend fun hold(command: DeviceCommand): CommandResult {
        val first = press(command)
        if (first is CommandResult.Failed) return first
        delay(FIRST_REPEAT_MS)
        while (currentCoroutineContext().isActive) {
            val repeated = press(command)
            if (repeated is CommandResult.Failed) return repeated
            delay(REPEAT_MS)
        }
        return first
    }

    private suspend fun send(command: TvCommand) {
        val existing = connection?.takeIf { it.isOpen }
        try {
            connected().send(command)
        } catch (e: TvException.Unreachable) {
            // An idle connection can turn out to be dead only when it's used, so it gets one fresh attempt.
            if (existing == null) throw e
            connected().send(command)
        }
    }

    private suspend fun connected(): AndroidTvConnection = mutex.withLock {
        connection?.takeIf { it.isOpen }?.let { return@withLock it }
        _state.value = ControllerState.CONNECTING
        val id = identity()
        val opened = try {
            open(host, id, tv.fingerprint)
        } catch (e: TvException) {
            // Another device may have taken over the TV's old address.
            if (e !is TvException.Unreachable && e !is TvException.IdentityChanged) throw e
            findAgain(id) ?: throw e
        }
        connection = opened
        _state.value = ControllerState.READY
        opened
    }

    /** The router may have given the TV a new address. The fingerprint makes sure it's the same TV. */
    private suspend fun findAgain(id: TvIdentity): AndroidTvConnection? {
        for (candidate in findHosts() - host) {
            val found = try {
                open(candidate, id, tv.fingerprint)
            } catch (_: TvException) {
                continue
            }
            host = candidate
            onMoved(candidate)
            return found
        }
        return null
    }

    private suspend fun attempt(block: suspend () -> Unit): CommandError? = try {
        block()
        null
    } catch (e: TvException) {
        _state.value = ControllerState.UNAVAILABLE
        CommandError.Tv(e.message.orEmpty(), needsPairing = e is TvException.NotPaired || e is TvException.IdentityChanged)
    }

    override fun disconnect() {
        connection?.close()
        connection = null
    }

    private companion object {
        const val FIRST_REPEAT_MS = 400L
        const val REPEAT_MS = 120L
    }
}
