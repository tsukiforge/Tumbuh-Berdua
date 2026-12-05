package com.Tumbuhbersama.ui.map

/**
 * Centralized map style configuration for Peta Kita.
 */
object MapStyleConfig {
    /**
     * Public OpenFreeMap vector style endpoint.
     * Note: public tile/style services may change rate limits or availability over time,
     * so this URL is isolated in a single constant for straightforward replacement.
     */
    const val STYLE_URL = "https://tiles.openfreemap.org/styles/liberty"
    const val OSM_ATTRIBUTION = "© OpenStreetMap contributors"
}
