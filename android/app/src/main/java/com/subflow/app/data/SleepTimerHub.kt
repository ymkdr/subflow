package com.subflow.app.data

import kotlinx.coroutines.flow.MutableStateFlow

/**
 * SF-B42: sleep timer lives in PlaybackService so it keeps running with the
 * screen off / app in the background. 0 means off.
 */
object SleepTimerHub {
    val minutes = MutableStateFlow(0)
}
