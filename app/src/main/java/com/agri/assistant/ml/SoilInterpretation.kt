package com.agri.assistant.ml

/**
 * Interpretation of soil parameters with status and recommendations.
 */
data class SoilInterpretation(
    val pHStatus: ParameterStatus = ParameterStatus.UNKNOWN,
    val nitrogenStatus: ParameterStatus = ParameterStatus.UNKNOWN,
    val phosphorusStatus: ParameterStatus = ParameterStatus.UNKNOWN,
    val potassiumStatus: ParameterStatus = ParameterStatus.UNKNOWN,
    val organicCarbonStatus: ParameterStatus = ParameterStatus.UNKNOWN,
    val ecStatus: ParameterStatus = ParameterStatus.UNKNOWN,
    val overallSummary: String = "",
    val recommendations: List<String> = emptyList()
) {
    enum class ParameterStatus {
        UNKNOWN,
        VERY_LOW,
        LOW,
        MEDIUM,
        HIGH,
        VERY_HIGH,
        // pH specific
        STRONGLY_ACIDIC,
        ACIDIC,
        SLIGHTLY_ACIDIC,
        NEUTRAL,
        SLIGHTLY_ALKALINE,
        ALKALINE,
        STRONGLY_ALKALINE
    }

    fun getStatus(name: String): ParameterStatus {
        return when (name.lowercase()) {
            "ph" -> pHStatus
            "nitrogen" -> nitrogenStatus
            "phosphorus" -> phosphorusStatus
            "potassium" -> potassiumStatus
            "organiccarbon" -> organicCarbonStatus
            "electricalconductivity" -> ecStatus
            else -> ParameterStatus.UNKNOWN
        }
    }

    val hasDetectedValues: Boolean
        get() = pHStatus != ParameterStatus.UNKNOWN ||
                nitrogenStatus != ParameterStatus.UNKNOWN ||
                phosphorusStatus != ParameterStatus.UNKNOWN ||
                potassiumStatus != ParameterStatus.UNKNOWN
}