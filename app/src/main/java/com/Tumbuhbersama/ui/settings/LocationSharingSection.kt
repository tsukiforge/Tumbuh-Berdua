package com.Tumbuhbersama.ui.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.GpsOff
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.PauseCircleOutline
import androidx.compose.material.icons.rounded.PlayCircleOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.Tumbuhbersama.data.model.LocationPrecision
import com.Tumbuhbersama.location.LocationPermissionState
import com.Tumbuhbersama.location.LocationSharingStatus

@Composable
fun LocationSharingCard(
    roomCode: String,
    hasPartner: Boolean,
    hasConsentForPartner: Boolean,
    isBusy: Boolean,
    sharingEnabled: Boolean,
    sharingPaused: Boolean,
    precision: LocationPrecision,
    permissionState: LocationPermissionState,
    locationServicesEnabled: Boolean,
    status: LocationSharingStatus,
    onSwitchChanged: (Boolean) -> Unit,
    onSelectPrecision: (LocationPrecision) -> Unit,
    onTogglePause: () -> Unit,
    onStopAndDelete: () -> Unit,
    onRequestPermissionOrConsent: () -> Unit,
    onOpenAppSettings: () -> Unit,
    onOpenLocationSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val hasRoom = roomCode.isNotBlank()
    val canEnableWithPartner = hasRoom && hasPartner
    val statusColor = when (status) {
        LocationSharingStatus.ACTIVE -> MaterialTheme.colorScheme.primary
        LocationSharingStatus.PAUSED -> MaterialTheme.colorScheme.tertiary
        LocationSharingStatus.OFF -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    Surface(
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.testTag("location_sharing_card"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.LocationOn,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Column {
                        Text(
                            text = "Berbagi Lokasi",
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Text(
                            text = "Status: ${status.label}",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = statusColor,
                            modifier = Modifier.testTag("location_sharing_status_text"),
                        )
                    }
                }
                Spacer(modifier = Modifier.width(8.dp))
                Switch(
                    checked = sharingEnabled,
                    enabled = (canEnableWithPartner || sharingEnabled) && !isBusy,
                    onCheckedChange = onSwitchChanged,
                    modifier = Modifier.testTag("location_sharing_switch"),
                )
            }

            val detailText = when {
                !hasRoom -> "Masuk ke ruangan bersama pasangan dulu untuk membagikan lokasi."
                !hasPartner ->
                    "Menunggu pasangan bergabung di ruangan. Berbagi lokasi hanya aktif jika ruangan berisi 2 anggota."
                status == LocationSharingStatus.ACTIVE ->
                    "Hanya aktif saat aplikasi dibuka. Pasangan hanya melihat titik terakhirmu."
                sharingEnabled && !hasConsentForPartner ->
                    "Dijeda karena pasangan berubah. Setujui ulang dialog izin berbagi sebelum melanjutkan."
                sharingEnabled && permissionState == LocationPermissionState.PermanentlyDenied ->
                    "Dijeda karena izin lokasi ditolak permanen. Aktifkan izin dari pengaturan aplikasi."
                sharingEnabled && permissionState != LocationPermissionState.Granted ->
                    "Dijeda karena izin lokasi belum diberikan."
                sharingEnabled && !locationServicesEnabled ->
                    "Dijeda karena layanan lokasi perangkat (GPS) sedang mati."
                sharingEnabled && sharingPaused ->
                    "Jeda menyembunyikan lokasimu dari pasangan. Ketuk Lanjutkan untuk mulai membagikan lagi."
                else ->
                    "Lokasi tidak dibagikan. Jeda menyembunyikan lokasimu dari pasangan, dan pasangan tidak bisa mengaktifkan fitur ini untukmu."
            }
            Text(
                text = detailText,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            if (canEnableWithPartner && permissionState == LocationPermissionState.PermanentlyDenied) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = "Izin Lokasi Ditolak Permanen",
                            style = MaterialTheme.typography.labelLarge,
                        )
                        Text(
                            text = "Buka pengaturan aplikasi untuk mengizinkan akses lokasi saat aplikasi digunakan.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        OutlinedButton(
                            onClick = onOpenAppSettings,
                            shape = RoundedCornerShape(24.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("location_open_app_settings_button"),
                        ) {
                            Text("Buka Pengaturan Aplikasi")
                        }
                    }
                }
            } else if (canEnableWithPartner && sharingEnabled && permissionState == LocationPermissionState.CanAsk) {
                OutlinedButton(
                    onClick = onRequestPermissionOrConsent,
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("location_grant_permission_button"),
                ) {
                    Text("Izinkan Akses Lokasi")
                }
            }

            if (canEnableWithPartner && sharingEnabled && !locationServicesEnabled) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.45f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.GpsOff,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.tertiary,
                            )
                            Text(
                                text = "Layanan Lokasi Perangkat Mati",
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }
                        Text(
                            text = "Aktifkan GPS / Lokasi perangkat agar aplikasi bisa membaca posisimu.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        OutlinedButton(
                            onClick = onOpenLocationSettings,
                            shape = RoundedCornerShape(24.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("location_open_location_settings_button"),
                        ) {
                            Text("Buka Pengaturan Lokasi")
                        }
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            Text(
                text = "Ketepatan Lokasi",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                PrecisionOptionRow(
                    title = "Tepat",
                    subtitle = "Koordinat akurat sesuai sinyal perangkat",
                    selected = precision == LocationPrecision.EXACT,
                    enabled = !isBusy,
                    tag = "location_precision_exact",
                    onClick = { onSelectPrecision(LocationPrecision.EXACT) },
                )
                PrecisionOptionRow(
                    title = "Perkiraan (±500 m)",
                    subtitle = "Koordinat dibulatkan sekitar 500 meter sebelum dikirim",
                    selected = precision == LocationPrecision.APPROX,
                    enabled = !isBusy,
                    tag = "location_precision_approx",
                    onClick = { onSelectPrecision(LocationPrecision.APPROX) },
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    onClick = onTogglePause,
                    enabled = hasRoom && sharingEnabled && !isBusy && (!sharingPaused || hasPartner),
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("location_pause_button"),
                ) {
                    Icon(
                        imageVector = if (sharingPaused) {
                            Icons.Rounded.PlayCircleOutline
                        } else {
                            Icons.Rounded.PauseCircleOutline
                        },
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (sharingPaused) "Lanjutkan" else "Jeda")
                }
            }

            Text(
                text = "Jeda menyembunyikan lokasimu dari pasangan.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            OutlinedButton(
                onClick = onStopAndDelete,
                enabled = hasRoom && !isBusy,
                shape = RoundedCornerShape(24.dp),
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = MaterialTheme.colorScheme.error,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("location_stop_delete_button"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("Berhenti dan hapus lokasiku")
            }
        }
    }
}

