package com.Tumbuhbersama.notifications

enum class ReminderSlot(
    val id: String,
    val requestCode: Int,
    val hour: Int,
    val minute: Int,
    val displayTime: String,
    val title: String,
    val defaultEnabled: Boolean,
    val defaultMessage: String,
) {
    MORNING_MAIN(
        id = "slot_0600",
        requestCode = 1001,
        hour = 6,
        minute = 0,
        displayTime = "06:00",
        title = "Sapaan Pagi Utama",
        defaultEnabled = true,
        defaultMessage = "Selamat pagi! Ayo siram pohon kalian 🌱",
    ),
    MORNING_LATE(
        id = "slot_0900",
        requestCode = 1002,
        hour = 9,
        minute = 0,
        displayTime = "09:00",
        title = "Pengingat Pagi Akhir",
        defaultEnabled = false,
        defaultMessage = "Jendela bangun tinggal 1 jam lagi! Yuk siram pohon kalian ☀️",
    ),
    NOON(
        id = "slot_1200",
        requestCode = 1003,
        hour = 12,
        minute = 0,
        displayTime = "12:00",
        title = "Sapaan Siang",
        defaultEnabled = false,
        defaultMessage = "Siang yang hangat! Lihat pertumbuhan pohon kalian hari ini 🌿",
    ),
    AFTERNOON(
        id = "slot_1530",
        requestCode = 1004,
        hour = 15,
        minute = 30,
        displayTime = "15:30",
        title = "Sapaan Sore",
        defaultEnabled = false,
        defaultMessage = "Sore yang tenang! Cek kabar pasangan & pohon kalian 🌸",
    ),
    EVENING(
        id = "slot_1800",
        requestCode = 1005,
        hour = 18,
        minute = 0,
        displayTime = "18:00",
        title = "Sapaan Senja",
        defaultEnabled = false,
        defaultMessage = "Senja tiba! Jangan lupa bangun jam 04:00–10:00 besok ya 🌙",
    );

    companion object {
        fun fromId(id: String?): ReminderSlot =
            entries.firstOrNull { it.id == id } ?: MORNING_MAIN
    }
}
