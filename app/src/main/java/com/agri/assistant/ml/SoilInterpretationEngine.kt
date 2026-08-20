package com.agri.assistant.ml

/**
 * Rule-based soil interpretation engine.
 * Uses configurable threshold constants to interpret soil parameters.
 */
class SoilInterpretationEngine {

    object Thresholds {
        // pH thresholds
        const val PH_STRONGLY_ACIDIC = 4.5
        const val PH_ACIDIC = 5.5
        const val PH_SLIGHTLY_ACIDIC = 6.5
        const val PH_NEUTRAL_LOW = 6.8
        const val PH_NEUTRAL_HIGH = 7.2
        const val pH_SLIGHTLY_ALKALINE = 7.5
        const val PH_ALKALINE = 8.0
        const val PH_STRONGLY_ALKALINE = 8.5

        // Nitrogen thresholds (mg/kg)
        const val N_VERY_LOW = 5.0
        const val N_LOW = 15.0
        const val N_MEDIUM = 30.0
        const val N_HIGH = 50.0

        // Phosphorus thresholds (mg/kg)
        const val P_VERY_LOW = 5.0
        const val P_LOW = 10.0
        const val P_MEDIUM = 20.0
        const val P_HIGH = 40.0

        // Potassium thresholds (mg/kg)
        const val K_VERY_LOW = 20.0
        const val K_LOW = 50.0
        const val K_MEDIUM = 100.0
        const val K_HIGH = 200.0

        // Organic Carbon thresholds (g/kg or %)
        const val OC_VERY_LOW = 5.0
        const val OC_LOW = 10.0
        const val OC_MEDIUM = 20.0
        const val OC_HIGH = 40.0

        // Electrical Conductivity thresholds (dS/m)
        const val EC_VERY_LOW = 0.2
        const val EC_LOW = 0.8
        const val EC_MEDIUM = 2.0
        const val EC_HIGH = 4.0
    }

    fun interpret(parameters: List<SoilParameter>): SoilInterpretation {
        val pHStatus = interpretPH(parameters.find { it.name == "pH" }?.value)
        val nitrogenStatus = interpretNutrient(
            parameters.find { it.name == "Nitrogen" }?.value,
            Thresholds.N_VERY_LOW,
            Thresholds.N_LOW,
            Thresholds.N_MEDIUM,
            Thresholds.N_HIGH
        )
        val phosphorusStatus = interpretNutrient(
            parameters.find { it.name == "Phosphorus" }?.value,
            Thresholds.P_VERY_LOW,
            Thresholds.P_LOW,
            Thresholds.P_MEDIUM,
            Thresholds.P_HIGH
        )
        val potassiumStatus = interpretNutrient(
            parameters.find { it.name == "Potassium" }?.value,
            Thresholds.K_VERY_LOW,
            Thresholds.K_LOW,
            Thresholds.K_MEDIUM,
            Thresholds.K_HIGH
        )
        val ocStatus = interpretNutrient(
            parameters.find { it.name == "OrganicCarbon" }?.value,
            Thresholds.OC_VERY_LOW,
            Thresholds.OC_LOW,
            Thresholds.OC_MEDIUM,
            Thresholds.OC_HIGH
        )
        val ecStatus = interpretNutrient(
            parameters.find { it.name == "ElectricalConductivity" }?.value,
            Thresholds.EC_VERY_LOW,
            Thresholds.EC_LOW,
            Thresholds.EC_MEDIUM,
            Thresholds.EC_HIGH
        )

        val recommendations = generateRecommendations(
            pHStatus, nitrogenStatus, phosphorusStatus, potassiumStatus,
            ocStatus, ecStatus, parameters
        )

        val summary = generateSummary(pHStatus, nitrogenStatus, phosphorusStatus, potassiumStatus)

        return SoilInterpretation(
            pHStatus = pHStatus,
            nitrogenStatus = nitrogenStatus,
            phosphorusStatus = phosphorusStatus,
            potassiumStatus = potassiumStatus,
            organicCarbonStatus = ocStatus,
            ecStatus = ecStatus,
            overallSummary = summary,
            recommendations = recommendations
        )
    }

    private fun interpretPH(value: Double?): SoilInterpretation.ParameterStatus {
        val v = value ?: return SoilInterpretation.ParameterStatus.UNKNOWN
        return when {
            v < Thresholds.PH_STRONGLY_ACIDIC -> SoilInterpretation.ParameterStatus.STRONGLY_ACIDIC
            v < Thresholds.PH_ACIDIC -> SoilInterpretation.ParameterStatus.ACIDIC
            v < Thresholds.PH_SLIGHTLY_ACIDIC -> SoilInterpretation.ParameterStatus.SLIGHTLY_ACIDIC
            v <= Thresholds.PH_NEUTRAL_HIGH && v >= Thresholds.PH_NEUTRAL_LOW ->
                SoilInterpretation.ParameterStatus.NEUTRAL
            v <= Thresholds.PH_ALKALINE -> SoilInterpretation.ParameterStatus.SLIGHTLY_ALKALINE
            v <= Thresholds.PH_STRONGLY_ALKALINE -> SoilInterpretation.ParameterStatus.ALKALINE
            else -> SoilInterpretation.ParameterStatus.STRONGLY_ALKALINE
        }
    }

