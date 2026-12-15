#!/usr/bin/env bash
# ============================================================
# RentProof - Compile and Run Console Application (macOS / Linux)
# ============================================================

set -e

mkdir -p bin

JAVAC_CMD="javac"
JAVA_CMD="java"

if [ -n "$JAVA_HOME" ] && [ -x "$JAVA_HOME/bin/javac" ]; then
    JAVAC_CMD="$JAVA_HOME/bin/javac"
    JAVA_CMD="$JAVA_HOME/bin/java"
fi

echo "============================================================"
echo "  Compiling RentProof Console Application (Java & JDBC)"
echo "============================================================"

$JAVAC_CMD --release 17 -d bin -cp ".:lib/*:backend/src/main/resources" $(find backend/src/main/java -name "*.java" | sort)

echo "[SUCCESS] Application compiled successfully into bin/ folder!"
echo ""
echo "Starting RentProof Console..."
echo ""

$JAVA_CMD -cp "bin:lib/*:backend/src/main/resources" com.rentproof.RentProofConsole
