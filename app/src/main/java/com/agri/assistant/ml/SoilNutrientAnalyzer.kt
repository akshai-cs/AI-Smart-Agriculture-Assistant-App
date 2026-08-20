package com.agri.assistant.ml

class SoilNutrientAnalyzer {

    data class NutrientResult(
        val fertilityStatus: String,
        val fertilityDescription: String,
        val recommendedFertilizers: List<String>,
        val suitableCrops: List<String>,
        val detailedAnalysis: String
    )

    fun analyze(
        nitrogen: Float,
        phosphorus: Float,
        potassium: Float,
        ph: Float,
        moisture: Float
    ): NutrientResult {

        val nLevel = evaluateNitrogen(nitrogen)
        val pLevel = evaluatePhosphorus(phosphorus)
        val kLevel = evaluatePotassium(potassium)
        val phStatus = evaluatePH(ph)
        val moistureStatus = evaluateMoisture(moisture)

        val fertilityScore = calculateFertilityScore(
            nLevel,
            pLevel,
            kLevel,
            phStatus,
            moistureStatus
        )

        val fertilityStatus = getFertilityStatus(fertilityScore)
        val fertilityDescription = getFertilityDescription(fertilityScore)

        // Crop Recommendations
        val crops = mutableListOf<String>()

        try {

            // AI Crop Recommendation using Chaquopy
            if (com.chaquo.python.Python.isStarted()) {

                val py = com.chaquo.python.Python.getInstance()
                val module = py.getModule("analyze_nutrients")

                val temperature = 25.0f
                val humidity = 70.0f
                val rainfall = 100.0f

                val result = module.callAttr(
                    "predict_crop",
                    nitrogen,
                    phosphorus,
                    potassium,
                    temperature,
                    humidity,
                    ph,
                    rainfall
                )

                val cropName = result.toString()

                crops.add(
                    cropName.substring(0, 1).uppercase() +
                            cropName.substring(1) +
                            " (AI Recommended)"
                )

            } else {

                crops.addAll(
                    recommendCrops(
                        nitrogen,
                        phosphorus,
                        potassium,
                        ph,
                        moisture
                    )
                )
            }

        } catch (e: Exception) {

            e.printStackTrace()

            crops.addAll(
                recommendCrops(
                    nitrogen,
                    phosphorus,
                    potassium,
                    ph,
                    moisture
                )
            )
        }

        val analysis = buildString {

            appendLine("📊 Detailed Soil Analysis")
            appendLine("━━━━━━━━━━━━━━━━━━━━━━━━━")

            appendLine("Nitrogen (N): $nitrogen mg/kg — ${nLevel.display}")
            appendLine("Phosphorus (P): $phosphorus mg/kg — ${pLevel.display}")
            appendLine("Potassium (K): $potassium mg/kg — ${kLevel.display}")
            appendLine("pH Level: $ph — ${phStatus.display}")
            appendLine("Moisture: $moisture% — ${moistureStatus.display}")

            appendLine("━━━━━━━━━━━━━━━━━━━━━━━━━")
            appendLine("Overall Fertility Score: $fertilityScore/100")
        }

        return NutrientResult(
            fertilityStatus = fertilityStatus,
            fertilityDescription = fertilityDescription,
            recommendedFertilizers = recommendFertilizers(
                nLevel,
                pLevel,
                kLevel,
                phStatus
            ),
            suitableCrops = crops,
            detailedAnalysis = analysis
        )
    }

    private enum class Level(val display: String) {

        LOW("Low ⚠️"),
        MEDIUM("Medium ✅"),
        HIGH("High ✅"),
        VERY_HIGH("Very High ⚠️"),

        ACIDIC("Acidic ⚠️"),
        SLIGHTLY_ACIDIC("Slightly Acidic ✅"),
        NEUTRAL("Neutral ✅"),
        SLIGHTLY_ALKALINE("Slightly Alkaline ✅"),
        ALKALINE("Alkaline ⚠️"),

        DRY("Dry ⚠️"),
        OPTIMAL("Optimal ✅"),
        WET("Too Wet ⚠️")
    }

    private fun evaluateNitrogen(n: Float): Level {

        return when {
            n < 30 -> Level.LOW
            n < 60 -> Level.MEDIUM
            n < 120 -> Level.HIGH
            else -> Level.VERY_HIGH
        }
    }

