#!/usr/bin/env bash
# Compiles the pure-Kotlin core + JVM tests with Gradle's bundled Kotlin compiler and runs JUnit.
# For environments without the Android SDK. On a normal machine use: gradlew :app:testReleaseUnitTest
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
L=/opt/gradle-8.14.3/lib
STD=$(ls $L/kotlin-stdlib-*.jar | tr '\n' ':')
CP="$STD$L/junit-4.13.2.jar:$L/hamcrest-core-1.3.jar"
OUT=$(mktemp -d)
# Core code may take an Android Context in one or two places: compile against a tiny stand-in.
STUB=$(mktemp -d)
mkdir -p "$STUB/android/content/pm"
cat > "$STUB/android/content/Context.kt" <<'KT'
package android.content
open class Context { open val applicationInfo: android.content.pm.ApplicationInfo = android.content.pm.ApplicationInfo() }
KT
cat > "$STUB/android/content/pm/ApplicationInfo.kt" <<'KT'
package android.content.pm
open class ApplicationInfo { @JvmField var nativeLibraryDir: String? = null }
KT
java -cp "$L/*" org.jetbrains.kotlin.cli.jvm.K2JVMCompiler -nowarn -no-reflect -no-stdlib -cp "$CP" -d "$OUT" \
  "$STUB" "$ROOT/app/src/main/java/com/chombb/retroflix/core" "$ROOT/app/src/test/java/com/chombb/retroflix/core" 2>&1 | grep -v "^Picked up" || true
CLASSES=$(cd "$OUT" && find . -name '*Test.class' | sed 's|^\./||;s|\.class$||;s|/|.|g' | tr '\n' ' ')
java -cp "$OUT:$CP" org.junit.runner.JUnitCore $CLASSES 2>&1 | grep -v "^Picked up"
