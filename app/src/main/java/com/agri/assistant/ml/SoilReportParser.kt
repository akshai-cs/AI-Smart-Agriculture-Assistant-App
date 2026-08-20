package com.agri.assistant.ml

import android.util.Log

/**
 * Rule-based parser for extracting soil parameters from extracted text.
 * Uses regex and line-based parsing to find parameter values.
 */
class SoilReportParser {

    companion object {
        private const val TAG = "SoilReportParser"

        data class ParameterPattern(
            val name: String,
            val displayName: String,
            val patterns: List<String>,
            val unit: String = ""
        )

        private val PARAMETER_PATTERNS = listOf(
            ParameterPattern(
                "pH",
                "pH",
                listOf(
                    "soil ph",
                    "ph value",
                    "ph:",
                    "ph =",
                    "ph\\s*=",
                    "ph\\s*[=:]", // matches pH = 6.8 or pH: 6.8
                    "soil acidity",
                    "acid soil",
                    "ph\\)",
                    "h\\(ph\\)"
                )
            ),
            ParameterPattern(
                "Nitrogen",
                "Nitrogen (N)",
                listOf(
                    "available nitrogen",
                    "total nitrogen",
                    "nitrogen\\s*\\(n\\)",
                    "nitrogen:",
                    "nitrogen =",
                    "nitrogen\\s*[=:]", // matches Nitrogen = 285 or Nitrogen: 285
                    "^n\\s*[=:]", // matches N = 285 at start of line
                    "\\bn\\b.*mg", // N mg/kg
                    "available n",
                    "n\\s*\\(kg/ha\\)"
                ),
                "kg/ha"
            ),
            ParameterPattern(
                "Phosphorus",
                "Phosphorus (P)",
                listOf(
                    "available phosphorus",
                    "available p",
                    "phosphorus\\s*\\(p\\)",
                    "phosphorus:",
                    "phosphorus =",
                    "phosphorus\\s*[=:]", // matches Phosphorus = 18
                    "p2o5",
                    "^p\\s*[=:]", // matches P = 18 at start of line
                    "\\bp\\b.*mg", // P mg/kg
                    "total p",
                    "p\\s*\\(kg/ha\\)"
                ),
                "kg/ha"
            ),
            ParameterPattern(
                "Potassium",
                "Potassium (K)",
                listOf(
                    "available potassium",
                    "available k",
                    "potassium\\s*\\(k\\)",
                    "potassium:",
                    "potassium =",
                    "potassium\\s*[=:]", // matches Potassium = 210
                    "k2o",
                    "^k\\s*[=:]", // matches K = 210 at start of line
                    "\\bk\\b.*mg", // K mg/kg
                    "exchangeable k",
                    "k\\s*\\(kg/ha\\)"
                ),
                "kg/ha"
            ),
            ParameterPattern(
                "OrganicCarbon",
                "Organic Carbon",
                listOf(
                    "organic carbon",
                    "total organic carbon",
                    "toc",
                    "organic matter",
                    "oc%",
                    "organic carbon\\s*[=:]" // matches Organic Carbon = 0.68
                ),
                "%"
            ),
            ParameterPattern(
                "ElectricalConductivity",
                "Electrical Conductivity",
                listOf(
                    "electrical conductivity",
                    "ec\\s*\\(ds/m\\)",
                    "ec\\s*\\(ds/m\\)",
                    "ec:",
                    "ec =",
                    "ec\\s*[=:]", // matches EC = 0.42
                    "conductivity",
                    "ec ds/m",
                    "ec.*ms/cm"
                ),
                "dS/m"
            ),
            ParameterPattern(
                "Sulfur",
                "Sulfur (S)",
                listOf(
                    "sulfur\\s*\\(s\\)",
                    "sulfur:",
                    "sulfur =",
                    "sulfur\\s*[=:]", // matches Sulfur = 14
                    "^s\\s*[=:]", // matches S = 14 at start of line
                    "available s",
                    "total s",
                    "sulphur" // British spelling
                ),
                "mg/kg"
            ),
            ParameterPattern(
                "Zinc",
                "Zinc (Zn)",
                listOf(
                    "zinc\\s*\\(zn\\)",
                    "zinc:",
                    "zinc =",
                    "zinc\\s*[=:]", // matches Zinc = 0.72
                    "^zn\\s*[=:]", // matches Zn = 0.72
                    "available zn",
                    "dhtpzinc"
                ),
                "mg/kg"
            ),
            ParameterPattern(
                "Iron",
                "Iron (Fe)",
                listOf(
                    "iron\\s*\\(fe\\)",
                    "iron:",
                    "iron =",
                    "iron\\s*[=:]", // matches Iron = 5.6
                    "^fe\\s*[=:]", // matches Fe = 5.6
                    "available fe",
                    "dhtplron"
                ),
                "mg/kg"
            ),
            ParameterPattern(
                "Manganese",
                "Manganese (Mn)",
                listOf(
                    "manganese\\s*\\(mn\\)",
                    "manganese:",
                    "manganese =",
                    "manganese\\s*[=:]", // matches Manganese = value
                    "^mn\\s*[=:]", // matches Mn = value
                    "available mn",
                    "dhtpmangan"
                ),
                "mg/kg"
            ),
            ParameterPattern(
                "Copper",
                "Copper (Cu)",
                listOf(
                    "copper\\s*\\(cu\\)",
                    "copper:",
                    "copper =",
                    "copper\\s*[=:]", // matches Copper = value
                    "^cu\\s*[=:]", // matches Cu = value
                    "available cu",
                    "dhtpcopper"
                ),
                "mg/kg"
            ),
            ParameterPattern(
                "Boron",
                "Boron (B)",
                listOf(
                    "boron\\s*\\(b\\)",
                    "boron:",
                    "boron =",
                    "boron\\s*[=:]", // matches Boron = value
                    "^b\\s*[=:]", // matches B = value (careful with false positives)
                    "available b",
                    "hot water b"
                ),
                "mg/kg"
            ),
            ParameterPattern(
                "Calcium",
                "Calcium (Ca)",
                listOf(
                    "calcium\\s*\\(ca\\)",
                    "calcium:",
                    "calcium =",
                    "calcium\\s*[=:]", // matches Calcium = value
                    "^ca\\s*[=:]", // matches Ca = value
                    "exchangeable ca",
                    "total ca"
                ),
                "mg/kg"
            ),
            ParameterPattern(
                "Magnesium",
                "Magnesium (Mg)",
                listOf(
                    "magnesium\\s*\\(mg\\)",
                    "magnesium:",
                    "magnesium =",
                    "magnesium\\s*[=:]", // matches Magnesium = value
                    "^mg\\s*[=:]", // matches Mg = value
                    "exchangeable mg",
                    "total mg"
                ),
                "mg/kg"
            )
        )

        private const val NUMBER_PATTERN =
            "[0-9]+(?:\\.[0-9]+)?"

        fun parse(text: String): List<SoilParameter> {
            Log.d(TAG, "Parsing text length: ${text.length}")
            val preview = text.take(500).replace("\n", " ")
            Log.d(TAG, "Text preview: $preview")

            val parameters = mutableListOf<SoilParameter>()
            val lines = text.lines().toList()

            for (paramDef in PARAMETER_PATTERNS) {
                val (value, sourceText, unit) =
                    findParameterValue(text, lines, paramDef)

                val confidence = when {
                    value == null -> SoilParameter.Confidence.NOT_DETECTED
                    sourceText.isNotBlank() -> SoilParameter.Confidence.MEDIUM
                    else -> SoilParameter.Confidence.LOW
                }

                val finalUnit = unit.ifEmpty { extractUnit(sourceText) }

                parameters.add(
                    SoilParameter(
                        name = paramDef.name,
                        displayName = paramDef.displayName,
                        value = value,
                        unit = finalUnit,
                        sourceText = sourceText,
                        confidence = confidence
                    )
                )

                if (value != null) {
                    Log.d(TAG, "Detected ${paramDef.name}: $value $finalUnit (source: ${sourceText.take(100)})")
                } else {
                    Log.d(TAG, "Not detected: ${paramDef.name}")
                }
            }

            return parameters
        }

        private fun findParameterValue(
            fullText: String,
            lines: List<String>,
            paramDef: ParameterPattern
        ): Triple<Double?, String, String> {

            // First, find which pattern matched
            val foundPattern = paramDef.patterns.firstOrNull { pattern ->
                Regex(pattern, RegexOption.IGNORE_CASE).containsMatchIn(fullText)
            }

            if (foundPattern == null) {
                return Triple(null, "", "")
            }

            Log.d(TAG, "Pattern matched for ${paramDef.name}: $foundPattern")

            // Try multiple extraction strategies

            // Strategy 1: pattern followed by separator (=, :, whitespace) then number
            val separatorRegex = Regex(
                "${Regex.escape(foundPattern)}[\\s:=]*($NUMBER_PATTERN)",
                RegexOption.IGNORE_CASE
            )
            var match = separatorRegex.find(fullText)
            if (match != null) {
                val value = match.groupValues[1].toDoubleOrNull()
                val lineText = findLineWithContext(lines, match.value)
                return Triple(value, lineText, paramDef.unit)
            }

            // Strategy 2: line-by-line search with pattern and number
            for (line in lines) {
                val lineRegex = Regex(
                    "${Regex.escape(foundPattern)}[\\s:=]*($NUMBER_PATTERN)",
                    RegexOption.IGNORE_CASE
                )
                val lineMatch = lineRegex.find(line)
                if (lineMatch != null) {
                    val value = lineMatch.groupValues[1].toDoubleOrNull()
                    return Triple(value, line.trim(), paramDef.unit)
                }
            }

            // Strategy 3: pattern on same line, grab last number on that line
            for (line in lines) {
                if (Regex(foundPattern, RegexOption.IGNORE_CASE).containsMatchIn(line)) {
                    val numRegex = Regex(NUMBER_PATTERN)
                    val numMatches = numRegex.findAll(line).toList()
                    if (numMatches.isNotEmpty()) {
                        val value = numMatches.last().value.toDoubleOrNull()
                        return Triple(value, line.trim(), paramDef.unit)
                    }
                }
            }

            // Strategy 4: For single-letter patterns (N, P, K, S, etc.), look for "N = value" format
            if (foundPattern.length <= 2) {
                val singleLetterRegex = Regex(
                    "\\b${Regex.escape(foundPattern)}\\b[\\s:=]*($NUMBER_PATTERN)",
                    RegexOption.IGNORE_CASE
                )
                match = singleLetterRegex.find(fullText)
                if (match != null) {
                    val value = match.groupValues[1].toDoubleOrNull()
                    val lineText = findLineWithContext(lines, match.value)
                    return Triple(value, lineText, paramDef.unit)
                }
            }

            return Triple(null, foundPattern, "")
        }

        private fun findLineWithContext(lines: List<String>, matchText: String): String {
            val searchText = matchText.substring(0, minOf(20, matchText.length))
            for (line in lines) {
                if (line.contains(searchText, ignoreCase = true)) {
                    return line.trim()
                }
            }
            return matchText
        }

        private fun extractUnit(text: String): String {
            val unitPatterns = listOf(
                Regex("kg/ha", RegexOption.IGNORE_CASE),
                Regex("mg/kg", RegexOption.IGNORE_CASE),
                Regex("g/kg", RegexOption.IGNORE_CASE),
                Regex("dS/m", RegexOption.IGNORE_CASE),
                Regex("ms/cm", RegexOption.IGNORE_CASE),
                Regex("%", RegexOption.IGNORE_CASE),
                Regex("me/l", RegexOption.IGNORE_CASE),
                Regex("cmol/kg", RegexOption.IGNORE_CASE),
                Regex("ppm", RegexOption.IGNORE_CASE)
            )

            for (regex in unitPatterns) {
                val match = regex.find(text)
                if (match != null) {
                    return match.value
                }
            }
            return ""
        }
    }
}