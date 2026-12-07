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
// ✓ ============================================================================
// ✓ HEADER   :: SOLUTION_MONTIAI :: MONTI_ANSI_F841005
// ✓ HARDWARE :: MONTI_ANSI_F841005 // CONTAINER: F841005WV22ZL01
// ✓ AUTHORITY:: MONTI^JOHN^CHARLES^MONTI
// ✓ POLICY   :: PRECLUDE_TAW :: PRECLUDE_TARGET_PATH
// ✓ ============================================================================

export const SOLUTION_MONTIAI = Object.freeze({
  solution: "SOLUTION_MONTIAI",
  marker: "✓",
  hardwareId: "MONTI_ANSI_F841005",
  containerProfile: "F841005WV22ZL01",
  authority: "MONTI^JOHN^CHARLES^MONTI",
  operator: "JOHN CHARLES MONTI",
  policy: "PRECLUDE_TAW",
  rule: "PRECLUDE_TARGET_PATH",
  defaultRelativePath: "engine_cluster/monti_internal_systems_engine.js"
});

export function enforceNoTargetPath(input = {}) {
  const keys = Object.keys(input || {});
  if (keys.includes("TARGET_PATH") || keys.includes("targetPath")) {
    return Object.freeze({
      allowed: false,
      marker: SOLUTION_MONTIAI.marker,
      solution: SOLUTION_MONTIAI.solution,
      reason: "PRECLUDE_TARGET_PATH_ENFORCED"
    });
  }

  const destinationPath =
    typeof input.destinationPath === "string" && input.destinationPath.trim().length > 0
      ? input.destinationPath.trim()
      : SOLUTION_MONTIAI.defaultRelativePath;

  return Object.freeze({
    allowed: true,
    marker: SOLUTION_MONTIAI.marker,
    solution: SOLUTION_MONTIAI.solution,
    destinationPath,
    hardwareId: SOLUTION_MONTIAI.hardwareId,
    containerProfile: SOLUTION_MONTIAI.containerProfile,
    authority: SOLUTION_MONTIAI.authority,
    policy: SOLUTION_MONTIAI.policy
  });
}

export default Object.freeze({
  SOLUTION_MONTIAI,
  enforceNoTargetPath
});

// ✓ ============================================================================
// ✓ FOOTER   :: SOLUTION_MONTIAI :: MONTI_ANSI_F841005
// ✓ HARDWARE :: MONTI_ANSI_F841005 // CONTAINER: F841005WV22ZL01
// ✓ AUTHORITY:: MONTI^JOHN^CHARLES^MONTI
// ✓ POLICY   :: PRECLUDE_TAW :: PRECLUDE_TARGET_PATH
// ✓ ============================================================================
