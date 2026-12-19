package xyz.x91m0n.volttrack.domain

object GpxParser {
    private val trkptRegex = Regex("""<(?:trkpt|rtept)\b[^>]*>""", RegexOption.IGNORE_CASE)
    private val latRegex = Regex("""\blat\s*=\s*["']([-+]?\d+(?:\.\d+)?)["']""", RegexOption.IGNORE_CASE)
    private val lonRegex = Regex("""\blon\s*=\s*["']([-+]?\d+(?:\.\d+)?)["']""", RegexOption.IGNORE_CASE)

    /**
     * Parses `<trkpt lat="..." lon="...">` (or `<rtept>`) elements into `(lat, lng)` pairs.
     */
    fun parse(xml: String): List<Pair<Double, Double>> {
        if (xml.isBlank()) return emptyList()
        val points = ArrayList<Pair<Double, Double>>()
        for (match in trkptRegex.findAll(xml)) {
            val tag = match.value
            val lat = latRegex.find(tag)?.groupValues?.getOrNull(1)?.toDoubleOrNull() ?: continue
            val lon = lonRegex.find(tag)?.groupValues?.getOrNull(1)?.toDoubleOrNull() ?: continue
            if (lat in -90.0..90.0 && lon in -180.0..180.0) {
                points.add(lat to lon)
            }
        }
        return points
    }
}
