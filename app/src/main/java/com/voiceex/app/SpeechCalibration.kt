package com.voiceex.app

internal data class SpeechCalibrationMetrics(
    val averageRmsDb: Float?,
    val peakRmsDb: Float?,
)

internal data class SpeechCalibrationReport(
    val language: String,
    val offline: Boolean,
    val expectedText: String,
    val recognizedText: String,
    val matched: Boolean,
    val metrics: SpeechCalibrationMetrics,
    val completedAtMillis: Long,
)

internal fun speechCalibrationMetrics(rmsValues: List<Float>): SpeechCalibrationMetrics {
    val validValues = rmsValues.filter(Float::isFinite)
    if (validValues.isEmpty()) return SpeechCalibrationMetrics(null, null)
    return SpeechCalibrationMetrics(
        averageRmsDb = validValues.average().toFloat(),
        peakRmsDb = validValues.maxOrNull(),
    )
}

internal fun speechCalibrationMatches(expected: String, recognized: String): Boolean =
    expected.isNotBlank() && normalizeAnswer(expected) == normalizeAnswer(recognized)
