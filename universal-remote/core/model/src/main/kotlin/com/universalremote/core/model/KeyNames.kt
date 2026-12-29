package com.universalremote.core.model

/**
 * Maps the many spellings found in IR datasets ("Vol_up", "VOL+", "volumeUp", "KEY_VOLUMEUP") to [RemoteKey].
 * Only exact, unambiguous spellings are mapped; everything else keeps its own label.
 */
object KeyNames {
    fun toKey(rawName: String, category: DeviceCategory): RemoteKey? {
        val name = canonical(rawName)
        when (category) {
            DeviceCategory.FAN -> fan[name]?.let { return it }
            DeviceCategory.LIGHT -> light[name]?.let { return it }
            else -> Unit
        }
        return common[name]
    }

    private val acronyms = setOf("HDMI", "SCART", "EPG", "COAX", "DVBT", "HDTV")

    /** A readable label for buttons without a [RemoteKey]. */
    fun toLabel(rawName: String): String {
        val words = rawName.removePrefix("KEY_")
            .replace(Regex("(?<=[a-z])(?=[A-Z])"), " ")
            .split('_', ' ').filter { it.isNotEmpty() }
        // Dataset names are often all caps. Short words are usually abbreviations, so those stay as they are.
        val readable = words.joinToString(" ") { word ->
            if (word.length > 3 && word.all { it.isUpperCase() } && word !in acronyms) word.lowercase() else word
        }
        return readable.ifEmpty { rawName }.replaceFirstChar { it.uppercase() }
    }

    /** Uppercases and drops separators, but keeps + and − because they carry meaning. */
    private fun canonical(raw: String): String {
        val upper = raw.trim().uppercase().removePrefix("KEY_").removePrefix("BTN_")
        val compact = upper.filter { it.isLetterOrDigit() || it == '+' || it == '-' }
        // A dash between letters is a separator; at the end it means "minus".
        val signed = compact.replace(Regex("-(?=[A-Z0-9])"), "")
        return signed.ifEmpty { upper }
    }

    private fun MutableMap<String, RemoteKey>.put(key: RemoteKey, vararg names: String) = names.forEach {
        val previous = put(it, key)
        check(previous == null) { "\"$it\" is mapped to both $previous and $key" }
    }

