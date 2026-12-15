#!/bin/sh
# Test Java thuần cho lõi trợ giảng (không cần Android). JDK: Android Studio jbr nếu không có javac trên PATH.
cd "$(dirname "$0")/../.." || exit 2
JB="/c/Program Files/Android/Android Studio/jbr/bin"
if command -v javac >/dev/null 2>&1; then JAVAC=javac; JAVA=java; else JAVAC="$JB/javac.exe"; JAVA="$JB/java.exe"; fi
OUT=$(mktemp -d)
SRC=NativePlugins/ControlUiAndroidLib/controlui/src/main/java/com/eduxplore/control/roster
"$JAVAC" -encoding UTF-8 -d "$OUT" "$SRC"/TurnPlanner.java Tools/roster_test/TurnPlannerTest.java || exit 1
"$JAVA" -Dfile.encoding=UTF-8 -cp "$OUT" TurnPlannerTest
