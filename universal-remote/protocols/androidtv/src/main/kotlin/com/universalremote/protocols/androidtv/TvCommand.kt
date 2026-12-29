package com.universalremote.protocols.androidtv

import com.universalremote.core.model.DeviceCommand
import com.universalremote.core.model.RemoteKey

sealed interface TvCommand : DeviceCommand {
    /** @param code an Android `KeyEvent` key code */
    data class Key(val code: Int) : TvCommand

    /** Opens the app that handles [link], if it's installed. */
    data class OpenApp(val link: String) : TvCommand
}

/** The buttons offered for every Android TV, with their fixed key codes from Android's `KeyEvent`. */
val ANDROID_TV_KEYS: Map<RemoteKey, TvCommand> = buildMap {
    fun key(key: RemoteKey, code: Int) = put(key, TvCommand.Key(code))

    key(RemoteKey.POWER, 26)
    key(RemoteKey.INPUT, 178)
    key(RemoteKey.MUTE, 164)
    key(RemoteKey.UP, 19)
    key(RemoteKey.DOWN, 20)
    key(RemoteKey.LEFT, 21)
    key(RemoteKey.RIGHT, 22)
    key(RemoteKey.OK, 23)
    key(RemoteKey.BACK, 4)
    key(RemoteKey.HOME, 3)
    key(RemoteKey.MENU, 82)
    key(RemoteKey.SETTINGS, 176)
    key(RemoteKey.GUIDE, 172)
    key(RemoteKey.INFO, 165)
    key(RemoteKey.VOLUME_UP, 24)
    key(RemoteKey.VOLUME_DOWN, 25)
    key(RemoteKey.CHANNEL_UP, 166)
    key(RemoteKey.CHANNEL_DOWN, 167)
    RemoteKey.DIGITS.forEachIndexed { digit, key -> key(key, 7 + digit) }
    key(RemoteKey.PLAY_PAUSE, 85)
    key(RemoteKey.STOP, 86)
    key(RemoteKey.REWIND, 89)
    key(RemoteKey.FAST_FORWARD, 90)
    key(RemoteKey.PREVIOUS, 88)
    key(RemoteKey.NEXT, 87)
    put(RemoteKey.YOUTUBE, TvCommand.OpenApp("https://www.youtube.com"))
    put(RemoteKey.NETFLIX, TvCommand.OpenApp("https://www.netflix.com/title"))
    put(RemoteKey.PRIME_VIDEO, TvCommand.OpenApp("https://app.primevideo.com"))
}