    private fun interpretNutrient(
        value: Double?,
        veryLowThreshold: Double,
        lowThreshold: Double,
        mediumThreshold: Double,
        highThreshold: Double
    ): SoilInterpretation.ParameterStatus {
        val v = value ?: return SoilInterpretation.ParameterStatus.UNKNOWN
        return when {
            v < veryLowThreshold -> SoilInterpretation.ParameterStatus.VERY_LOW
            v < lowThreshold -> SoilInterpretation.ParameterStatus.LOW
            v < mediumThreshold -> SoilInterpretation.ParameterStatus.MEDIUM
            v < highThreshold -> SoilInterpretation.ParameterStatus.HIGH
            else -> SoilInterpretation.ParameterStatus.VERY_HIGH
        }
    }

    private fun generateRecommendations(
        pHStatus: SoilInterpretation.ParameterStatus,
        nStatus: SoilInterpretation.ParameterStatus,
        pStatus: SoilInterpretation.ParameterStatus,
        kStatus: SoilInterpretation.ParameterStatus,
        ocStatus: SoilInterpretation.ParameterStatus,
        ecStatus: SoilInterpretation.ParameterStatus,
        parameters: List<SoilParameter>
    ): List<String> {
        val recommendations = mutableListOf<String>()

        when (pHStatus) {
            SoilInterpretation.ParameterStatus.STRONGLY_ACIDIC,
            SoilInterpretation.ParameterStatus.ACIDIC -> {
                recommendations.add(
                    "Soil is acidic. Consider incorporating lime to raise pH if crops require near-neutral conditions."
                )
            }
            SoilInterpretation.ParameterStatus.SLIGHTLY_ALKALINE,
            SoilInterpretation.ParameterStatus.ALKALINE,
            SoilInterpretation.ParameterStatus.STRONGLY_ALKALINE -> {
                recommendations.add(
                    "Soil is alkaline. Consider adding organic matter or sulfur to lower pH if needed."
                )
            }
            else -> {}
        }

        if (nStatus == SoilInterpretation.ParameterStatus.LOW ||
            nStatus == SoilInterpretation.ParameterStatus.VERY_LOW
        ) {
            recommendations.add(
                "Possible nutrient recommendation: Consider a nitrogen fertilizer source (e.g., urea, ammonium nitrate)."
            )
        }

        if (pStatus == SoilInterpretation.ParameterStatus.LOW ||
            pStatus == SoilInterpretation.ParameterStatus.VERY_LOW
        ) {
            recommendations.add(
                "Possible nutrient recommendation: Consider a phosphorus source (e.g., DAP, rock phosphate)."
            )
        }

        if (kStatus == SoilInterpretation.ParameterStatus.LOW ||
            kStatus == SoilInterpretation.ParameterStatus.VERY_LOW
        ) {
            recommendations.add(
                "Possible nutrient recommendation: Consider a potassium source (e.g., KCl, K2SO4)."
            )
        }

        if (ocStatus == SoilInterpretation.ParameterStatus.LOW ||
            ocStatus == SoilInterpretation.ParameterStatus.VERY_LOW
        ) {
            recommendations.add(
                "Consider increasing organic matter through compost or green manures."
            )
        }

        if (nStatus == SoilInterpretation.ParameterStatus.HIGH ||
            pStatus == SoilInterpretation.ParameterStatus.HIGH ||
            kStatus == SoilInterpretation.ParameterStatus.HIGH
        ) {
            recommendations.add(
                "High nutrient levels detected. Be cautious of over-fertilization."
            )
        }

        recommendations.add(
            "DISCLAIMER: These are possible recommendations only. " +
                    "Consider discussing application rates with a local agricultural expert."
        )

        val detectedParams = parameters.filter { it.isDetected }.size
        if (detectedParams < parameters.size) {
            recommendations.add(
                "Some soil values were not detected. Please review and manually correct any missing values."
            )
        }

        return recommendations
    }

    private fun generateSummary(
        pHStatus: SoilInterpretation.ParameterStatus,
        nStatus: SoilInterpretation.ParameterStatus,
        pStatus: SoilInterpretation.ParameterStatus,
        kStatus: SoilInterpretation.ParameterStatus
    ): String {
        val parts = mutableListOf<String>()

        if (pHStatus != SoilInterpretation.ParameterStatus.UNKNOWN) {
            parts.add("pH: ${pHStatus.name.lowercase().replace("_", " ")}")
        }
        if (nStatus != SoilInterpretation.ParameterStatus.UNKNOWN) {
            parts.add("Nitrogen: ${nStatus.name.lowercase().replace("_", " ")}")
        }
        if (pStatus != SoilInterpretation.ParameterStatus.UNKNOWN) {
            parts.add("Phosphorus: ${pStatus.name.lowercase().replace("_", " ")}")
        }
        if (kStatus != SoilInterpretation.ParameterStatus.UNKNOWN) {
            parts.add("Potassium: ${kStatus.name.lowercase().replace("_", " ")}")
        }

        return if (parts.isEmpty()) "Insufficient data for summary" else parts.joinToString(", ")
    }
}