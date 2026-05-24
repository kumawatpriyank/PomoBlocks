#!/usr/bin/env bash
set -euo pipefail

file="version.properties"

if [[ ! -f "$file" ]]; then
  echo "Could not find $file"
  exit 1
fi

code="$(grep '^VERSION_CODE=' "$file" | cut -d= -f2)"
name="$(grep '^VERSION_NAME=' "$file" | cut -d= -f2)"

major="${name%%.*}"
minor="${name#*.}"
if [[ "$minor" == "$name" ]]; then
  minor=0
fi

next_code=$((code + 1))
next_minor=$((minor + 1))
next_name="${major}.${next_minor}"

tmp="${file}.tmp"
{
  echo "VERSION_CODE=${next_code}"
  echo "VERSION_NAME=${next_name}"
} > "$tmp"
mv "$tmp" "$file"

echo "Version bumped to ${next_name} (${next_code})"
