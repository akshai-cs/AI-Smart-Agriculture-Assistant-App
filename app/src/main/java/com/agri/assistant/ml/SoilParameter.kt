package com.agri.assistant.ml

/**
 * Represents a single extracted soil parameter with its value, unit, and confidence.
 */
data class SoilParameter(
    val name: String,
    val displayName: String,
    val value: Double?,
    val unit: String = "",
    val sourceText: String = "",
    val isUserCorrected: Boolean = false,
    val confidence: Confidence = Confidence.MEDIUM
) {
    enum class Confidence {
        HIGH, MEDIUM, LOW, NOT_DETECTED
    }

    val isDetected: Boolean
        get() = value != null && confidence != Confidence.NOT_DETECTED

    val displayValue: String
        get() = if (isDetected) {
            if (unit.isNotBlank()) "$value $unit" else value.toString()
        } else "Not detected"

    fun copyWithUserValue(newValue: Double): SoilParameter {
        return copy(
            value = newValue,
            isUserCorrected = true,
            confidence = Confidence.HIGH
        )
    }
}