package xyz.x91m0n.volttrack.map

enum class MapStyleOption(
    val id: String,
    val title: String,
    val shortTitle: String,
    val styleUrl: String,
    val isLight: Boolean = false
) {
    OPENFREEMAP_DARK(
        id = "openfreemap_dark",
        title = "OpenFreeMap Dark (POI + дома)",
        shortTitle = "OSM Dark+",
        styleUrl = "https://tiles.openfreemap.org/styles/dark",
        isLight = false
    ),
    OPENFREEMAP_BRIGHT(
        id = "openfreemap_bright",
        title = "OpenFreeMap Bright (дневная)",
        shortTitle = "OSM Bright",
        styleUrl = "https://tiles.openfreemap.org/styles/bright",
        isLight = true
    ),
    OPENFREEMAP_LIBERTY(
        id = "openfreemap_liberty",
        title = "OpenFreeMap Liberty (детальная)",
        shortTitle = "OSM Liberty",
        styleUrl = "https://tiles.openfreemap.org/styles/liberty",
        isLight = true
    ),
    OPENFREEMAP_FIORD(
        id = "openfreemap_fiord",
        title = "OpenFreeMap Fiord",
        shortTitle = "OSM Fiord",
        styleUrl = "https://tiles.openfreemap.org/styles/fiord",
        isLight = false
    ),
    CARTO_DARK(
        id = "carto_dark",
        title = "CARTO Dark Matter (минимал)",
        shortTitle = "CARTO Min",
        styleUrl = "https://basemaps.cartocdn.com/gl/dark-matter-gl-style/style.json",
        isLight = false
    );

    companion object {
        fun fromId(id: String?): MapStyleOption =
            entries.firstOrNull { it.id == id } ?: OPENFREEMAP_DARK
    }
}
