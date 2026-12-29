package com.universalremote.core.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ExitToApp
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.rounded.AcUnit
import androidx.compose.material.icons.rounded.Air
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.BrightnessHigh
import androidx.compose.material.icons.rounded.BrightnessLow
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.DevicesOther
import androidx.compose.material.icons.rounded.Eject
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.FiberManualRecord
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Input
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Kitchen
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.LocalLaundryService
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Speaker
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.SyncAlt
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.ViewList
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.ui.graphics.vector.ImageVector
import com.universalremote.core.model.DeviceCategory
import com.universalremote.core.model.RemoteKey

val DeviceCategory.icon: ImageVector
    get() = when (this) {
        DeviceCategory.TV -> Icons.Rounded.Tv
        DeviceCategory.SET_TOP_BOX -> Icons.Rounded.Dns
        DeviceCategory.STREAMING_BOX -> Icons.Rounded.Cast
        DeviceCategory.PROJECTOR -> Icons.Rounded.Videocam
        DeviceCategory.AUDIO -> Icons.Rounded.Speaker
        DeviceCategory.DISC_PLAYER -> Icons.Rounded.Album
        DeviceCategory.FAN -> Icons.Rounded.Air
        DeviceCategory.LIGHT -> Icons.Rounded.Lightbulb
        DeviceCategory.AIR_CONDITIONER -> Icons.Rounded.AcUnit
        DeviceCategory.REFRIGERATOR -> Icons.Rounded.Kitchen
        DeviceCategory.WASHING_MACHINE -> Icons.Rounded.LocalLaundryService
        DeviceCategory.OTHER -> Icons.Rounded.DevicesOther
    }

/** Null for keys that read better as text. */
@Suppress("DEPRECATION")
val RemoteKey.icon: ImageVector?
    get() = when (this) {
        RemoteKey.POWER, RemoteKey.POWER_ON, RemoteKey.POWER_OFF -> Icons.Rounded.PowerSettingsNew
        RemoteKey.MUTE -> Icons.AutoMirrored.Rounded.VolumeOff
        RemoteKey.INPUT -> Icons.Rounded.Input
        RemoteKey.HOME -> Icons.Rounded.Home
        RemoteKey.BACK -> Icons.AutoMirrored.Rounded.ArrowBack
        RemoteKey.EXIT -> Icons.AutoMirrored.Rounded.ExitToApp
        RemoteKey.MENU -> Icons.Rounded.Menu
        RemoteKey.SETTINGS -> Icons.Rounded.Settings
        RemoteKey.GUIDE, RemoteKey.CHANNEL_LIST -> Icons.Rounded.ViewList
        RemoteKey.INFO -> Icons.Rounded.Info
        RemoteKey.SEARCH -> Icons.Rounded.Search
        RemoteKey.PLAY, RemoteKey.PLAY_PAUSE -> Icons.Rounded.PlayArrow
        RemoteKey.PAUSE -> Icons.Rounded.Pause
        RemoteKey.STOP -> Icons.Rounded.Stop
        RemoteKey.REWIND -> Icons.Rounded.FastRewind
        RemoteKey.FAST_FORWARD -> Icons.Rounded.FastForward
        RemoteKey.PREVIOUS -> Icons.Rounded.SkipPrevious
        RemoteKey.NEXT -> Icons.Rounded.SkipNext
        RemoteKey.RECORD -> Icons.Rounded.FiberManualRecord
        RemoteKey.EJECT -> Icons.Rounded.Eject
        RemoteKey.SUBTITLE -> Icons.Rounded.Subtitles
        RemoteKey.AUDIO -> Icons.Rounded.MusicNote
        RemoteKey.ASPECT_RATIO -> Icons.Rounded.AspectRatio
        RemoteKey.APPS -> Icons.Rounded.Apps
        RemoteKey.CHANNEL_UP, RemoteKey.UP -> Icons.Rounded.KeyboardArrowUp
        RemoteKey.CHANNEL_DOWN, RemoteKey.DOWN -> Icons.Rounded.KeyboardArrowDown
        RemoteKey.TIMER, RemoteKey.SLEEP -> Icons.Rounded.Timer
        RemoteKey.SWING -> Icons.Rounded.SyncAlt
        RemoteKey.BRIGHTNESS_UP -> Icons.Rounded.BrightnessHigh
        RemoteKey.BRIGHTNESS_DOWN -> Icons.Rounded.BrightnessLow
        RemoteKey.FAN_LIGHT -> Icons.Rounded.Lightbulb
        else -> null
    }
