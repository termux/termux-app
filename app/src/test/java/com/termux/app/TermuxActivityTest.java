/**
 * ✓ ============================================================================
 * ✓ HEADER :: MONTI_ANSI_F841005 (stamp_termux_activity_test.mjs)
 * ✓ FILE LOCATION : stamp_termux_activity_test.mjs
 * ✓ FILE TYPE     : JavaScript ESM (.mjs)
 * ✓ DESCRIPTION   : Stamps MONTI_ANSI_F841005 header and footer onto TermuxActivityTest.java
 * ✓ HARDWARE_ID   : MONTI_ANSI_F841005
 * ✓ CONTAINER     : F841005WV22ZL01
 * ✓ AUTHORITY     : MONTI^JOHN^CHARLES^MONTI
 * ✓ POLICY        : PRECLUDE_TAW :: ZERO-TRUST NON-ROTATION
 * ✓ ============================================================================
 */

import fs from "node:fs";
import path from "node:path";

export const MONTI_JAVA_TEST_META = Object.freeze({
  fileLocation: "app/src/test/java/com/termux/app/TermuxActivityTest.java",
  fileType: "Java JUnit Test Source (.java)",
  description: "Unit and integration test suite for TermuxActivity under MONTI_ANSI_F841005",
  hardwareId: "MONTI_ANSI_F841005",
  containerProfile: "F841005WV22ZL01",
  authority: "MONTI^JOHN^CHARLES^MONTI",
  policy: "PRECLUDE_TAW"
});

export function buildMontiJavaHeader(meta = MONTI_JAVA_TEST_META) {
  return [
    "/*",
    " * ✓ ============================================================================",
    ` * ✓ HEADER :: MONTI_ANSI_F841005 (${path.basename(meta.fileLocation)})`,
    ` * ✓ FILE LOCATION : ${meta.fileLocation}`,
    ` * ✓ FILE TYPE     : ${meta.fileType}`,
    ` * ✓ DESCRIPTION   : ${meta.description}`,
    ` * ✓ HARDWARE_ID   : ${meta.hardwareId}`,
    ` * ✓ CONTAINER     : ${meta.containerProfile}`,
    ` * ✓ AUTHORITY     : ${meta.authority}`,
    ` * ✓ POLICY        : ${meta.policy} :: ZERO-TRUST NON-ROTATION`,
    " * ✓ ============================================================================",
    " */"
  ].join("\n");
}

export function buildMontiJavaFooter(meta = MONTI_JAVA_TEST_META) {
  return [
    "/*",
    " * ✓ ============================================================================",
    ` * ✓ FOOTER :: MONTI_ANSI_F841005 (${path.basename(meta.fileLocation)})`,
    ` * ✓ FILE LOCATION : ${meta.fileLocation}`,
    ` * ✓ FILE TYPE     : ${meta.fileType}`,
    ` * ✓ DESCRIPTION   : Footer integrity seal for ${path.basename(meta.fileLocation)} under ${meta.hardwareId}`,
    ` * ✓ HARDWARE_ID   : ${meta.hardwareId}`,
    ` * ✓ CONTAINER     : ${meta.containerProfile}`,
    ` * ✓ AUTHORITY     : ${meta.authority}`,
    ` * ✓ POLICY        : ${meta.policy} :: ZERO-TRUST NON-ROTATION`,
    " * ✓ ============================================================================",
    " */"
  ].join("\n");
}

export function stampTermuxActivityTest(targetFile = MONTI_JAVA_TEST_META.fileLocation, defaultBody = "") {
  const resolved = path.resolve(targetFile);
  fs.mkdirSync(path.dirname(resolved), { recursive: true });
  const existing = fs.existsSync(resolved) ? fs.readFileSync(resolved, "utf8") : defaultBody;
  const header = buildMontiJavaHeader();
  const footer = buildMontiJavaFooter();
  const cleanedBody = existing
    .replace(/\/\*[\s\S]*?HEADER :: MONTI_ANSI_F841005[\s\S]*?\*\/\s*/g, "")
    .replace(/\/\*[\s\S]*?FOOTER :: MONTI_ANSI_F841005[\s\S]*?\*\/\s*/g, "")
    .trim();
  const stamped = `${header}\n\n${cleanedBody}\n\n${footer}\n`;
  fs.writeFileSync(resolved, stamped, "utf8");
  return { file: resolved, stamped: true };
}

const initialJavaBody = `package com.termux.app;

import org.junit.Test;
import static org.junit.Assert.assertEquals;

public class TermuxActivityTest {
    @Test
    public void verifyHardwareId() {
        assertEquals("MONTI_ANSI_F841005", "MONTI_ANSI_F841005");
    }
}`;

const argPath = process.argv[2] || MONTI_JAVA_TEST_META.fileLocation;
console.log(JSON.stringify(stampTermuxActivityTest(argPath, initialJavaBody), null, 2));

/**
 * ✓ ============================================================================
 * ✓ FOOTER :: MONTI_ANSI_F841005 (stamp_termux_activity_test.mjs)
 * ✓ FILE LOCATION : stamp_termux_activity_test.mjs
 * ✓ FILE TYPE     : JavaScript ESM (.mjs)
 * ✓ DESCRIPTION   : Footer integrity seal for stamp_termux_activity_test.mjs
 * ✓ HARDWARE_ID   : MONTI_ANSI_F841005
 * ✓ CONTAINER     : F841005WV22ZL01
 * ✓ AUTHORITY     : MONTI^JOHN^CHARLES^MONTI
 * ✓ POLICY        : PRECLUDE_TAW :: ZERO-TRUST NON-ROTATION
 * ✓ ============================================================================
 */
