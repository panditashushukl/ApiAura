#!/usr/bin/env bash
set -euo pipefail

DIST_DIR="${DIST_DIR:-dist}"
DIST_DIR="${DIST_DIR%/}"
S3_BUCKET="${S3_BUCKET:-}"
S3_BUCKET="$(printf '%s' "$S3_BUCKET" | tr -d '[:space:]')"
S3_BUCKET="${S3_BUCKET#s3://}"
S3_BUCKET="${S3_BUCKET%/}"
: "${S3_BUCKET:?S3_BUCKET variable is not set}"

if [ ! -f "${DIST_DIR}/index.html" ]; then
  echo "ERROR: Missing ${DIST_DIR}/index.html" >&2
  exit 1
fi

# 1. Upload new hashed assets first (without --delete) so live users never hit 404s
aws s3 sync "${DIST_DIR}/" "s3://${S3_BUCKET}" \
  --exclude "index.html" \
  --exclude "favicon.ico" \
  --exclude "favicon.svg" \
  --exclude "apple-touch-icon.png" \
  --exclude "robots.txt" \
  --exclude "manifest.webmanifest" \
  --cache-control "public,max-age=31536000,immutable"

# 2. Upload mutable unhashed root files (if present) with a short cache TTL
aws s3 sync "${DIST_DIR}/" "s3://${S3_BUCKET}" \
  --exclude "*" \
  --include "favicon.ico" \
  --include "favicon.svg" \
  --include "apple-touch-icon.png" \
  --include "robots.txt" \
  --include "manifest.webmanifest" \
  --cache-control "public,max-age=3600"

# 3. Switch entry point to the new build
aws s3 cp "${DIST_DIR}/index.html" "s3://${S3_BUCKET}/index.html" \
  --cache-control "no-cache,no-store,must-revalidate"

# 4. Delete obsolete assets now that index.html points to the new chunks
aws s3 sync "${DIST_DIR}/" "s3://${S3_BUCKET}" \
  --delete \
  --exclude "index.html" \
  --exclude "favicon.ico" \
  --exclude "favicon.svg" \
  --exclude "apple-touch-icon.png" \
  --exclude "robots.txt" \
  --exclude "manifest.webmanifest" \
  --cache-control "public,max-age=31536000,immutable"
