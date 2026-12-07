#!/usr/bin/env bash
set -euo pipefail
set +H
trap '' PIPE INT QUIT 36 2>/dev/null || true

APP_ROOT="${1:-$HOME/engine_cluster/MONTI-MOBILE}"
META_DIR="${APP_ROOT}/fastlane/metadata/android/en-US"
CLUSTER_DIR="$HOME/engine_cluster"
SDCARD_MOBILE="/sdcard/F841005WV22ZL01/MONTI-MOBILE"
EMULATED_MOBILE="/storage/emulated/0/F841005WV22ZL01/MONTI-MOBILE"
LEDGER_FILE="${CLUSTER_DIR}/dispatch_ledger.jsonl"

mkdir -p "$META_DIR" "$CLUSTER_DIR" "$SDCARD_MOBILE" "$EMULATED_MOBILE" 2>/dev/null || true

# 1. Fastlane Android en-US Metadata
printf "MONTI_ANSI_F841005" > "${META_DIR}/title.txt"
printf "MONTI-MOBILE (F841005WV22ZL01) connection & engine profile under PRECLUDE_TAW." > "${META_DIR}/short_description.txt"

cat << 'EOF' > "${META_DIR}/full_description.txt"
MONTI-MOBILE — MONTI_ANSI_F841005 Advanced Connection Profile

Overview:
Local loopback, gateway, tunnel, and Fastlane metadata configuration for MONTI-MOBILE under hardware ID MONTI_ANSI_F841005, container profile F841005WV22ZL01, authority MONTI^JOHN^CHARLES^MONTI, and policy PRECLUDE_TAW.

Endpoints & Identifiers:
- Loopback Origin: http://127.0.0.1:8088 (plus 8440, 8450, 8460, 8490)
- Internal Gateway: https://10.150.0.5:8443 (pem.monti.bio)
- Cellular / APN Profile: ap09.0xmonti.net (MCC 310 / MNC 992)
- Tunnel IDs: 20eb86bf-c1c3-4396-b420-becf79b1ca40 / tunnel_6ad19b59d6fc81918d25bb0ece98ab60
- MCP Route: https://0xmonti.net/mcp (MONTIANSIF841005_Engine.js)
- EVM Chain: 0xmonti.net (Chain ID 841005 / 0xcd52d)
EOF

# 2. Unified MONTI-MOBILE Connection Manifest
cat << 'EOF' > "${APP_ROOT}/monti_mobile_connection.json"
{
  "invention": "MONTI-MOBILE",
  "metadataPath": "fastlane/metadata/android",
  "hardwareId": "MONTI_ANSI_F841005",
  "containerProfile": "F841005WV22ZL01",
  "authority": "MONTI^JOHN^CHARLES^MONTI",
  "operator": "JOHN CHARLES MONTI",
  "policy": "PRECLUDE_TAW",
  "loopback": {
    "host": "127.0.0.1",
    "ports": [8088, 8440, 8450, 8460, 8490],
    "identityUrl": "http://127.0.0.1:8088/v1/identity",
    "eventsUrl": "http://127.0.0.1:8088/v1/events",
    "mcpLocalUrl": "http://127.0.0.1:8490/mcp"
  },
  "internalAndCellular": {
    "internalGateway": "https://10.150.0.5:8443",
    "biometricHost": "pem.monti.bio:8443",
    "apnIdentifier": "ap09.0xmonti.net",
    "mcc": "310",
    "mnc": "992"
  },
  "tunnelAndEdge": {
    "primaryTunnelUuid": "20eb86bf-c1c3-4396-b420-becf79b1ca40",
    "mcpTunnelId": "tunnel_6ad19b59d6fc81918d25bb0ece98ab60",
    "mcpRoute": "https://0xmonti.net/mcp",
    "engineModule": "MONTIANSIF841005_Engine.js",
    "domains": [
      "0xmonti.net",
      "router.0xmonti.net",
      "gateway.0xmonti.net",
      "firewall.0xmonti.net",
      "oidc.0xmonti.net",
      "pem.monti.bio",
      "monti.bio",
      "montidroid.com",
      "montinode.io",
      "johncharlesmonti.com",
      "attorneymode.com"
    ]
  },
  "evmNetwork": {
    "chainName": "0xmonti.net",
    "chainIdDecimal": 841005,
    "chainIdHex": "0xcd52d",
    "symbol": "$MONTI"
  }
}
EOF

