#!/bin/sh
# ------------------------------------------------------------
#  UniHub - compile and run without an IDE (macOS / Linux).
#  Needs JDK 17 or newer (javac and java on PATH).
#  Options: --no-browser  --no-console
# ------------------------------------------------------------
cd "$(dirname "$0")" || exit 1
mkdir -p out
echo "Compiling UniHub..."
if ! javac --release 17 -encoding UTF-8 -d out -sourcepath src src/unihub/Main.java; then
    echo
    echo "Build failed. See the errors above."
    exit 1
fi
java --enable-native-access=ALL-UNNAMED -cp "out:lib/*" unihub.Main "$@"