    private val common: Map<String, RemoteKey> = buildMap {
        put(RemoteKey.POWER, "POWER", "PWR", "ONOFF", "POWERTOGGLE", "POWERONOFF", "STANDBY", "POWERSTANDBY", "TVPOWER", "STANDBYON", "TOGGLEPOWER")
        put(RemoteKey.POWER_ON, "POWERON", "ON", "PWRON", "DISCRETEON")
        put(RemoteKey.POWER_OFF, "POWEROFF", "OFF", "PWROFF", "DISCRETEOFF")
        put(RemoteKey.VOLUME_UP, "VOLUP", "VOLUMEUP", "VOL+", "VOLUME+", "VOLU", "VUP", "VOLPLUS", "VOLUMEPLUS")
        put(RemoteKey.VOLUME_DOWN, "VOLDN", "VOLDOWN", "VOLUMEDOWN", "VOL-", "VOLUME-", "VOLDWN", "VOLD", "VDOWN", "VOLMINUS", "VOLUMEMINUS")
        put(RemoteKey.MUTE, "MUTE", "MUTING", "MUTETOGGLE", "SOUNDOFF")
        put(RemoteKey.CHANNEL_UP, "CHNEXT", "CHUP", "CH+", "CHANUP", "CHANNELUP", "PROGRAMUP", "PRUP", "PROGUP", "NEXTCHANNEL", "PROG+", "P+", "CHANNEL+", "PR+", "CHANNELPLUS")
        put(RemoteKey.CHANNEL_DOWN, "CHPREV", "CHDN", "CHDOWN", "CH-", "CHANDOWN", "CHANNELDOWN", "PROGRAMDOWN", "PRDOWN", "PROGDOWN", "PREVIOUSCHANNEL", "PROG-", "P-", "CHANNEL-", "PR-", "CHANNELMINUS")
        put(RemoteKey.LAST_CHANNEL, "PRECH", "PREVCH", "RECALL", "LASTCHANNEL", "FLASHBACK", "FLASHBK", "QVIEW", "LASTVIEW", "SWAP", "PREVCHANNEL")
        put(RemoteKey.CHANNEL_LIST, "CHLIST", "CHANNELLIST")
        put(RemoteKey.FAVORITES, "FAV", "FAVORITE", "FAVORITES", "FAVOURITE", "FAVOURITES")
        RemoteKey.DIGITS.forEachIndexed { i, key -> put(key, "$i", "NUM$i", "NUMERIC$i", "DIGIT$i") }
        put(RemoteKey.DASH, "DASH")
        put(RemoteKey.UP, "UP", "UPARROW", "ARROWUP", "NAVUP", "CURSORUP")
        put(RemoteKey.DOWN, "DOWN", "DWN", "DN", "DOWNARROW", "ARROWDOWN", "NAVDOWN", "CURSORDOWN")
        put(RemoteKey.LEFT, "LEFT", "LEFTARROW", "ARROWLEFT", "NAVLEFT", "CURSORLEFT")
        put(RemoteKey.RIGHT, "RIGHT", "RIGHTARROW", "ARROWRIGHT", "NAVRIGHT", "CURSORRIGHT")
        put(RemoteKey.OK, "OK", "ENTER", "SELECT", "ENT", "OKENTER", "NAVOK")
        put(RemoteKey.HOME, "HOME", "SMARTHUB", "SMARTHOME", "HOMEMENU")
        put(RemoteKey.BACK, "BACK", "RETURN", "BACKRETURN", "RETURNBACK")
        put(RemoteKey.EXIT, "EXIT", "CLOSE")
        put(RemoteKey.MENU, "MENU", "MAINMENU")
        put(RemoteKey.SETTINGS, "SETTINGS", "SETUP", "SETTING", "QMENU", "QUICKMENU", "QUICKSETTINGS")
        put(RemoteKey.OPTIONS, "OPTIONS", "OPTION", "TOOLS")
        put(RemoteKey.GUIDE, "GUIDE", "EPG", "TVGUIDE", "PROGRAMGUIDE")
        put(RemoteKey.INFO, "INFO", "DISPLAY", "INFORMATION")
        put(RemoteKey.SEARCH, "SEARCH")
        put(RemoteKey.PLAY, "PLAY")
        put(RemoteKey.PAUSE, "PAUSE")
        put(RemoteKey.PLAY_PAUSE, "PLAYPAUSE", "PLAYPA", "PAUSEPLAY")
        put(RemoteKey.STOP, "STOP")
        put(RemoteKey.REWIND, "REWIND", "REW", "RWD", "FASTBA", "FASTBACK", "FASTBACKWARD", "RW")
        put(RemoteKey.FAST_FORWARD, "FASTFORWARD", "FASTFO", "FF", "FWD", "FASTFWD", "FFWD")
        put(RemoteKey.PREVIOUS, "PREV", "PREVIOUS", "SKIPBACK", "PREVIOUSTRACK", "TRACKPREV", "SKIP-", "TRACKPREVIOUS", "PREVTRACK")
        put(RemoteKey.NEXT, "NEXT", "SKIPFORWARD", "SKIPFWD", "NEXTTRACK", "TRACKNEXT", "SKIP+")
        put(RemoteKey.RECORD, "RECORD", "REC")
        put(RemoteKey.EJECT, "EJECT", "OPENCLOSE", "OPENCLOSEEJECT")
        put(RemoteKey.RED, "RED", "REDBUTTON")
        put(RemoteKey.GREEN, "GREEN", "GREENBUTTON")
        put(RemoteKey.YELLOW, "YELLOW", "YELOW", "YELLOWBUTTON")
        put(RemoteKey.BLUE, "BLUE", "BLUEBUTTON")
        put(RemoteKey.SUBTITLE, "SUBTITLE", "SUBTITLES", "SUBT", "SUBS", "CC", "CAPTION", "CAPTIONS", "STTL")
        put(RemoteKey.AUDIO, "AUDIO", "LANG", "LANGUAGE", "MTS", "SAP", "MTSSAP")
        put(RemoteKey.ASPECT_RATIO, "ASPECT", "ASPECTRATIO", "PSIZE", "WIDE", "PICSIZE", "RATIO", "SIZE")
        put(RemoteKey.PICTURE_MODE, "PICTUREMODE", "PMODE", "PICTURE")
        put(RemoteKey.SOUND_MODE, "SOUNDMODE", "SMODE")
        put(RemoteKey.TELETEXT, "TEXT", "TXT", "TELETEXT", "TTX")
        put(RemoteKey.SLEEP, "SLEEP", "SLEEPTIMER")
        put(RemoteKey.BASS_UP, "BASSUP", "BASS+")
        put(RemoteKey.BASS_DOWN, "BASSDOWN", "BASSDN", "BASS-")
        put(RemoteKey.TREBLE_UP, "TREBLEUP", "TREBLE+")
        put(RemoteKey.TREBLE_DOWN, "TREBLEDOWN", "TREBLEDN", "TREBLE-")
        put(RemoteKey.INPUT, "SOURCE", "INPUT", "SOURCES", "TVVIDEO", "AVSOURCE", "INPUTSELECT", "INPUTS")
        put(RemoteKey.INPUT_TV, "TV", "INPUTTV", "LIVETV")
        for (i in 1..4) {
            put(listOf(RemoteKey.HDMI_1, RemoteKey.HDMI_2, RemoteKey.HDMI_3, RemoteKey.HDMI_4)[i - 1], "HDMI$i", "INPUTHDMI$i")
        }
        put(RemoteKey.USB, "USB")
        put(RemoteKey.BLUETOOTH, "BLUETOOTH", "BT")
        put(RemoteKey.NETFLIX, "NETFLIX")
        put(RemoteKey.PRIME_VIDEO, "PRIMEVIDEO", "PRIME", "AMAZON", "AMAZONPRIME", "AMAZONPRIMEVIDEO")
        put(RemoteKey.YOUTUBE, "YOUTUBE")
        put(RemoteKey.HOTSTAR, "HOTSTAR", "DISNEY+HOTSTAR", "JIOHOTSTAR")
        put(RemoteKey.DISNEY_PLUS, "DISNEY+", "DISNEYPLUS", "DISNEY")
        put(RemoteKey.APPS, "APPS", "MYAPPS")
        put(RemoteKey.TIMER, "TIMER")
        put(RemoteKey.BRIGHTNESS_UP, "BRIGHTNESSUP", "BRIGHTNESS+")
        put(RemoteKey.BRIGHTNESS_DOWN, "BRIGHTNESSDOWN", "BRIGHTNESSDN", "BRIGHTNESS-")
    }

