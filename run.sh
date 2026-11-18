#!/bin/sh
# Compile and run BidSphere on Mac/Linux
mkdir -p out
javac -encoding UTF-8 -cp "lib/*" -d out $(find src -name "*.java") || exit 1
java -cp "out:lib/*" com.bidsphere.Main
