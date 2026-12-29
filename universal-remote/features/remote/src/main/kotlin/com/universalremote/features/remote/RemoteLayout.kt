package com.universalremote.features.remote

import com.universalremote.core.database.user.RemoteButton
import com.universalremote.core.model.KeyGroup
import com.universalremote.core.model.RemoteKey

/**
 * Sorts a profile's buttons into the parts of the remote. Every button appears somewhere and nothing is invented: a
 * control exists here only if the profile has a code for it.
 */
class RemoteLayout(buttons: List<RemoteButton>) {
    private val byKey = buttons.filter { it.key != null }.associateBy { it.key!! }
    private val placed = mutableSetOf<Long>()

    val favorites: List<RemoteButton> = buttons.filter { it.favorite }

    /** Power, source and mute sit at the top of every remote. */
    val top: List<RemoteButton> = take(RemoteKey.POWER, RemoteKey.POWER_ON, RemoteKey.POWER_OFF, RemoteKey.INPUT, RemoteKey.MUTE)

    /** Null when the remote has no arrow keys. A lone OK key then ends up in [more]. */
    val dpad: DPad? = if (arrows.any { it in byKey }) {
        DPad(one(RemoteKey.UP), one(RemoteKey.DOWN), one(RemoteKey.LEFT), one(RemoteKey.RIGHT), one(RemoteKey.OK))
    } else {
        null
    }

    val volume: Rocker? = rocker("Volume", RemoteKey.VOLUME_UP, RemoteKey.VOLUME_DOWN)
    val channel: Rocker? = rocker("Channel", RemoteKey.CHANNEL_UP, RemoteKey.CHANNEL_DOWN)
    val fanSpeed: Rocker? = rocker("Speed", RemoteKey.FAN_SPEED_UP, RemoteKey.FAN_SPEED_DOWN)
    val brightness: Rocker? = rocker("Brightness", RemoteKey.BRIGHTNESS_UP, RemoteKey.BRIGHTNESS_DOWN)

    /** The keys people reach for right after the D-pad. */
    val menu: List<RemoteButton> = take(
        RemoteKey.BACK, RemoteKey.HOME, RemoteKey.MENU, RemoteKey.EXIT, RemoteKey.SETTINGS, RemoteKey.OPTIONS,
        RemoteKey.GUIDE, RemoteKey.INFO, RemoteKey.SEARCH,
    )

    /** Digits in dial-pad order; empty when there are none. */
    val numbers: List<RemoteButton> = take(*(RemoteKey.DIGITS.drop(1) + RemoteKey.DASH + RemoteKey.NUM_0).toTypedArray())

    val media: List<RemoteButton> = group(KeyGroup.MEDIA)
    val apps: List<RemoteButton> = group(KeyGroup.APP)
    val colors: List<RemoteButton> = group(KeyGroup.COLOR)
    val fan: List<RemoteButton> = group(KeyGroup.FAN)
    val light: List<RemoteButton> = group(KeyGroup.LIGHT)
    val inputs: List<RemoteButton> = group(KeyGroup.INPUT)
    val pictureAndSound: List<RemoteButton> = group(KeyGroup.PICTURE_SOUND)
    val channelExtras: List<RemoteButton> = group(KeyGroup.CHANNEL)

    /** Everything without a dedicated place, under the name it has on the original remote. */
    val more: List<RemoteButton> = buttons.filter { it.id !in placed }

    data class Rocker(val name: String, val up: RemoteButton?, val down: RemoteButton?)

    data class DPad(
        val up: RemoteButton?,
        val down: RemoteButton?,
        val left: RemoteButton?,
        val right: RemoteButton?,
        val ok: RemoteButton?,
    )

    private fun one(key: RemoteKey): RemoteButton? = byKey[key]?.also { placed += it.id }

    private fun take(vararg keys: RemoteKey): List<RemoteButton> = keys.mapNotNull { one(it) }

    private fun group(group: KeyGroup): List<RemoteButton> =
        RemoteKey.entries.filter { it.group == group && byKey[it]?.id !in placed }.mapNotNull { one(it) }

    private fun rocker(name: String, up: RemoteKey, down: RemoteKey): Rocker? =
        if (up in byKey || down in byKey) Rocker(name, one(up), one(down)) else null

    private companion object {
        val arrows = listOf(RemoteKey.UP, RemoteKey.DOWN, RemoteKey.LEFT, RemoteKey.RIGHT)
    }
}
