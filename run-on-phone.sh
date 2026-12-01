#!/bin/zsh
set -e

PROJECT_ROOT="/Users/otnansirk/Bangsa-Digital/RioSense"
SDK_ROOT="$PROJECT_ROOT/.sdk"
ADB="$SDK_ROOT/android-sdk/platform-tools/adb"
APK_PATH="$PROJECT_ROOT/output/RioSense-debug.apk"

export ANDROID_USER_HOME="$SDK_ROOT/android-home"
export ADB_VENDOR_KEYS="$SDK_ROOT/android-home"

# Opsi Wireless Debugging:
#   ./run-on-phone.sh pair <IP:PAIR_PORT> <KODE_6_DIGIT>  (atau langsung: ./run-on-phone.sh <IP:PAIR_PORT> <KODE_6_DIGIT>)
#   ./run-on-phone.sh <IP:CONNECT_PORT>
if [ "$1" = "pair" ] && [ -n "$2" ] && [ -n "$3" ]; then
  echo "📡 Pairing Wireless ADB ke $2..."
  "$ADB" pair "$2" "$3"
  echo "✅ Pairing selesai! Sekarang jalankan: ./run-on-phone.sh <IP:PORT_UTAMA_DI_HALAMAN_WIRELESS_DEBUGGING>"
  exit 0
elif [ -n "$1" ] && [ -n "$2" ]; then
  echo "📡 Pairing Wireless ADB ke $1..."
  "$ADB" pair "$1" "$2"
  echo "✅ Pairing selesai! Sekarang jalankan: ./run-on-phone.sh <IP:PORT_UTAMA_DI_HALAMAN_WIRELESS_DEBUGGING>"
  exit 0
elif [ -n "$1" ]; then
  TARGET_ARG="$1"
  echo "📡 Menyambungkan Wireless ADB ke $TARGET_ARG..."
  "$ADB" connect "$TARGET_ARG" || true
fi

echo "🔍 Mengecek koneksi HP Android..."
DEVICES_OUT=$("$ADB" devices)

if ! echo "$DEVICES_OUT" | grep -qE $'\tdevice$'; then
  echo "🔄 Merestart ADB server untuk mendeteksi ulang perangkat..."
  "$ADB" kill-server >/dev/null 2>&1 || true
  "$ADB" start-server >/dev/null 2>&1 || true
  sleep 1
  if [ -n "$TARGET_ARG" ]; then
    "$ADB" connect "$TARGET_ARG" >/dev/null 2>&1 || true
  fi
  DEVICES_OUT=$("$ADB" devices)
fi

echo "$DEVICES_OUT"

if echo "$DEVICES_OUT" | grep -qE $'\tunauthorized$'; then
  echo ""
  echo "⚠️  HP terdeteksi tapi belum diizinkan (unauthorized)."
  echo "   Buka layar HP kamu lalu ketuk 'Allow / Izinkan' pada pop-up USB Debugging."
  exit 1
fi

if ! echo "$DEVICES_OUT" | grep -qE $'\tdevice$'; then
  echo ""
  echo "❌ HP belum terbaca oleh ADB Mac."
  echo "   Jika kabel USB bermasalah, gunakan Wireless Debugging (1 Wi-Fi):"
  echo "   1. Di HP -> Developer Options -> nyalakan 'Wireless debugging' -> ketuk namanya"
  echo "   2. Pairing (cukup 1x): ./run-on-phone.sh pair IP:PAIR_PORT KODE"
  echo "   3. Connect & Run     : ./run-on-phone.sh IP:CONNECT_PORT"
  exit 1
fi

if [ -n "$TARGET_ARG" ] && echo "$DEVICES_OUT" | grep -q "^${TARGET_ARG}[[:space:]]*device$"; then
  TARGET_SERIAL="$TARGET_ARG"
else
  TARGET_SERIAL=$(echo "$DEVICES_OUT" | awk '$2=="device"{print $1; exit}')
fi

echo ""
echo "📲 Menginstall RioSense ke HP Android ($TARGET_SERIAL)..."
install_apk() {
  "$ADB" -s "$TARGET_SERIAL" install -r "$@" "$APK_PATH" 2>&1 | tee /tmp/riosense_install.log
  grep -q "^Success" /tmp/riosense_install.log
}
# Play Protect / XOS sometimes rejects the (large) APK once with INSTALL_FAILED_VERIFICATION_FAILURE,
# e.g. when another install was running. Retry: first normally, then without streaming.
if ! install_apk; then
  echo "⚠️  Install ditolak verifikasi HP, mencoba ulang dalam 3 detik..."
  sleep 3
  if ! install_apk --no-streaming; then
    echo ""
    echo "❌ Install masih gagal. Di HP: buka layar (jangan terkunci), lalu di"
    echo "   Pengaturan > Sistem > Opsi pengembang: matikan 'Verifikasi aplikasi melalui USB'"
    echo "   (Verify apps over USB), kemudian jalankan script ini lagi."
    exit 1
  fi
fi

echo ""
echo "🚀 Membuka aplikasi RioSense di layar HP..."
"$ADB" -s "$TARGET_SERIAL" shell am start -n id.bangsadigital.riosense/.MainActivity

echo ""
echo "✅ Selesai! Aplikasi RioSense sudah tampil di layar HP kamu."
