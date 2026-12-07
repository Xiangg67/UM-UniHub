#!/bin/sh
# ------------------------------------------------------------
#  UniHub - compile and run the self-tests (no JUnit needed).
# ------------------------------------------------------------
cd "$(dirname "$0")" || exit 1
mkdir -p out
javac --release 17 -encoding UTF-8 -d out -sourcepath "src:test" test/unihub/test/SelfTest.java || exit 1
java -cp "out:lib/*" unihub.test.SelfTest
