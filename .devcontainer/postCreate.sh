#!/usr/bin/env bash
# postCreate.sh — installs the Android SDK command-line tools directly from
# Google, then the pinned platform/build-tools, then warms the Gradle cache.
#
# Why this exists instead of a devcontainer "feature":
#   devcontainer.json previously used ghcr.io/devcontainers/features/android-sdk:1.
#   That feature does not exist under the official `devcontainers` org — only
#   third-party forks exist under other namespaces, and at least one of those
#   has its own reported install bug. Rather than swap in another
#   unverified third-party feature, this script installs the SDK the same
#   direct way Android Studio itself does: download Google's own
#   commandlinetools zip, accept licenses, install the pinned packages.
#
# VERSION POLICY — PINNED, DO NOT FLOAT. Keep in sync with devcontainer.json's
# header comment and the Gradle build files.
set -euo pipefail

CMDLINE_TOOLS_REV="11076708"   # Android cmdline-tools r11.0 (same revision
                                # previously pinned for the broken feature)
ANDROID_HOME="${ANDROID_HOME:-/home/vscode/android-sdk}"
PLATFORM="platforms;android-34"
BUILD_TOOLS="build-tools;34.0.0"

echo "== Installing unzip (if missing) =="
command -v unzip >/dev/null 2>&1 || sudo apt-get update -qq && sudo apt-get install -y --no-install-recommends unzip

echo "== Downloading Android cmdline-tools r${CMDLINE_TOOLS_REV} =="
mkdir -p "${ANDROID_HOME}/cmdline-tools"
curl -fsSL -o /tmp/cmdline-tools.zip \
  "https://dl.google.com/android/repository/commandlinetools-linux-${CMDLINE_TOOLS_REV}_latest.zip"

echo "== Unpacking to \$ANDROID_HOME/cmdline-tools/latest =="
unzip -q /tmp/cmdline-tools.zip -d "${ANDROID_HOME}/cmdline-tools"
rm -f /tmp/cmdline-tools.zip
# The zip extracts a "cmdline-tools" folder; sdkmanager expects it at .../latest
mv "${ANDROID_HOME}/cmdline-tools/cmdline-tools" "${ANDROID_HOME}/cmdline-tools/latest"

SDKMANAGER="${ANDROID_HOME}/cmdline-tools/latest/bin/sdkmanager"

echo "== Accepting SDK licenses =="
yes | "${SDKMANAGER}" --licenses > /dev/null

echo "== Installing platform-tools, ${PLATFORM}, ${BUILD_TOOLS} =="
"${SDKMANAGER}" "platform-tools" "${PLATFORM}" "${BUILD_TOOLS}"

echo "== Warming Gradle dependency cache =="
cd "$(dirname "$0")/../android"
./gradlew --no-daemon :app:dependencies

echo "== Done. ANDROID_HOME=${ANDROID_HOME} =="
