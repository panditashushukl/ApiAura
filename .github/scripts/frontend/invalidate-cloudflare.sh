#!/usr/bin/env bash
set -euo pipefail

CF_ZONE_ID="${CF_ZONE_ID:-}"
CF_ZONE_ID="$(printf '%s' "$CF_ZONE_ID" | tr -d '[:space:]')"
: "${CF_ZONE_ID:?CLOUDFLARE_ZONE_ID variable is not set}"

CF_API_TOKEN="${CF_API_TOKEN:-}"
CF_API_TOKEN="$(printf '%s' "$CF_API_TOKEN" | tr -d '[:space:]')"
: "${CF_API_TOKEN:?CLOUDFLARE_API_TOKEN secret is not set}"

if ! RESPONSE="$(curl --fail-with-body --silent --show-error \
  -X POST "https://api.cloudflare.com/client/v4/zones/${CF_ZONE_ID}/purge_cache" \
  -H "Authorization: Bearer ${CF_API_TOKEN}" \
  -H "Content-Type: application/json" \
  --data '{"files":["https://apiaura.dpdns.org/","https://apiaura.dpdns.org/index.html"]}')"; then
  printf '%s\n' "$RESPONSE" >&2
  exit 1
fi

printf '%s\n' "$RESPONSE"
if ! printf '%s' "$RESPONSE" | jq -e '.success == true' >/dev/null; then
  echo "ERROR: Cloudflare cache purge did not return success=true" >&2
  exit 1
fi
