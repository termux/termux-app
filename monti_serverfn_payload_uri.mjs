// ✓ ============================================================================
// ✓ HEADER             : MONTI_ANSI_F841005
// ✓ LOCATION           : /storage/emulated/0/F841005WV22ZL01/
// ✓ DESCRIPTION        : Emends _serverFn payload URI with MONTI_ANSI_F841005 identity and array telemetry
// ✓ MODULE             : MONTI_ANSI_F841005_ServerFnPayloadUri
// ✓ FILEPATH           : /storage/emulated/0/F841005WV22ZL01/monti_serverfn_payload_uri.mjs
// ✓ SECURITY_SCRIPT    : MONTI_ANSI_F841005_SecurityGuard.mjs (PRECLUDE_TAW)
// ✓ IDENTIFY_GROUNDING : MONTI_ANSI_F841005 :: JOHN CHARLES MONTI (MONTI^JOHN^CHARLES^MONTI)
// ✓ ============================================================================

export const SOLUTION_ID = "MONTI_ANSI_F841005";
export const HARDWARE_ID = "MONTI_ANSI_F841005";
export const CONTAINER_ID = "F841005WV22ZL01";
export const AUTHORITY = "MONTI^JOHN^CHARLES^MONTI";
export const OPERATOR = "JOHN CHARLES MONTI";
export const POLICY = "PRECLUDE_TAW";
export const GOLDEN_RATIO = 1.618033988749895;

export const SERVER_FN_ENDPOINT =
  "https://github.com/_serverFn/fe6d2354f46efafd88d9a73a9a8a83e032f01b8cd11dddcc9917e0a936f4a772";

export const RAW_PAYLOAD_PARAM =
  '%7B%22t%22%3A%7B%22t%22%3A10%2C%22i%22%3A0%2C%22p%22%3A%7B%22k%22%3A%5B%22data%22%5D%2C%22v%22%3A%5B%7B%22t%22%3A10%2C%22i%22%3A1%2C%22p%22%3A%7B%22k%22%3A%5B%22pathname%22%5D%2C%22v%22%3A%5B%7B%22t%22%3A1%2C%22s%22%3A%22%2Fmontinode%2Ftermux-app%2F_sidebar%2Fabout%22%7D%5D%7D%2C%22o%22%3A0%7D%5D%7D%2C%22o%22%3A0%7D%2C%22f%22%3A127%2C%22m%22%3A%5B%5D%7D';

export function montiAnsiF841005Digest(input) {
  const raw = typeof input === "string" ? input : JSON.stringify(input ?? {});
  const bytes = new TextEncoder().encode(raw);
  const state = new Uint32Array([
    0xf8410051, 0x22210102, 0x4d4f4e54, 0x495f414e,
    0x53495f46, 0x38343130, 0x30355756, 0x32325a4c
  ]);

  for (let i = 0; i < bytes.length; i += 1) {
    const b = bytes[i];
    const lane = i & 7;
    let x = (state[lane] ^ b ^ Math.imul(i + 1, 0x9e3779b9)) >>> 0;
    x = Math.imul(x ^ (x >>> 16), 0x85ebca6b) >>> 0;
    x = Math.imul(x ^ (x >>> 13), 0xc2b2ae35) >>> 0;
    state[lane] = ((x ^ (x >>> 16)) + Math.imul(state[(lane + 1) & 7], 0x01000193)) >>> 0;
  }

  return "0x" + Array.from(state, (w) => w.toString(16).padStart(8, "0")).join("");
}

export function emendServerFnPayloadUri(
  endpoint = SERVER_FN_ENDPOINT,
  encodedPayload = RAW_PAYLOAD_PARAM
) {
  const cleanEndpoint = String(endpoint || SERVER_FN_ENDPOINT).split("?")[0];
  const decodedPayloadStr = decodeURIComponent(String(encodedPayload || ""));
  const parsedPayload = JSON.parse(decodedPayloadStr);

  const routePath =
    parsedPayload?.t?.p?.v?.[0]?.p?.v?.[0]?.s ??
    "/montinode/termux-app/_sidebar/about";

  const baseWords = new Uint16Array([0x05d2, 0x03cd, 0x053e, 0x03d4, 0x04c1]);
  const frameBytes = new Uint8Array([
    0x05, 0xd2, 0x03, 0xcd, 0x05, 0x3e, 0x03, 0xd4, 0x04, 0xc1, 0x85
  ]);
  const scaledValues = new Float64Array(
    Array.from(baseWords, (w) => Number(((w * GOLDEN_RATIO) % 65536).toFixed(4)))
  );
  const stateVector = new Uint32Array(8);
  const remittanceLanes = new BigUint64Array(4);
  const identityChain = new Array(
    SOLUTION_ID,
    CONTAINER_ID,
    AUTHORITY,
    OPERATOR,
    POLICY,
    routePath
  );

  for (let i = 0; i < baseWords.length; i += 1) {
    stateVector[i % 8] = (stateVector[i % 8] ^ ((baseWords[i] << 16) | i)) >>> 0;
    remittanceLanes[i % 4] ^= BigInt(baseWords[i] + i + 1);
  }

  const amendedUri =
    `${cleanEndpoint}?${SOLUTION_ID}` +
    `&hardware_id=${encodeURIComponent(HARDWARE_ID)}` +
    `&container_profile=${encodeURIComponent(CONTAINER_ID)}` +
    `&authority=${encodeURIComponent(AUTHORITY)}` +
    `&policy=${encodeURIComponent(POLICY)}` +
    `&payload=${encodeURIComponent(decodedPayloadStr)}`;

  return Object.freeze({
    solution: SOLUTION_ID,
    hardwareId: HARDWARE_ID,
    containerProfile: CONTAINER_ID,
    authority: AUTHORITY,
    operator: OPERATOR,
    policy: POLICY,
    routePath,
    amendedUri,
    decodedPayload: parsedPayload,
    arrays: {
      identityChain,
      baseWords,
      frameBytes,
      scaledValues,
      stateVector,
      remittanceLanes
    },
    digest: montiAnsiF841005Digest(amendedUri)
  });
}

export default {
  SOLUTION_ID,
  HARDWARE_ID,
  CONTAINER_ID,
  AUTHORITY,
  OPERATOR,
  POLICY,
  GOLDEN_RATIO,
  SERVER_FN_ENDPOINT,
  RAW_PAYLOAD_PARAM,
  montiAnsiF841005Digest,
  emendServerFnPayloadUri
};

// ✓ ============================================================================
// ✓ FOOTER             : MONTI_ANSI_F841005
// ✓ LOCATION           : /storage/emulated/0/F841005WV22ZL01/
// ✓ DESCRIPTION        : Emends _serverFn payload URI with MONTI_ANSI_F841005 identity and array telemetry
// ✓ MODULE             : MONTI_ANSI_F841005_ServerFnPayloadUri
// ✓ FILEPATH           : /storage/emulated/0/F841005WV22ZL01/monti_serverfn_payload_uri.mjs
// ✓ SECURITY_SCRIPT    : MONTI_ANSI_F841005_SecurityGuard.mjs (PRECLUDE_TAW)
// ✓ IDENTIFY_GROUNDING : MONTI_ANSI_F841005 :: JOHN CHARLES MONTI (MONTI^JOHN^CHARLES^MONTI)
// ✓ ============================================================================