    private val fan: Map<String, RemoteKey> = buildMap {
        for (i in 1..6) put(RemoteKey.valueOf("FAN_SPEED_$i"), "SPEED$i", "$i", "FAN$i", "FANSPEED$i")
        put(RemoteKey.FAN_SPEED, "SPEED", "FANSPEED")
        put(RemoteKey.FAN_SPEED_UP, "SPEEDUP", "SPEED+", "FASTER", "FANSPEEDUP", "FAN+", "FANUP", "+")
        put(RemoteKey.FAN_SPEED_DOWN, "SPEEDDOWN", "SPEEDDN", "SPEED-", "SLOWER", "FANSPEEDDOWN", "FAN-", "FANDOWN", "-")
        put(RemoteKey.SWING, "SWING", "OSCILLATE", "OSCILLATION", "OSC", "ROTATE")
        put(RemoteKey.FAN_MODE, "MODE", "FANMODE")
        put(RemoteKey.FAN_BREEZE, "BREEZE", "NATURAL", "NATURALWIND", "NATURE")
        put(RemoteKey.FAN_REVERSE, "REVERSE", "DIRECTION", "REVERSEDIRECTION")
        put(RemoteKey.FAN_LIGHT, "LIGHT", "LED", "LIGHTONOFF", "LIGHTTOGGLE")
    }

    private val light: Map<String, RemoteKey> = buildMap {
        put(RemoteKey.BRIGHTNESS_UP, "BRIGHTEN", "BRIGHTER", "BRIGHTUP", "BRIGHT+", "DIMUP", "BRIGHTNESSUP", "BRIGHTNESS+")
        put(RemoteKey.BRIGHTNESS_DOWN, "DIM", "DIMMER", "BRIGHTDOWN", "BRIGHT-", "DIMDOWN", "BRIGHTNESSDOWN", "BRIGHTNESS-", "BRIGHTNESSDN")
        put(RemoteKey.WARMER, "WARMER", "WARM+")
        put(RemoteKey.COOLER, "COLDER", "COOLER", "COLD+", "COOL+")
        put(RemoteKey.WHITE, "WHITE")
        put(RemoteKey.NIGHT_LIGHT, "NIGHT", "NIGHTLIGHT")
    }
}
