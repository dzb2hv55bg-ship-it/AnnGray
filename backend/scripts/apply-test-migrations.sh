#!/usr/bin/env bash
set -euo pipefail
: "${MOMENTO_TEST_DATABASE_URL:?Set an isolated test database URL}"
# Exercise the exact checksum-tracked migration runner used for deployment.
DATABASE_URL="$MOMENTO_TEST_DATABASE_URL" node scripts/migrate.js
# A second pass must verify checksums and skip all already-applied migrations.
DATABASE_URL="$MOMENTO_TEST_DATABASE_URL" node scripts/migrate.js
