package com.hk.dial

/**
 * Tracks whether Dial's main activity is resumed, so the incoming-call overlay
 * doesn't duplicate the in-app call screen when Dial is already in front.
 */
object AppVisibility {
    @Volatile
    var resumed: Boolean = false
}
