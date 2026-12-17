#!/usr/bin/env bash
# Builds one Gallium jar for every supported Minecraft version into dist/.
# Needs: JDK 25 (Gradle runs on it; 1.21.x jars are still made for Java 21) and Gradle 9.9 or newer.
set -u
cd "$(dirname "$0")/.."
mkdir -p dist
ok=(); bad=()
for f in versions/*.properties; do
  mc=$(basename "$f" .properties)
  if gradle -q -Pmc="$mc" clean build; then
    cp build/libs/gallium-*+mc"$mc".jar dist/ && ok+=("$mc")
  else
    bad+=("$mc")
  fi
done
echo "built:  ${ok[*]}"
echo "failed: ${bad[*]:-none}"
[ ${#bad[@]} -eq 0 ]
