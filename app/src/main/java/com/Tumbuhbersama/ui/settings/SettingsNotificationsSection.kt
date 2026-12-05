package com.Tumbuhbersama.ui.settings

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DoNotDisturbOn
import androidx.compose.material.icons.rounded.FactCheck
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.Tumbuhbersama.notifications.NotificationDiagnosticsSnapshot
import com.Tumbuhbersama.notifications.ReminderSlot
import com.Tumbuhbersama.notifications.dndModeLabel
import com.Tumbuhbersama.notifications.openAppNotificationSettings
import com.Tumbuhbersama.notifications.openChatChannelNotificationSettings
import com.Tumbuhbersama.notifications.shouldOpenAppNotificationSettings
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
internal fun NotificationsSubScreen(
    state: SettingsUiState,
    context: Context,
    onRequestPostNotifications: () -> Unit,
    onMarkNotificationPermissionAsked: () -> Unit,
    onToggleReminder: (ReminderSlot, Boolean) -> Unit,
    onReportStatus: (String) -> Unit,
    onSendTestNotifications: () -> Unit,
    onOpenBatterySettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val diagnostics = state.diagnostics
    val openAppSettingsForNotif = shouldOpenAppNotificationSettings(
        permissionState = diagnostics.permissionState,
        areNotificationsEnabled = diagnostics.appNotificationsEnabled,
    )

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        if (!diagnostics.isPermissionGranted || !diagnostics.appNotificationsEnabled) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary),
                modifier = Modifier.testTag("notif_permission_banner_card"),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.NotificationsActive,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                        )
                        Text(
                            text = if (openAppSettingsForNotif) {
                                "Notifikasi Diblokir di Pengaturan"
                            } else {
                                "Izin Notifikasi Belum Aktif"
                            },
                            style = MaterialTheme.typography.titleMedium,
                        )
                    }
                    Text(
                        text = if (openAppSettingsForNotif) {
                            "Izin notifikasi ditolak permanen atau dimatikan dari sistem. Buka pengaturan notifikasi aplikasi untuk mengaktifkan pengingat pohon dan pesan pasangan."
                        } else {
                            "Izinkan notifikasi agar pengingat pagi dan pesan baru dari pasangan dapat tampil tepat waktu."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Button(
                        onClick = {
                            if (openAppSettingsForNotif) {
                                openAppNotificationSettings(context)
                            } else {
                                onMarkNotificationPermissionAsked()
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    onRequestPostNotifications()
                                }
                            }
                        },
                        shape = RoundedCornerShape(24.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("request_notif_permission_button"),
                    ) {
                        Text(
                            if (openAppSettingsForNotif) {
                                "Buka Pengaturan Notifikasi"
                            } else {
                                "Izinkan Notifikasi"
                            },
                        )
                    }
                }
            }
        }

        // Daily Reminder Schedule Card
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "Pengingat Harian (Lokal)",
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    text = "Otomatis dilewati jika kamu sudah menekan Aku Bangun hari itu.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                Spacer(modifier = Modifier.height(4.dp))

                ReminderSlot.entries.forEachIndexed { index, slot ->
                    val isEnabled = slot.id in state.enabledSlotIds
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${slot.displayTime} · ${slot.title}",
                                style = MaterialTheme.typography.labelLarge,
                            )
                            Text(
                                text = if (slot == ReminderSlot.MORNING_MAIN) {
                                    "Pengingat utama (aktif bawaan)"
                                } else {
                                    "Pengingat opsional"
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = isEnabled,
                            onCheckedChange = { checked ->
                                if (checked && (!diagnostics.isPermissionGranted || !diagnostics.appNotificationsEnabled)) {
                                    if (!openAppSettingsForNotif &&
                                        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                                    ) {
                                        onMarkNotificationPermissionAsked()
                                        onRequestPostNotifications()
                                    } else {
                                        onReportStatus(
                                            "Aktifkan izin notifikasi di Pengaturan agar pengingat dapat tampil.",
                                        )
                                    }
                                }
                                onToggleReminder(slot, checked)
                            },
                            modifier = Modifier.testTag("switch_${slot.id}"),
                        )
                    }
                    if (index < ReminderSlot.entries.lastIndex) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    }
                }
            }
        }

        // Do Not Disturb Guidance Card for Chat Notifications
        DndGuidanceCard(
            diagnostics = diagnostics,
            onOpenChatChannelSettings = { openChatChannelNotificationSettings(context) },
        )

        // Notification Diagnostics & Self-Test Card
        NotificationDiagnosticsCard(
            diagnostics = diagnostics,
            onOpenBatterySettings = onOpenBatterySettings,
            onSendTestNotifications = onSendTestNotifications,
        )

        Spacer(modifier = Modifier.height(16.dp))
    }
}

