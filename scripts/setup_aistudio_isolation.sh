#!/usr/bin/env bash
set -euo pipefail

ISOLATE_PKG="${1:-true}"
NEW_PKG="com.termux.aistudio"
NEW_APP_NAME="Termux AI Studio"

echo "==> Menyiapkan Termux AI Studio (ISOLATE_PKG=${ISOLATE_PKG})"

python3 - "$ISOLATE_PKG" "$NEW_PKG" "$NEW_APP_NAME" << 'PYEOF'
import os
import re
import sys

isolate = sys.argv[1].lower() == "true"
new_pkg = sys.argv[2]
new_name = sys.argv[3]

def read_file(path):
    with open(path, "r", encoding="utf-8") as f:
        return f.read()

def write_file(path, content):
    with open(path, "w", encoding="utf-8") as f:
        f.write(content)

# 1. Patch app/build.gradle
gradle_path = "app/build.gradle"
g = read_file(gradle_path)
if isolate:
    if 'applicationId "' not in g:
        g = g.replace(
            'defaultConfig {\n',
            f'defaultConfig {{\n        applicationId "{new_pkg}"\n',
            1
        )
    else:
        g = re.sub(r'applicationId\s+"[^"]+"', f'applicationId "{new_pkg}"', g)

    g = g.replace(
        'manifestPlaceholders.TERMUX_PACKAGE_NAME = "com.termux"',
        f'manifestPlaceholders.TERMUX_PACKAGE_NAME = "{new_pkg}"'
    )
else:
    g = re.sub(r'\s*applicationId\s+"[^"]+"\n', '\n', g)
    g = g.replace(
        f'manifestPlaceholders.TERMUX_PACKAGE_NAME = "{new_pkg}"',
        'manifestPlaceholders.TERMUX_PACKAGE_NAME = "com.termux"'
    )

g = g.replace(
    'manifestPlaceholders.TERMUX_APP_NAME = "Termux"',
    f'manifestPlaceholders.TERMUX_APP_NAME = "{new_name}"'
)
g = g.replace('"termux-app_"', '"termux-ai-studio_"')
write_file(gradle_path, g)
print("[OK] app/build.gradle diperbarui.")

# 2. Patch TermuxConstants.java
const_path = "termux-shared/src/main/java/com/termux/shared/termux/TermuxConstants.java"
if os.path.exists(const_path):
    c = read_file(const_path)
    target_pkg = new_pkg if isolate else "com.termux"
    c = re.sub(
        r'public static final String TERMUX_PACKAGE_NAME = "[^"]+";',
        f'public static final String TERMUX_PACKAGE_NAME = "{target_pkg}";',
        c
    )
    c = re.sub(
        r'public static final String TERMUX_APP_NAME = "[^"]+";',
        f'public static final String TERMUX_APP_NAME = "{new_name}";',
        c
    )
    write_file(const_path, c)
    print(f"[OK] TermuxConstants.java diperbarui -> {target_pkg}")

# 3. Patch app/src/main/res/values/strings.xml
strings_path = "app/src/main/res/values/strings.xml"
if os.path.exists(strings_path):
    s = read_file(strings_path)
    s = re.sub(
        r'<string name="application_name">[^<]*</string>',
        f'<string name="application_name">{new_name}</string>',
        s
    )
    write_file(strings_path, s)
    print("[OK] strings.xml diperbarui.")

# 4. Patch AndroidManifest.xml (pastikan adjustResize terpasang)
manifest_path = "app/src/main/AndroidManifest.xml"
m = read_file(manifest_path)
if 'android:windowSoftInputMode' not in m:
    m = m.replace(
        'android:name=".app.TermuxActivity"',
        'android:name=".app.TermuxActivity"\n            android:windowSoftInputMode="adjustResize"',
        1
    )
    write_file(manifest_path, m)
    print("[OK] AndroidManifest.xml diperbarui.")

# 5. Patch app/proguard-rules.pro
pg_path = "app/proguard-rules.pro"
pg_rule = (
    "\n# Termux AI Studio WebView JS Bridge\n"
    "-keepattributes JavascriptInterface\n"
    "-keepclassmembers class com.termux.app.aistudio.** {\n"
    "    @android.webkit.JavascriptInterface <methods>;\n"
    "}\n"
)
pg = read_file(pg_path) if os.path.exists(pg_path) else ""
if "com.termux.app.aistudio" not in pg:
    write_file(pg_path, pg + "\n" + pg_rule)
    print("[OK] proguard-rules.pro diperbarui.")
PYEOF