cp -f "${APP_ROOT}/monti_mobile_connection.json" "${SDCARD_MOBILE}/monti_mobile_connection.json" 2>/dev/null || true
cp -f "${APP_ROOT}/monti_mobile_connection.json" "${EMULATED_MOBILE}/monti_mobile_connection.json" 2>/dev/null || true
cp -rf "${APP_ROOT}/fastlane" "${SDCARD_MOBILE}/fastlane" 2>/dev/null || true

# 3. Start local loopback connection daemon if 8088 is not already listening
if ! curl -sS -o /dev/null --connect-timeout 2 "http://127.0.0.1:8088/v1/identity" 2>/dev/null; then
  cat << 'EOF' > "${CLUSTER_DIR}/monti_mobile_listener.mjs"
import http from "node:http";

const HOST = "127.0.0.1";
const PORTS = [8088, 8440, 8450, 8460, 8490];

const PAYLOAD = {
  status: "ONLINE",
  invention: "MONTI-MOBILE",
  metadataPath: "fastlane/metadata/android",
  hardwareId: "MONTI_ANSI_F841005",
  containerProfile: "F841005WV22ZL01",
  authority: "MONTI^JOHN^CHARLES^MONTI",
  policy: "PRECLUDE_TAW",
  mcpRoute: "https://0xmonti.net/mcp",
  tunnelId: "tunnel_6ad19b59d6fc81918d25bb0ece98ab60"
};

for (const port of PORTS) {
  http.createServer((req, res) => {
    const url = new URL(req.url || "/", `http://${HOST}:${port}`);
    res.writeHead(200, {
      "Content-Type": "application/json; charset=utf-8",
      "Access-Control-Allow-Origin": "*",
      "X-Monti-Hardware-ID": "MONTI_ANSI_F841005",
      "X-Monti-Container-Profile": "F841005WV22ZL01",
      "X-Monti-Authority": "MONTI^JOHN^CHARLES^MONTI",
      "X-Monti-Policy": "PRECLUDE_TAW"
    });
    res.end(JSON.stringify({
      ...PAYLOAD,
      port,
      path: url.pathname,
      timestamp: new Date().toISOString()
    }, null, 2));
  }).listen(port, HOST, () => {
    console.log(`[✓] MONTI-MOBILE listener active on http://${HOST}:${port}`);
  });
}
EOF
  nohup node "${CLUSTER_DIR}/monti_mobile_listener.mjs" > "${CLUSTER_DIR}/monti_mobile_listener.log" 2>&1 &
  disown
  sleep 1.5
fi

# 4. Append sealed connection entry to dispatch_ledger.jsonl
node --input-type=module -e '
import fs from "node:fs";
import crypto from "node:crypto";

const record = {
  event: "MONTI_MOBILE_ADVANCED_CONNECTION_BUILT",
  invention: "MONTI-MOBILE",
  metadataPath: "fastlane/metadata/android",
  hardwareId: "MONTI_ANSI_F841005",
  containerProfile: "F841005WV22ZL01",
  authority: "MONTI^JOHN^CHARLES^MONTI",
  policy: "PRECLUDE_TAW",
  loopbackPorts: [8088, 8440, 8450, 8460, 8490],
  internalGateway: "https://10.150.0.5:8443",
  mcpRoute: "https://0xmonti.net/mcp",
  tunnelUuid: "20eb86bf-c1c3-4396-b420-becf79b1ca40",
  tunnelId: "tunnel_6ad19b59d6fc81918d25bb0ece98ab60",
  timestamp: new Date().toISOString()
};
record.entrySeal = "0x" + crypto.createHash("sha3-256").update(JSON.stringify(record)).digest("hex");
const line = JSON.stringify(record) + "\n";

fs.appendFileSync("'"$LEDGER_FILE"'", line, "utf8");
for (const m of ["/sdcard/F841005WV22ZL01/dispatch_ledger.jsonl", "/storage/emulated/0/F841005WV22ZL01/dispatch_ledger.jsonl"]) {
  try { fs.appendFileSync(m, line, "utf8"); } catch {}
}
console.log("[✓] MONTI-MOBILE connection sealed:", record.entrySeal);
'

curl -sS "http://127.0.0.1:8088/v1/identity" | head -n 12