@Composable
private fun DndGuidanceCard(
    diagnostics: NotificationDiagnosticsSnapshot,
    onOpenChatChannelSettings: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.testTag("dnd_guidance_card"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.DoNotDisturbOn,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary,
                )
                Text(
                    text = "Notifikasi chat saat Jangan Ganggu",
                    style = MaterialTheme.typography.titleMedium,
                )
            }

            Text(
                text = "Aplikasi tidak dapat memaksa melewati Jangan Ganggu secara otomatis (izin itu dikunci oleh Android). Agar pesan pasangan tetap masuk saat DND aktif, buka pengaturan saluran Pesan Pasangan, aktifkan \"Abaikan Jangan Ganggu\", dan izinkan percakapan di pengaturan Jangan Ganggu perangkat (catatan: hanya berlaku pada mode Prioritas).",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    DiagnosticsStatusRow(
                        label = "Mode Jangan Ganggu saat ini",
                        detail = dndModeLabel(diagnostics.dndStatus),
                        ok = diagnostics.isDndAllowingChat,
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    DiagnosticsStatusRow(
                        label = "Saluran Pesan Pasangan (canBypassDnd)",
                        detail = if (diagnostics.chatChannelCanBypassDnd) {
                            "Aktif · dapat menembus mode Prioritas"
                        } else {
                            "Belum aktif · ketuk tombol di bawah untuk mengizinkan"
                        },
                        ok = diagnostics.chatChannelCanBypassDnd,
                    )
                }
            }

            OutlinedButton(
                onClick = onOpenChatChannelSettings,
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("open_chat_channel_dnd_settings_button"),
            ) {
                Text("Buka Pengaturan Saluran Pesan Pasangan")
            }
        }
    }
}

