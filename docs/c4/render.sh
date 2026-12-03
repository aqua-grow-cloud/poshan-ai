#!/bin/sh
# Renders every Mermaid diagram in docs/c4/*.md to SVG under docs/c4/out/.
# A non-zero exit means a diagram failed to parse. Used locally and by the CI "docs" job.
# Runs from the repo root so npm picks up the project .npmrc (public registry).
set -eu

MERMAID_CLI_VERSION="11.4.2"

cd "$(dirname "$0")/../.."

# Use an installed Chrome instead of downloading one. Override with PUPPETEER_EXECUTABLE_PATH.
if [ -z "${PUPPETEER_EXECUTABLE_PATH:-}" ]; then
  for c in "/Applications/Google Chrome.app/Contents/MacOS/Google Chrome" \
           /usr/bin/google-chrome /usr/bin/chromium /usr/bin/chromium-browser; do
    if [ -x "$c" ]; then PUPPETEER_EXECUTABLE_PATH="$c"; break; fi
  done
fi
[ -n "${PUPPETEER_EXECUTABLE_PATH:-}" ] || { echo "no Chrome found; set PUPPETEER_EXECUTABLE_PATH" >&2; exit 1; }
export PUPPETEER_EXECUTABLE_PATH

rm -rf docs/c4/out
mkdir -p docs/c4/out

for f in docs/c4/0*.md; do
  name=$(basename "$f" .md)
  echo "rendering $name"
  npx --yes "@mermaid-js/mermaid-cli@${MERMAID_CLI_VERSION}" \
    --puppeteerConfigFile docs/c4/puppeteer.json \
    --input "$f" --output "docs/c4/out/${name}.svg"
done

count=$(find docs/c4/out -name '*.svg' | wc -l | tr -d ' ')
echo "rendered $count diagram(s)"
[ "$count" -eq 9 ] || { echo "expected 9 diagrams, got $count" >&2; exit 1; }
