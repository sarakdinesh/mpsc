package com.universalremote.core.model

/** How commands reach a device. Only types with a working implementation are listed. */
enum class ConnectionType(val displayName: String) {
    /** The phone's own IR blaster. */
    BUILT_IN_IR("Phone IR blaster"),

    /** An IR transmitter on the local network running Tasmota firmware. */
    TASMOTA_IR_BRIDGE("Wi-Fi IR bridge"),

    /** An Android TV or Google TV, controlled directly over the local network. */
    ANDROID_TV("Wi-Fi"),
}
