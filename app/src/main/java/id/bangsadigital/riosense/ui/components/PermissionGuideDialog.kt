package id.bangsadigital.riosense.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.bangsadigital.riosense.ui.theme.ObsidianColors

enum class SystemPermissionGuide {
    LOCATION_BLOCKED,
    MIC_BLOCKED,
    MEDIA_ACCESS,
    OVERLAY,
    USAGE_ACCESS,
    ACCESSIBILITY
}

@Composable
fun PermissionGuideDialog(
    guide: SystemPermissionGuide,
    isIdLang: Boolean,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val title: String
    val reason: String
    val steps: String

    when (guide) {
        SystemPermissionGuide.LOCATION_BLOCKED -> {
            title = if (isIdLang) "Aktifkan Izin Lokasi GPS" else "Enable GPS Location Permission"
            reason = if (isIdLang) {
                "Android tidak menampilkan popup karena izin lokasi sebelumnya ditolak permanen."
            } else {
                "Android blocked the automatic popup because location was previously denied."
            }
            steps = if (isIdLang) {
                "1. Ketuk menu Izin (Permissions)\n2. Pilih Lokasi (Location)\n3. Pilih Izinkan saat aplikasi digunakan"
            } else {
                "1. Tap Permissions\n2. Select Location\n3. Choose Allow while using the app"
            }
        }
        SystemPermissionGuide.MIC_BLOCKED -> {
            title = if (isIdLang) "Aktifkan Izin Mikrofon" else "Enable Microphone Permission"
            reason = if (isIdLang) {
                "Android tidak menampilkan popup karena izin mikrofon sebelumnya ditolak permanen."
            } else {
                "Android blocked the automatic popup because microphone was previously denied."
            }
            steps = if (isIdLang) {
                "1. Ketuk menu Izin (Permissions)\n2. Pilih Mikrofon (Microphone)\n3. Pilih Izinkan saat aplikasi digunakan"
            } else {
                "1. Tap Permissions\n2. Select Microphone\n3. Choose Allow while using the app"
            }
        }
        SystemPermissionGuide.MEDIA_ACCESS -> {
            title = if (isIdLang) "Aktifkan Akses Media & Musik" else "Enable Media & Music Access"
            reason = if (isIdLang) {
                "Izin ini khusus sistem Android agar Dynamic Island bisa membaca lagu dari Spotify, YouTube Music, dan player lain."
            } else {
                "Android requires this system access so Dynamic Island can read tracks from Spotify, YouTube Music, and other players."
            }
            steps = if (isIdLang) {
                "1. Cari dan ketuk RioSense di daftar\n2. Nyalakan toggle Izinkan akses notifikasi"
            } else {
                "1. Find and tap RioSense in the list\n2. Turn on Allow notification access"
            }
        }
        SystemPermissionGuide.OVERLAY -> {
            title = if (isIdLang) "Aktifkan Tampil di Atas Aplikasi" else "Enable Display Over Other Apps"
            reason = if (isIdLang) {
                "Izin ini khusus sistem Android agar Floating Dock, tombol mic melayang, dan layar gelap malam bisa tampil di atas aplikasi lain."
            } else {
                "Android requires this system access so Global Dock, floating mic, and Night Blackout work over other apps."
            }
            steps = if (isIdLang) {
                "1. Cari dan ketuk RioSense di daftar\n2. Nyalakan Tampilkan di atas aplikasi lain"
            } else {
                "1. Find and tap RioSense in the list\n2. Turn on Display over other apps"
            }
        }
        SystemPermissionGuide.USAGE_ACCESS -> {
            title = if (isIdLang) "Aktifkan Smart Island" else "Enable Smart Island Access"
            reason = if (isIdLang) {
                "Izin ini khusus sistem Android agar Smart Island otomatis menyembunyikan pill musik/navigasi saat aplikasinya sedang dibuka."
            } else {
                "Android requires this system access so Smart Island auto-hides music/nav pills while their source app is open."
            }
            steps = if (isIdLang) {
                "1. Cari dan ketuk RioSense di daftar\n2. Nyalakan Izinkan akses penggunaan"
            } else {
                "1. Find and tap RioSense in the list\n2. Turn on Permit usage access"
            }
        }
        SystemPermissionGuide.ACCESSIBILITY -> {
            title = if (isIdLang) "Aktifkan Recent Apps di Dock" else "Enable Recent Apps in Dock"
            reason = if (isIdLang) {
                "Izin aksesibilitas Android dibutuhkan agar tombol Recent Apps di Global Dock bisa membuka daftar aplikasi terbaru. RioSense tidak membaca isi layar."
            } else {
                "Android Accessibility access is required so the Global Dock Recent Apps button can open the system switcher. RioSense does not read screen content."
            }
            steps = if (isIdLang) {
                "1. Buka daftar Layanan Terunduh / Aksesibilitas\n2. Pilih RioSense System Actions\n3. Nyalakan saklar lalu ketuk Izinkan"
            } else {
                "1. Open Downloaded Services / Accessibility\n2. Select RioSense System Actions\n3. Turn on the switch and tap Allow"
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ObsidianColors.ObsidianPanel,
        title = {
            Text(
                text = title,
                color = ObsidianColors.PureSilver,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold
            )
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = reason,
                    color = ObsidianColors.MutedSilver,
                    fontSize = 11.5.sp,
                    lineHeight = 16.sp
                )
                Spacer(modifier = Modifier.height(10.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(ObsidianColors.DeepObsidian)
                        .padding(12.dp)
                ) {
                    Text(
                        text = steps,
                        color = ObsidianColors.PureSilver,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium,
                        lineHeight = 18.sp
                    )
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(
                    text = if (isIdLang) "Batal" else "Cancel",
                    color = ObsidianColors.MutedSilver
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(
                    text = if (isIdLang) "Buka Pengaturan" else "Open Settings",
                    color = ObsidianColors.ChampagneAccent,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    )
}
