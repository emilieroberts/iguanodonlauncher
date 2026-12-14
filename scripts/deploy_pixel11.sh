#!/usr/bin/env bash
# Copyright (C) 2026 Emilie Roberts
# SPDX-License-Identifier: GPL-3.0-or-later
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
ROOT_DIR="$(cd "${SCRIPT_DIR}/.." && pwd)"

export ANDROID_HOME="${ANDROID_HOME:-$HOME/Android/Sdk}"
export PATH="${PATH}:${ANDROID_HOME}/platform-tools"

echo "=================================================================="
echo " 🦖 Iguanodon Launcher (com.emilieroberts.iguanodonlauncher v1)"
echo "    Building SDK 37 Vulkan 1.3 APK & Deploying via ADB"
echo "=================================================================="

cd "${ROOT_DIR}"
./gradlew :app:assembleDebug

APK_PATH="${ROOT_DIR}/app/build/outputs/apk/debug/app-debug.apk"
echo "[+] Built SDK 37 APK: ${APK_PATH}"

SERIAL="$(adb devices | awk 'NR>1 && $2=="device" {print $1}' | head -n1 || true)"
if [[ -z "${SERIAL}" ]]; then
    echo "[!] No connected Android device detected over adb. Connect your Pixel 11 and re-run."
    exit 0
fi

MODEL="$(adb -s "${SERIAL}" shell getprop ro.product.model | tr -d '\r')"
echo "[*] Installing onto ${MODEL} (${SERIAL})..."
adb -s "${SERIAL}" install -r -t "${APK_PATH}"
adb -s "${SERIAL}" shell am start -n com.emilieroberts.iguanodonlauncher/.IguanodonLauncherActivity
echo "[+] Launched Iguanodon Launcher on ${MODEL}!"
