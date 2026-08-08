#!/usr/bin/env python3
"""
NetKosher build script.

Builds a debug or release APK from the NetKosher Android project.

Usage:
    python3 build.py debug        # builds debug APK
    python3 build.py release      # builds release APK (unsigned unless keystore configured)
    python3 build.py install      # builds + installs debug APK on connected device
    python3 build.py clean        # cleans build outputs
    python3 build.py run          # build + install + launch

Requirements:
    - Android SDK (ANDROID_HOME or ANDROID_SDK_ROOT set)
    - JDK 17+ (JAVA_HOME set)
    - Gradle is NOT required; the Gradle wrapper is used.

Configuration:
    Edit KEYSTORE_PATH, KEYSTORE_PASSWORD, KEY_ALIAS, KEY_PASSWORD below
    for release signing. If left empty, release builds will be unsigned.
"""

import os
import sys
import shutil
import subprocess
import platform

# ---------------------------------------------------------------------------
# Configuration
# ---------------------------------------------------------------------------

PROJECT_DIR = os.path.dirname(os.path.abspath(__file__))

# Release signing config — fill these in to sign release builds.
# To generate a keystore:
#   keytool -genkey -v -keystore netkosher.keystore -alias netkosher \
#     -keyalg RSA -keysize 2048 -validity 10000
KEYSTORE_PATH = os.environ.get("NETKOSHER_KEYSTORE", "")
KEYSTORE_PASSWORD = os.environ.get("NETKOSHER_KEYSTORE_PASSWORD", "")
KEY_ALIAS = os.environ.get("NETKOSHER_KEY_ALIAS", "")
KEY_PASSWORD = os.environ.get("NETKOSHER_KEY_PASSWORD", "")

# Minimum Android SDK to have installed.
MIN_SDK_PACKAGE = "platforms;android-34"

# ---------------------------------------------------------------------------
# Helpers
# ---------------------------------------------------------------------------

def run(cmd, cwd=PROJECT_DIR, check=True, env=None):
    """Run a command, streaming output to the terminal."""
    print(f"\n$ {' '.join(cmd) if isinstance(cmd, list) else cmd}")
    full_env = os.environ.copy()
    if env:
        full_env.update(env)
    result = subprocess.run(cmd, cwd=cwd, shell=isinstance(cmd, str), env=full_env)
    if check and result.returncode != 0:
        print(f"\n[ERROR] Command failed with exit code {result.returncode}")
        sys.exit(result.returncode)
    return result.returncode


def find_android_sdk():
    """Locate the Android SDK directory."""
    sdk = os.environ.get("ANDROID_HOME") or os.environ.get("ANDROID_SDK_ROOT")
    if sdk and os.path.isdir(sdk):
        return sdk
    # Common default locations
    candidates = [
        os.path.expanduser("~/Android/Sdk"),
        os.path.expanduser("~/Library/Android/sdk"),
        os.path.join(os.environ.get("LOCALAPPDATA", ""), "Android", "Sdk"),
        "/opt/android-sdk",
        "/usr/lib/android-sdk",
    ]
    for c in candidates:
        if os.path.isdir(c):
            return c
    return None


def find_java():
    """Locate JAVA_HOME or a java executable."""
    java_home = os.environ.get("JAVA_HOME")
    if java_home and os.path.isdir(java_home):
        return java_home
    # Try to resolve from java on PATH
    try:
        out = subprocess.check_output(["java", "-version"], stderr=subprocess.STDOUT).decode()
        print("Found java on PATH.")
        return None  # rely on PATH
    except Exception:
        return None


def ensure_sdk(sdk_path):
    """Ensure the required SDK package is installed via sdkmanager."""
    sdkmanager = os.path.join(sdk_path, "cmdline-tools", "latest", "bin", "sdkmanager")
    if not os.path.isfile(sdkmanager):
        # Older layout
        sdkmanager = os.path.join(sdk_path, "tools", "bin", "sdkmanager")
    if not os.path.isfile(sdkmanager):
        print(f"[WARN] sdkmanager not found in {sdk_path}. "
              f"Make sure platform-tools and {MIN_SDK_PACKAGE} are installed.")
        return
    print(f"Ensuring {MIN_SDK_PACKAGE} is installed...")
    run([sdkmanager, MIN_SDK_PACKAGE], check=False)


def ensure_gradle_wrapper():
    """Download gradle-wrapper.jar if missing so the wrapper works out of the box."""
    wrapper_jar = os.path.join(PROJECT_DIR, "gradle", "wrapper", "gradle-wrapper.jar")
    if os.path.isfile(wrapper_jar) and os.path.getsize(wrapper_jar) > 1000:
        return
    print("gradle-wrapper.jar not found. Downloading...")
    url = "https://raw.githubusercontent.com/gradle/gradle/v8.5.0/gradle/wrapper/gradle-wrapper.jar"
    import urllib.request
    try:
        urllib.request.urlretrieve(url, wrapper_jar)
        print(f"Downloaded gradle-wrapper.jar ({os.path.getsize(wrapper_jar)} bytes)")
    except Exception as e:
        print(f"[ERROR] Could not download gradle-wrapper.jar: {e}")
        print("        Please run 'gradle wrapper --gradle-version 8.5' in the project dir,")
        print("        or manually download from:")
        print(f"        {url}")
        sys.exit(1)


