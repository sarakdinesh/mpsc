package com.universalremote.protocols.androidtv

import java.io.IOException

sealed class TvException(message: String, cause: Throwable? = null) : IOException(message, cause) {
    class Unreachable(cause: Throwable? = null) :
        TvException("The TV doesn't answer. Check that it's on and on the same Wi-Fi as this phone.", cause)

    class NotPaired(cause: Throwable? = null) : TvException("The TV no longer accepts this phone. Pair it again.", cause)

    /** Another device answers at the TV's address, or the TV was reset. */
    class IdentityChanged : TvException("This isn't the TV that was paired, or it was reset. Pair it again.")

    class WrongCode : TvException("That code doesn't match the one on the TV.")

    class PairingFailed(cause: Throwable? = null) : TvException("The TV ended the pairing. Start again for a new code.", cause)
}
