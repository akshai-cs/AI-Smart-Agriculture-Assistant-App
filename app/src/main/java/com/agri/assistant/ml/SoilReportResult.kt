package com.agri.assistant.ml

/**
 * Result of soil report processing containing all extracted parameters,
 * interpretations, and recommendations.
 */
data class SoilReportResult(
    val parameters: List<SoilParameter>,
    val interpretation: SoilInterpretation,
    val rawText: String,
    val sourceType: SourceType,
    val timestamp: Long = System.currentTimeMillis()
) {
    enum class SourceType {
        PDF_TEXT, PDF_OCR, IMAGE_OCR
    }

    fun getParameter(name: String): SoilParameter? {
        return parameters.find { it.name.equals(name, ignoreCase = true) }
    }

    val pH: SoilParameter? get() = getParameter("pH")
    val nitrogen: SoilParameter? get() = getParameter("Nitrogen")
    val phosphorus: SoilParameter? get() = getParameter("Phosphorus")
    val potassium: SoilParameter? get() = getParameter("Potassium")
    val organicCarbon: SoilParameter? get() = getParameter("OrganicCarbon")
    val electricalConductivity: SoilParameter? get() = getParameter("ElectricalConductivity")
    val sulfur: SoilParameter? get() = getParameter("Sulfur")
    val calcium: SoilParameter? get() = getParameter("Calcium")
    val magnesium: SoilParameter? get() = getParameter("Magnesium")
    val zinc: SoilParameter? get() = getParameter("Zinc")
    val iron: SoilParameter? get() = getParameter("Iron")
    val manganese: SoilParameter? get() = getParameter("Manganese")
    val copper: SoilParameter? get() = getParameter("Copper")
    val boron: SoilParameter? get() = getParameter("Boron")
}