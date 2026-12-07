#!/usr/bin/env bash
set -euo pipefail
set +H
trap '' PIPE INT QUIT 36 2>/dev/null || true

CLUSTER_DIR="${HOME:-/data/data/com.termux/files/home}/engine_cluster"
SDCARD_DIR="/sdcard/F841005WV22ZL01"
ACTIVITY_FILE="${CLUSTER_DIR}/monti_termux_activity.mjs"
LEDGER_FILE="${CLUSTER_DIR}/dispatch_ledger.jsonl"

mkdir -p "$CLUSTER_DIR" "$SDCARD_DIR" 2>/dev/null || true

cat << 'EOF' > "$ACTIVITY_FILE"
// ✓ ==========================================================================
// ✓ HEADER   :: MONTI_ANSI_F841005 (monti_termux_activity.mjs)
// ✓ CONTAINER:: F841005WV22ZL01
// ✓ AUTHORITY:: MONTI^JOHN^CHARLES^MONTI
// ✓ POLICY   :: PRECLUDE_TAW
// ✓ ==========================================================================

import { createHash } from "node:crypto";
import fs from "node:fs";
import path from "node:path";

export const TERMUX_ACTIVITY_SPEC = Object.freeze({
  marker: "✓",
  hardwareId: "MONTI_ANSI_F841005",
  containerProfile: "F841005WV22ZL01",
  authority: "MONTI^JOHN^CHARLES^MONTI",
  operator: "JOHN CHARLES MONTI",
  policy: "PRECLUDE_TAW",
  defaultLoopback: "http://127.0.0.1:8088/v1/identity",
  defaultGateway: "https://gateway.0xmonti.net"
});

export function recordTermuxActivity(eventName = "TERMUX_ACTIVITY_PUBLISHED", detail = {}) {
  const safeDetail = detail && typeof detail === "object" ? detail : { value: String(detail ?? "") };
  const record = {
    marker: TERMUX_ACTIVITY_SPEC.marker,
    event: String(eventName || "TERMUX_ACTIVITY_PUBLISHED"),
    hardwareId: TERMUX_ACTIVITY_SPEC.hardwareId,
    containerProfile: TERMUX_ACTIVITY_SPEC.containerProfile,
    authority: TERMUX_ACTIVITY_SPEC.authority,
    policy: TERMUX_ACTIVITY_SPEC.policy,
    cwd: process.cwd(),
    nodeVersion: process.version,
    pid: process.pid,
    detail: safeDetail,
    timestamp: new Date().toISOString()
  };

  const canonical = JSON.stringify(record, Object.keys(record).sort());
  record.activityDigest =
    "0x" + createHash("sha3-256").update(canonical, "utf8").digest("hex");

  return Object.freeze(record);
}

export function appendTermuxActivityLedger(ledgerPath, activityRecord) {
  if (!ledgerPath) {
    throw new Error("Missing ledgerPath for Termux activity log.");
  }
  fs.mkdirSync(path.dirname(ledgerPath), { recursive: true });
  fs.appendFileSync(ledgerPath, JSON.stringify(activityRecord) + "\n", "utf8");
  return activityRecord;
}

if (typeof process !== "undefined" && process.argv?.[1] && import.meta.url === `file://${process.argv[1]}`) {
  const out = recordTermuxActivity("TERMUX_ACTIVITY_RUN", { source: "cli" });
  console.log(JSON.stringify(out, null, 2));
}

export default Object.freeze({
  TERMUX_ACTIVITY_SPEC,
  recordTermuxActivity,
  appendTermuxActivityLedger
});

// ✓ ==========================================================================
// ✓ FOOTER   :: MONTI_ANSI_F841005 (monti_termux_activity.mjs)
// ✓ CONTAINER:: F841005WV22ZL01
// ✓ AUTHORITY:: MONTI^JOHN^CHARLES^MONTI
// ✓ POLICY   :: PRECLUDE_TAW
// ✓ ==========================================================================
EOF

node --check "$ACTIVITY_FILE"
cp -f "$ACTIVITY_FILE" "${SDCARD_DIR}/monti_termux_activity.mjs" 2>/dev/null || true

export ACTIVITY_FILE LEDGER_FILE
node --input-type=module -e '
import { pathToFileURL } from "node:url";
const mod = await import(pathToFileURL(process.env.ACTIVITY_FILE).href);
const entry = mod.recordTermuxActivity("TERMUX_ACTIVITY_PUBLISHED", {
  file: process.env.ACTIVITY_FILE,
  mirroredTo: "/sdcard/F841005WV22ZL01/monti_termux_activity.mjs"
});
mod.appendTermuxActivityLedger(process.env.LEDGER_FILE, entry);
console.log("[✓] Published Termux activity:", entry.activityDigest);
'
