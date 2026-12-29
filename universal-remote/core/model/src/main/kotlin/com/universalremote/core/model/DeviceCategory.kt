package com.universalremote.core.model

/** Kinds of appliance the data model knows about. A category is only offered in the UI when the catalog has codes for it. */
enum class DeviceCategory(val displayName: String) {
    TV("TV"),
    SET_TOP_BOX("Set-top box"),
    STREAMING_BOX("Streaming box"),
    PROJECTOR("Projector"),
    AUDIO("Audio"),
    DISC_PLAYER("Disc player"),
    FAN("Fan"),
    LIGHT("Lights"),
    AIR_CONDITIONER("AC"),
    REFRIGERATOR("Refrigerator"),
    WASHING_MACHINE("Washing machine"),
    OTHER("Other"),
}
