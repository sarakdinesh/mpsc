package com.universalremote.core.model

enum class KeyGroup { POWER, VOLUME, CHANNEL, NUMBER, NAVIGATION, MENU, MEDIA, COLOR, PICTURE_SOUND, INPUT, APP, FAN, LIGHT }

/**
 * Buttons with a well-known meaning, shared by all protocols. Anything a dataset contains that has no entry here is
 * still kept and shown under its original label, so no code is lost.
 */
enum class RemoteKey(val label: String, val group: KeyGroup, val repeats: Boolean = false) {
    POWER("Power", KeyGroup.POWER),
    POWER_ON("Power on", KeyGroup.POWER),
    POWER_OFF("Power off", KeyGroup.POWER),

    VOLUME_UP("Vol +", KeyGroup.VOLUME, repeats = true),
    VOLUME_DOWN("Vol −", KeyGroup.VOLUME, repeats = true),
    MUTE("Mute", KeyGroup.VOLUME),

    CHANNEL_UP("CH +", KeyGroup.CHANNEL, repeats = true),
    CHANNEL_DOWN("CH −", KeyGroup.CHANNEL, repeats = true),
    LAST_CHANNEL("Last channel", KeyGroup.CHANNEL),
    CHANNEL_LIST("Channel list", KeyGroup.CHANNEL),
    FAVORITES("Favorites", KeyGroup.CHANNEL),

    NUM_0("0", KeyGroup.NUMBER),
    NUM_1("1", KeyGroup.NUMBER),
    NUM_2("2", KeyGroup.NUMBER),
    NUM_3("3", KeyGroup.NUMBER),
    NUM_4("4", KeyGroup.NUMBER),
    NUM_5("5", KeyGroup.NUMBER),
    NUM_6("6", KeyGroup.NUMBER),
    NUM_7("7", KeyGroup.NUMBER),
    NUM_8("8", KeyGroup.NUMBER),
    NUM_9("9", KeyGroup.NUMBER),
    DASH("-/--", KeyGroup.NUMBER),

    UP("Up", KeyGroup.NAVIGATION, repeats = true),
    DOWN("Down", KeyGroup.NAVIGATION, repeats = true),
    LEFT("Left", KeyGroup.NAVIGATION, repeats = true),
    RIGHT("Right", KeyGroup.NAVIGATION, repeats = true),
    OK("OK", KeyGroup.NAVIGATION),

    HOME("Home", KeyGroup.MENU),
    BACK("Back", KeyGroup.MENU),
    EXIT("Exit", KeyGroup.MENU),
    MENU("Menu", KeyGroup.MENU),
    SETTINGS("Settings", KeyGroup.MENU),
    OPTIONS("Options", KeyGroup.MENU),
    GUIDE("Guide", KeyGroup.MENU),
    INFO("Info", KeyGroup.MENU),
    SEARCH("Search", KeyGroup.MENU),

    PLAY("Play", KeyGroup.MEDIA),
    PAUSE("Pause", KeyGroup.MEDIA),
    PLAY_PAUSE("Play/Pause", KeyGroup.MEDIA),
    STOP("Stop", KeyGroup.MEDIA),
    REWIND("Rewind", KeyGroup.MEDIA, repeats = true),
    FAST_FORWARD("Forward", KeyGroup.MEDIA, repeats = true),
    PREVIOUS("Previous", KeyGroup.MEDIA),
    NEXT("Next", KeyGroup.MEDIA),
    RECORD("Record", KeyGroup.MEDIA),
    EJECT("Eject", KeyGroup.MEDIA),

    RED("Red", KeyGroup.COLOR),
    GREEN("Green", KeyGroup.COLOR),
    YELLOW("Yellow", KeyGroup.COLOR),
    BLUE("Blue", KeyGroup.COLOR),

    SUBTITLE("Subtitle", KeyGroup.PICTURE_SOUND),
    AUDIO("Audio", KeyGroup.PICTURE_SOUND),
    ASPECT_RATIO("Aspect", KeyGroup.PICTURE_SOUND),
    PICTURE_MODE("Picture mode", KeyGroup.PICTURE_SOUND),
    SOUND_MODE("Sound mode", KeyGroup.PICTURE_SOUND),
    TELETEXT("Teletext", KeyGroup.PICTURE_SOUND),
    SLEEP("Sleep", KeyGroup.PICTURE_SOUND),
    BASS_UP("Bass +", KeyGroup.PICTURE_SOUND, repeats = true),
    BASS_DOWN("Bass −", KeyGroup.PICTURE_SOUND, repeats = true),
    TREBLE_UP("Treble +", KeyGroup.PICTURE_SOUND, repeats = true),
    TREBLE_DOWN("Treble −", KeyGroup.PICTURE_SOUND, repeats = true),

    INPUT("Source", KeyGroup.INPUT),
    INPUT_TV("TV", KeyGroup.INPUT),
    HDMI_1("HDMI 1", KeyGroup.INPUT),
    HDMI_2("HDMI 2", KeyGroup.INPUT),
    HDMI_3("HDMI 3", KeyGroup.INPUT),
    HDMI_4("HDMI 4", KeyGroup.INPUT),
    USB("USB", KeyGroup.INPUT),
    BLUETOOTH("Bluetooth", KeyGroup.INPUT),

    NETFLIX("Netflix", KeyGroup.APP),
    PRIME_VIDEO("Prime Video", KeyGroup.APP),
    YOUTUBE("YouTube", KeyGroup.APP),
    HOTSTAR("Hotstar", KeyGroup.APP),
    DISNEY_PLUS("Disney+", KeyGroup.APP),
    APPS("Apps", KeyGroup.APP),

    FAN_SPEED_1("Speed 1", KeyGroup.FAN),
    FAN_SPEED_2("Speed 2", KeyGroup.FAN),
    FAN_SPEED_3("Speed 3", KeyGroup.FAN),
    FAN_SPEED_4("Speed 4", KeyGroup.FAN),
    FAN_SPEED_5("Speed 5", KeyGroup.FAN),
    FAN_SPEED_6("Speed 6", KeyGroup.FAN),
    FAN_SPEED("Speed", KeyGroup.FAN),
    FAN_SPEED_UP("Speed +", KeyGroup.FAN),
    FAN_SPEED_DOWN("Speed −", KeyGroup.FAN),
    SWING("Swing", KeyGroup.FAN),
    TIMER("Timer", KeyGroup.FAN),
    FAN_MODE("Mode", KeyGroup.FAN),
    FAN_BREEZE("Breeze", KeyGroup.FAN),
    FAN_REVERSE("Reverse", KeyGroup.FAN),
    FAN_LIGHT("Light", KeyGroup.FAN),

    BRIGHTNESS_UP("Brighter", KeyGroup.LIGHT, repeats = true),
    BRIGHTNESS_DOWN("Dimmer", KeyGroup.LIGHT, repeats = true),
    WARMER("Warmer", KeyGroup.LIGHT, repeats = true),
    COOLER("Cooler", KeyGroup.LIGHT, repeats = true),
    WHITE("White", KeyGroup.LIGHT),
    NIGHT_LIGHT("Night light", KeyGroup.LIGHT),
    ;

    companion object {
        val DIGITS = listOf(NUM_0, NUM_1, NUM_2, NUM_3, NUM_4, NUM_5, NUM_6, NUM_7, NUM_8, NUM_9)

        fun fromName(name: String?): RemoteKey? = entries.firstOrNull { it.name == name }
    }
}
