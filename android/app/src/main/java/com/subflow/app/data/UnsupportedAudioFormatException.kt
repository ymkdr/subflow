package com.subflow.app.data

/**
 * SF-405: the platform has no decoder for this audio codec (AC-3, DTS, some
 * MKV/AVI variants). Distinguished from "no audio track" so the user gets an
 * actionable message instead of a generic failure.
 */
class UnsupportedAudioFormatException(message: String) : IllegalStateException(message)
