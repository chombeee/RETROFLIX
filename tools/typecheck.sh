#!/usr/bin/env bash
# Type-checks ALL app Kotlin code against API stubs (no Android SDK needed). Prints only errors/warnings.
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
T="$ROOT/tools/typecheck"; OUT=$(mktemp -d)
L=/opt/gradle-8.14.3/lib; STD=$(ls $L/kotlin-stdlib-*.jar | tr '\n' ':'); CO=$L/kotlinx-coroutines-core-jvm-1.6.4.jar
python3 "$T/gen_stubs.py" >/dev/null
find "$T/stubs/java" -name '*.java' > "$OUT/srcs"
javac -nowarn -d "$OUT/j" @"$OUT/srcs" 2>&1 | grep -v "Picked up" || true
java -cp "$L/*" org.jetbrains.kotlin.cli.jvm.K2JVMCompiler -nowarn -no-reflect -no-stdlib -cp "$STD:$CO:$OUT/j" -d "$OUT/k" "$T/stubs/kt" 2>&1 | grep -v "Picked up" || true
java -cp "$L/*" org.jetbrains.kotlin.cli.jvm.K2JVMCompiler -no-reflect -no-stdlib -cp "$STD:$CO:$OUT/j:$OUT/k" -d "$OUT/app" \
  $(find "$ROOT/app/src/main/java" -name '*.kt') 2>&1 | grep -v "^Picked up" | grep -E "error|warning" | grep -v deprecated \
  | sed "s|$ROOT/app/src/main/java/com/chombb/retroflix/||" || true
echo "typecheck done"