def gradlew_cmd():
    """Return the command list to invoke the Gradle wrapper."""
    ensure_gradle_wrapper()
    is_windows = platform.system() == "Windows"
    wrapper = "gradlew.bat" if is_windows else "gradlew"
    wrapper_path = os.path.join(PROJECT_DIR, wrapper)
    if is_windows:
        return [wrapper_path]
    # Ensure executable
    try:
        os.chmod(wrapper_path, 0o755)
    except OSError:
        pass
    return [wrapper_path]


def env_for_build():
    """Build environment variables for Gradle."""
    env = {}
    sdk = find_android_sdk()
    if sdk:
        env["ANDROID_HOME"] = sdk
        env["ANDROID_SDK_ROOT"] = sdk
    java_home = find_java()
    if java_home:
        env["JAVA_HOME"] = java_home
    # Inject signing config for release builds
    if KEYSTORE_PATH:
        env["NETKOSHER_KEYSTORE"] = KEYSTORE_PATH
        env["NETKOSHER_KEYSTORE_PASSWORD"] = KEYSTORE_PASSWORD
        env["NETKOSHER_KEY_ALIAS"] = KEY_ALIAS
        env["NETKOSHER_KEY_PASSWORD"] = KEY_PASSWORD
    return env


# ---------------------------------------------------------------------------
# Commands
# ---------------------------------------------------------------------------

def cmd_clean():
    run(gradlew_cmd() + ["clean"], env=env_for_build())


def cmd_debug():
    sdk = find_android_sdk()
    if not sdk:
        print("[ERROR] Android SDK not found. Set ANDROID_HOME or ANDROID_SDK_ROOT.")
        sys.exit(1)
    ensure_sdk(sdk)
    run(gradlew_cmd() + ["assembleDebug"], env=env_for_build())
    apk = find_apk("debug")
    print(f"\n[OK] Debug APK built:\n  {apk}")
    return apk


def cmd_release():
    sdk = find_android_sdk()
    if not sdk:
        print("[ERROR] Android SDK not found. Set ANDROID_HOME or ANDROID_SDK_ROOT.")
        sys.exit(1)
    ensure_sdk(sdk)
    if not KEYSTORE_PATH:
        print("[WARN] No keystore configured. Building UNSIGNED release APK.\n"
              "       Set NETKOSHER_KEYSTORE / NETKOSHER_KEYSTORE_PASSWORD / "
              "NETKOSHER_KEY_ALIAS / NETKOSHER_KEY_PASSWORD env vars to sign.")
    run(gradlew_cmd() + ["assembleRelease"], env=env_for_build())
    apk = find_apk("release")
    print(f"\n[OK] Release APK built:\n  {apk}")
    return apk


def cmd_install():
    apk = cmd_debug()
    adb = find_adb()
    if not adb:
        print("[ERROR] adb not found. Ensure platform-tools are installed.")
        sys.exit(1)
    run([adb, "install", "-r", apk], env=env_for_build())
    print(f"\n[OK] Installed {apk}")


def cmd_run():
    cmd_install()
    adb = find_adb()
    run([adb, "shell", "am", "start", "-n",
         "com.netkosher/.ui.MainActivity"], env=env_for_build())
    print("\n[OK] Launched NetKosher")


def find_apk(build_type):
    apk_dir = os.path.join(
        PROJECT_DIR, "app", "build", "outputs", "apk", build_type)
    if not os.path.isdir(apk_dir):
        print(f"[ERROR] APK output directory not found: {apk_dir}")
        sys.exit(1)
    apks = [f for f in os.listdir(apk_dir) if f.endswith(".apk")]
    if not apks:
        print(f"[ERROR] No APK found in {apk_dir}")
        sys.exit(1)
    return os.path.join(apk_dir, apks[0])


def find_adb():
    sdk = find_android_sdk()
    if not sdk:
        return shutil.which("adb")
    adb = os.path.join(sdk, "platform-tools", "adb")
    if os.path.isfile(adb):
        return adb
    return shutil.which("adb")


# ---------------------------------------------------------------------------
# Main
# ---------------------------------------------------------------------------

USAGE = """
NetKosher build script

Usage:
    python3 build.py <command>

Commands:
    debug      Build debug APK
    release    Build release APK (unsigned unless keystore configured)
    install    Build debug APK and install on connected device
    run        Build, install, and launch on connected device
    clean      Clean build outputs

Environment variables:
    ANDROID_HOME / ANDROID_SDK_ROOT   Android SDK location
    JAVA_HOME                         JDK 17+ location
    NETKOSHER_KEYSTORE                Path to release keystore (optional)
    NETKOSHER_KEYSTORE_PASSWORD       Keystore password (optional)
    NETKOSHER_KEY_ALIAS               Key alias (optional)
    NETKOSHER_KEY_PASSWORD            Key password (optional)
"""


def main():
    if len(sys.argv) < 2:
        print(USAGE)
        sys.exit(1)

    command = sys.argv[1].lower()
    commands = {
        "debug": cmd_debug,
        "release": cmd_release,
        "install": cmd_install,
        "run": cmd_run,
        "clean": cmd_clean,
    }
    if command not in commands:
        print(f"[ERROR] Unknown command: {command}")
        print(USAGE)
        sys.exit(1)

    print(f"=== NetKosher build: {command} ===")
    print(f"Project: {PROJECT_DIR}")
    sdk = find_android_sdk()
    print(f"Android SDK: {sdk or '(not found)'}")
    print(f"JAVA_HOME: {os.environ.get('JAVA_HOME') or '(not set, using PATH)'}")

    commands[command]()


if __name__ == "__main__":
    main()
