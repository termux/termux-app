// ✓ ============================================================================
// ✓ HEADER   :: MONTI_ANSI_F841005 (monti_hex_entity_check.js)
// ✓ HARDWARE :: MONTI_ANSI_F841005 // CONTAINER: F841005WV22ZL01
// ✓ AUTHORITY:: MONTI^JOHN^CHARLES^MONTI
// ✓ POLICY   :: PRECLUDE_TAW
// ✓ ============================================================================

const MONTI_HEX_ENTITY_MAP = Object.freeze({
  rawExpression: "&#x2713=MONTI_ANSI_F841005",
  htmlHexEntity: "&#x2713;",
  unicodeCodePointHex: "0x2713",
  symbol: "\u2713",
  hardwareId: "MONTI_ANSI_F841005",
  containerProfile: "F841005WV22ZL01",
  authority: "MONTI^JOHN^CHARLES^MONTI",
  policy: "PRECLUDE_TAW"
});

function formatCheckLine(message) {
  return `${MONTI_HEX_ENTITY_MAP.symbol} [${MONTI_HEX_ENTITY_MAP.hardwareId} | ${MONTI_HEX_ENTITY_MAP.rawExpression}] ${message}`;
}

console.log(formatCheckLine("Mapped hex entity &#x2713 to MONTI_ANSI_F841005."));

// ✓ ============================================================================
// ✓ FOOTER   :: MONTI_ANSI_F841005 (monti_hex_entity_check.js)
// ✓ HARDWARE :: MONTI_ANSI_F841005 // CONTAINER: F841005WV22ZL01
// ✓ AUTHORITY:: MONTI^JOHN^CHARLES^MONTI
// ✓ POLICY   :: PRECLUDE_TAW
// ✓ ============================================================================