    private fun evaluatePhosphorus(p: Float): Level {

        return when {
            p < 20 -> Level.LOW
            p < 50 -> Level.MEDIUM
            p < 100 -> Level.HIGH
            else -> Level.VERY_HIGH
        }
    }

    private fun evaluatePotassium(k: Float): Level {

        return when {
            k < 30 -> Level.LOW
            k < 60 -> Level.MEDIUM
            k < 120 -> Level.HIGH
            else -> Level.VERY_HIGH
        }
    }

    private fun evaluatePH(ph: Float): Level {

        return when {
            ph < 5.5f -> Level.ACIDIC
            ph < 6.5f -> Level.SLIGHTLY_ACIDIC
            ph < 7.5f -> Level.NEUTRAL
            ph < 8.0f -> Level.SLIGHTLY_ALKALINE
            else -> Level.ALKALINE
        }
    }

    private fun evaluateMoisture(m: Float): Level {

        return when {
            m < 30 -> Level.DRY
            m < 70 -> Level.OPTIMAL
            else -> Level.WET
        }
    }

    private fun calculateFertilityScore(
        n: Level,
        p: Level,
        k: Level,
        ph: Level,
        moisture: Level
    ): Int {

        var score = 0

        score += when (n) {
            Level.LOW -> 5
            Level.MEDIUM -> 15
            Level.HIGH -> 25
            else -> 20
        }

        score += when (p) {
            Level.LOW -> 5
            Level.MEDIUM -> 15
            Level.HIGH -> 25
            else -> 20
        }

        score += when (k) {
            Level.LOW -> 4
            Level.MEDIUM -> 12
            Level.HIGH -> 20
            else -> 16
        }

        score += when (ph) {
            Level.ACIDIC -> 3
            Level.SLIGHTLY_ACIDIC -> 12
            Level.NEUTRAL -> 15
            Level.SLIGHTLY_ALKALINE -> 12
            else -> 5
        }

        score += when (moisture) {
            Level.DRY -> 5
            Level.OPTIMAL -> 15
            else -> 7
        }

        return score.coerceIn(0, 100)
    }

    private fun getFertilityStatus(score: Int): String {

        return when {
            score < 30 -> "Poor"
            score < 50 -> "Below Average"
            score < 65 -> "Average"
            score < 80 -> "Good"
            else -> "Excellent"
        }
    }

    private fun getFertilityDescription(score: Int): String {

        return when {
            score < 30 ->
                "Soil fertility is poor."

            score < 50 ->
                "Soil needs improvement."

            score < 65 ->
                "Soil is moderately fertile."

            score < 80 ->
                "Soil is in good condition."

            else ->
                "Excellent soil condition."
        }
    }

    private fun recommendFertilizers(
        n: Level,
        p: Level,
        k: Level,
        ph: Level
    ): List<String> {

        val fertilizers = mutableListOf<String>()

        if (n == Level.LOW) {
            fertilizers.add("Urea")
        }

        if (p == Level.LOW) {
            fertilizers.add("DAP")
        }

        if (k == Level.LOW) {
            fertilizers.add("Potash")
        }

        if (ph == Level.ACIDIC) {
            fertilizers.add("Agricultural Lime")
        }

        if (ph == Level.ALKALINE) {
            fertilizers.add("Gypsum")
        }

        fertilizers.add("Organic Compost")

        return fertilizers
    }

    private fun recommendCrops(
        n: Float,
        p: Float,
        k: Float,
        ph: Float,
        moisture: Float
    ): List<String> {

        val crops = mutableListOf<String>()

        if (n > 40 && p > 30 && k > 30 && ph in 5.0f..7.0f && moisture > 50) {
            crops.add("Rice")
        }

        if (n > 30 && p > 25 && k > 25 && ph in 6.0f..7.5f) {
            crops.add("Wheat")
        }

        if (n > 50 && p > 30 && k > 30 && ph in 5.5f..7.5f) {
            crops.add("Maize")
        }

        if (n > 20 && p > 20 && k > 20) {
            crops.add("Millets")
        }

        if (crops.isEmpty()) {
            crops.add("Green Manure Crops")
        }

        return crops
    }
}