@Composable
private fun NotificationDiagnosticsCard(
    diagnostics: NotificationDiagnosticsSnapshot,
    onOpenBatterySettings: () -> Unit,
    onSendTestNotifications: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.testTag("notif_diagnostics_card"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.FactCheck,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = "Cek Notifikasi",
                    style = MaterialTheme.typography.titleMedium,
                )
            }

            Text(
                text = "Ringkasan kesehatan saluran pengingat harian, pesan pasangan, baterai, dan jadwal pengingat berikutnya.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            DiagnosticsStatusRow(
                label = "Izin notifikasi (POST_NOTIFICATIONS)",
                detail = when {
                    diagnostics.isPermissionGranted -> "Diizinkan"
                    shouldOpenAppNotificationSettings(
                        diagnostics.permissionState,
                        diagnostics.appNotificationsEnabled,
                    ) -> "Ditolak permanen · aktifkan lewat Pengaturan"
                    else -> "Belum diizinkan"
                },
                ok = diagnostics.isPermissionGranted,
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            DiagnosticsStatusRow(
                label = "Notifikasi aplikasi (Sistem)",
                detail = if (diagnostics.appNotificationsEnabled) "Aktif" else "Dimatikan di pengaturan sistem",
                ok = diagnostics.appNotificationsEnabled,
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            DiagnosticsStatusRow(
                label = "Saluran Pengingat Pohon Harian",
                detail = if (diagnostics.isReminderChannelEnabled) {
                    "Aktif (Prioritas ${importanceLabel(diagnostics.reminderChannelImportance)})"
                } else {
                    "Dimatikan di pengaturan saluran"
                },
                ok = diagnostics.isReminderChannelEnabled,
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            DiagnosticsStatusRow(
                label = "Saluran Pesan Pasangan",
                detail = if (diagnostics.isChatChannelEnabled) {
                    "Aktif (Prioritas ${importanceLabel(diagnostics.chatChannelImportance)})"
                } else {
                    "Dimatikan di pengaturan saluran"
                },
                ok = diagnostics.isChatChannelEnabled,
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            DiagnosticsStatusRow(
                label = "Optimasi baterai",
                detail = if (diagnostics.ignoringBatteryOptimizations) {
                    "Bebas pembatasan (Unrestricted)"
                } else {
                    "Dioptimalkan sistem · pengingat bisa tertunda saat layar mati"
                },
                ok = diagnostics.ignoringBatteryOptimizations,
            )
            if (!diagnostics.ignoringBatteryOptimizations) {
                OutlinedButton(
                    onClick = onOpenBatterySettings,
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("diagnostics_battery_settings_button"),
                ) {
                    Text("Atur Baterai ke Tanpa Pembatasan")
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            DiagnosticsStatusRow(
                label = "Status Jangan Ganggu & Bypass Chat",
                detail = "${dndModeLabel(diagnostics.dndStatus)} · Bypass chat ${
                    if (diagnostics.chatChannelCanBypassDnd) "aktif" else "nonaktif"
                }",
                ok = diagnostics.isDndAllowingChat,
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            val nextSlot = diagnostics.nextScheduledSlot
            val nextAtMillis = diagnostics.nextScheduledAtMillis ?: 0L
            DiagnosticsStatusRow(
                label = "Jadwal pengingat berikutnya",
                detail = if (nextSlot != null && nextAtMillis > 0L) {
                    "${nextSlot.displayTime} (${nextSlot.title}) · ${formatDiagnosticsTimestamp(nextAtMillis)}"
                } else {
                    "Tidak ada slot pengingat aktif"
                },
                ok = nextSlot != null,
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            DiagnosticsStatusRow(
                label = "Eksekusi ReminderCheckWorker terakhir",
                detail = if (diagnostics.lastWorkerRunAtMillis > 0L) {
                    val decisionText = diagnostics.lastWorkerDecision.ifBlank { "selesai" }
                    "${formatDiagnosticsTimestamp(diagnostics.lastWorkerRunAtMillis)} · $decisionText"
                } else {
                    "Belum pernah berjalan di sesi ini"
                },
                ok = diagnostics.lastWorkerRunAtMillis > 0L,
            )

            Spacer(modifier = Modifier.height(4.dp))

            Button(
                onClick = onSendTestNotifications,
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("send_test_notifications_button"),
            ) {
                Text("Kirim notifikasi tes")
            }
        }
    }
}

private fun importanceLabel(importance: Int): String = when (importance) {
    NotificationManager.IMPORTANCE_HIGH, NotificationManager.IMPORTANCE_MAX -> "Tinggi"
    NotificationManager.IMPORTANCE_DEFAULT -> "Sedang"
    NotificationManager.IMPORTANCE_LOW -> "Rendah"
    NotificationManager.IMPORTANCE_MIN -> "Minimal"
    else -> "Nonaktif"
}

private fun formatDiagnosticsTimestamp(millis: Long): String {
    if (millis <= 0L) return "Belum ada"
    val formatter = SimpleDateFormat("dd MMM HH:mm", Locale.forLanguageTag("id-ID"))
    return formatter.format(Date(millis))
}

@Composable
private fun DiagnosticsStatusRow(
    label: String,
    detail: String,
    ok: Boolean,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(
            imageVector = if (ok) Icons.Rounded.CheckCircle else Icons.Rounded.Cancel,
            contentDescription = if (ok) "Sesuai" else "Perlu perhatian",
            tint = if (ok) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
            modifier = Modifier.size(20.dp),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = detail,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
