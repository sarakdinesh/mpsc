package com.universalremote.app

import android.content.Context
import android.hardware.ConsumerIrManager
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.annotation.Resetter

/** Stands in for a phone with an IR blaster and records what the app transmits. */
@Implements(ConsumerIrManager::class)
class FakeIrBlaster {
    /** The real one fails without the system's IR service. */
    @Implementation
    fun __constructor__(context: Context) = Unit

    @Implementation
    fun hasIrEmitter(): Boolean = true

    @Implementation
    fun getCarrierFrequencies(): Array<ConsumerIrManager.CarrierFrequencyRange>? = null

    @Implementation
    fun transmit(carrierFrequency: Int, pattern: IntArray) {
        synchronized(sent) { sent += carrierFrequency to pattern }
    }

    companion object {
        val sent = mutableListOf<Pair<Int, IntArray>>()

        @JvmStatic
        @Resetter
        fun reset() = sent.clear()
    }
}
