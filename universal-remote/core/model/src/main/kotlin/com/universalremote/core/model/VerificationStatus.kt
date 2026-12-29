package com.universalremote.core.model

/**
 * How much is actually known about a remote profile. Statuses are never inferred or upgraded automatically:
 * bundled profiles start as [UNTESTED], and only an explicit "yes, it worked" from the user yields [USER_VERIFIED].
 */
enum class VerificationStatus(val displayName: String, val explanation: String) {
    UNTESTED("Untested", "Nobody using this app has confirmed these codes yet."),
    PROTOCOL_VERIFIED(
        "Protocol verified",
        "The signal timings were checked against the protocol specification, but not on a real device.",
    ),
    HARDWARE_TESTED("Hardware tested", "The signal was sent from a phone and confirmed with an IR receiver."),
    MODEL_TESTED("Model tested", "Confirmed by the project on this exact model."),
    USER_VERIFIED("Verified by you", "You confirmed that these codes control your device."),
}