@Composable
private fun PrecisionOptionRow(
    title: String,
    subtitle: String,
    selected: Boolean,
    enabled: Boolean,
    tag: String,
    onClick: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
        },
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.outlineVariant
            },
        ),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clip(RoundedCornerShape(18.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .testTag(tag),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (selected) {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = "Mode aktif",
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}

@Composable
fun LocationConsentDialog(
    onDismiss: () -> Unit,
    onAgree: () -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.Center,
        ) {
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .padding(horizontal = 24.dp)
                    .widthIn(max = 420.dp)
                    .testTag("location_consent_dialog"),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(22.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.LocationOn,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            text = "Bagikan Lokasimu ke Pasangan?",
                            style = MaterialTheme.typography.titleLarge,
                        )
                    }
                    Text(
                        text = "• Yang dibagikan: Posisimu saat ini (Tepat atau Perkiraan ±500 m) hanya dapat dilihat oleh pasanganmu di ruangan ini.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = "• Hanya titik terakhir: Server hanya menyimpan 1 titik lokasimu yang terbaru, tidak pernah menyimpan riwayat perjalanan.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = "• Hanya saat aplikasi dibuka: Lokasi hanya diperbarui ketika Tumbuh Berdua terbuka di layar (tidak berjalan di latar belakang).",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = "• Berhenti kapan saja: Kamu dapat menjeda, mengganti ke perkiraan, atau menghapus lokasimu kapan pun. Pasangan tidak dapat mengaktifkannya untukmu.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TextButton(
                            onClick = onDismiss,
                            modifier = Modifier.testTag("location_consent_cancel_button"),
                        ) {
                            Text("Batal")
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Button(
                            onClick = onAgree,
                            shape = RoundedCornerShape(24.dp),
                            modifier = Modifier.testTag("location_consent_agree_button"),
                        ) {
                            Text("Setuju")
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun LocationServicesOffDialog(
    onDismiss: () -> Unit,
    onOpenLocationSettings: () -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.Center,
        ) {
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .padding(horizontal = 24.dp)
                    .widthIn(max = 400.dp)
                    .testTag("location_services_off_dialog"),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(22.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.GpsOff,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.tertiary,
                        )
                        Text(
                            text = "Layanan Lokasi Mati",
                            style = MaterialTheme.typography.titleLarge,
                        )
                    }
                    Text(
                        text = "GPS atau layanan lokasi di ponselmu sedang dimatikan, sehingga lokasi belum dapat dikirim. Buka pengaturan lokasi untuk mengaktifkannya?",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TextButton(
                            onClick = onDismiss,
                            modifier = Modifier.testTag("location_services_dialog_dismiss_button"),
                        ) {
                            Text("Nanti")
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Button(
                            onClick = onOpenLocationSettings,
                            shape = RoundedCornerShape(24.dp),
                            modifier = Modifier.testTag("location_services_dialog_settings_button"),
                        ) {
                            Text("Pengaturan Lokasi")
                        }
                    }
                }
            }
        }
    }
}
