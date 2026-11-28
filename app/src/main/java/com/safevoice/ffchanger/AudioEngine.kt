package com.safevoice.ffchanger

object AudioEngine {
    init {
        System.loadLibrary("voiceengine")
    }

    external fun nativeStart(): Boolean
    external fun nativeStop()
    external fun nativeSetVoiceParams(
        pitchRatio: Float,
        thinHz: Float,
        softHz: Float,
        gain: Float
    )
}
