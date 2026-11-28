package com.Tumbuhbersama.config

enum class AmbientWeather(
    val id: String,
    val label: String,
    val description: String,
) {
    AUTO(
        id = "auto",
        label = "Alami (Waktu)",
        description = "Mengikuti langit pagi, siang, senja & malam secara alami.",
    ),
    RAINY(
        id = "rainy",
        label = "Hujan Lembut",
        description = "Langit mendung teduh dengan rintik hujan dan suara gerimis halus.",
    ),
    NIGHT(
        id = "night",
        label = "Malam Tenang",
        description = "Langit malam berbintang, bulan sabit & kunang-kunang tenang.",
    );

    companion object {
        fun fromId(id: String?): AmbientWeather =
            entries.firstOrNull { it.id == id } ?: AUTO
    }
}
