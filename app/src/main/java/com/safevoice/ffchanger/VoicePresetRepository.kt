package com.safevoice.ffchanger

import java.util.Locale
import kotlin.math.pow
private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)

enum class AgeGroup(val label: String) {
    AGE_12_14("12–14 yrs"),
    AGE_15_17("15–17 yrs"),
    AGE_18_20("18–20 yrs")
}

data class VoicePreset(
    val id: Int,
    val name: String,
    val ageGroup: AgeGroup,
    val semitones: Float,
    val thinCutoffHz: Float,
    val softCutoffHz: Float,
    val gain: Float,
    val tag: String
) {
    fun pitchRatio(userBaseOffsetSemitones: Float): Float {
        val totalSemitones = semitones + userBaseOffsetSemitones
        return 2f.pow(totalSemitones / 12f)
    }
}

object VoicePresetRepository {
    private val adjectives = listOf(
        "Sweet", "Soft", "Silky", "Velvet", "Honey", "Crystal", "Misty", "Angel",
        "Sugar", "Peach", "Cherry", "Lily", "Breezy", "Whisper", "Sunny", "Pearl",
        "Cloud", "Rose", "Starry", "Gentle"
    )

    private val tones = listOf(
        "Breeze", "Chime", "Petal", "Dew", "Spark", "Glow", "Haze", "Tone",
        "Bloom", "Echo"
    )

    fun getAll200Presets(): List<VoicePreset> {
        val list = ArrayList<VoicePreset>(200)
        for (i in 0 until 200) {
            val ageGroup = when {
                i < 67 -> AgeGroup.AGE_12_14
                i < 134 -> AgeGroup.AGE_15_17
                else -> AgeGroup.AGE_18_20
            }

            val groupIndex = when (ageGroup) {
                AgeGroup.AGE_12_14 -> i
                AgeGroup.AGE_15_17 -> i - 67
                AgeGroup.AGE_18_20 -> i - 134
            }

            val (baseSemi, semiSpread, baseThin, baseSoft) = when (ageGroup) {
                AgeGroup.AGE_12_14 -> Quad(6.4f, 2.2f, 240f, 8400f)
                AgeGroup.AGE_15_17 -> Quad(5.0f, 1.8f, 210f, 7900f)
                AgeGroup.AGE_18_20 -> Quad(3.8f, 1.6f, 185f, 7500f)
            }

            val frac = groupIndex / 66f
            val semitones = baseSemi + (frac - 0.5f) * semiSpread
            val thinHz = baseThin + ((groupIndex % 7) - 3) * 8f
            val softHz = baseSoft - ((groupIndex % 5) * 180f))
