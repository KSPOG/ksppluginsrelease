#!/usr/bin/env bash
# Compile only Smart Enchant plus its pinned, real shared KSP break dependencies.
# Usage: bash kspsmartenchant/tests/validate.sh /path/to/microbot-2.6.74.jar
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
JAR="$(realpath "${1:?Supply the Microbot 2.6.74 JAR}")"
OUT="$(mktemp -d)"
trap 'rm -rf "$OUT"' EXIT
python3 "$ROOT/tools/check_plugin_descriptors.py" --root "$ROOT/kspsmartenchant" --constants-dir "$OUT/shim"
CP="$JAR:$OUT/main"
mkdir -p "$OUT/main" "$OUT/test"
javac --release 11 -proc:none -cp "$JAR" -d "$OUT/main" \
    "$OUT/shim/net/runelite/client/plugins/microbot/PluginConstants.java" \
    "$ROOT/kspsupport/KspBreakAwareScript.java" \
    "$ROOT/kspsupport/KspBreakConfig.java" \
    "$ROOT/kspsupport/KspBreakService.java" \
    "$ROOT/kspsupport/KspGePrices.java" \
    "$ROOT/kspsupport/KspCopilotMarketProtocol.java" \
    "$ROOT/kspsupport/KspCopilotPriceFeed.java" \
    "$ROOT"/kspsmartenchant/*.java
javac --release 11 -proc:none -cp "$CP" -d "$OUT/test" "$ROOT/kspsmartenchant/tests/SmartEnchantRegression.java"
java -cp "$CP:$OUT/test" net.runelite.client.plugins.microbot.kspsmartenchant.SmartEnchantRegression
