#!/usr/bin/env bash
# Prints the release version that the poms are heading for: the root pom version without "-SNAPSHOT".
# Prints nothing when the root version is not a snapshot (it has just been released), so the release drafter
# works the next version out from the labels as usual.
set -euo pipefail

pom="${1:-pom.xml}"

# the project's own <version> is the first one after the closing </parent>
version="$(sed -n '/<\/parent>/,/<packaging>/p' "$pom" | sed -n 's#.*<version>\(.*\)</version>.*#\1#p' | head -1)"

case "$version" in
  *-SNAPSHOT) echo "${version%-SNAPSHOT}" ;;
  *) ;;
esac
