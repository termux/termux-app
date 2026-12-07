// ==============================================================================
// HEADER               : MONTI_ANSI_F841005
// FILENAME             : monti_f841005_semg_142hz_proto.mjs
// FILELOCATION         : /data/data/com.termux/files/home/engine_cluster/prototypes/monti_f841005_semg_142hz_proto.mjs
// FileDescription      : Designs a 142 Hz biquad bandpass filter and flags microvolt burst thresholds for sEMG telemetry
// DirectoryName        : prototypes
// DirectoryDescription : Local Termux prototype workspace for MONTI_ANSI_F841005 hardware/protocol verification modules
// HOSTNAME             : gateway.0xmonti.net
// URI                  : https://github.com/montinode/termux-app/commit/30907c43ce5a47935e38eab75a8c872532b00f5b?ID=MONTI_ANSI_F841005
// ==============================================================================

export const SEMG_PROTO_CONFIG = Object.freeze({
  id: "MONTI_ANSI_F841005",
  commit: "30907c43ce5a47935e38eab75a8c872532b00f5b",
  containerProfile: "F841005WV22ZL01",
  policy: "PRECLUDE_TAW",
  hostname: "gateway.0xmonti.net",
  uri: "https://github.com/montinode/termux-app/commit/30907c43ce5a47935e38eab75a8c872532b00f5b?ID=MONTI_ANSI_F841005",
  sampleRateHz: 1000,
  centerFreqHz: 142,
  bandwidthHz: 24,
  burstThresholdUv: 950,
  goldenRatio: 1.618033988749895
});

export function designBiquadBandpass(fs, f0, q) {
  const w0 = (2 * Math.PI * f0) / fs;
  const alpha = Math.sin(w0) / (2 * q);
  const b0 = alpha;
  const b1 = 0;
  const b2 = -alpha;
  const a0 = 1 + alpha;
  const a1 = -2 * Math.cos(w0);
  const a2 = 1 - alpha;
  return new Float64Array([b0 / a0, b1 / a0, b2 / a0, a1 / a0, a2 / a0]);
}

export function filterSemgSamples(samplesUv = []) {
  const input = Float64Array.from(samplesUv, (v) => Number(v) || 0);
  const coeffs = designBiquadBandpass(
    SEMG_PROTO_CONFIG.sampleRateHz,
    SEMG_PROTO_CONFIG.centerFreqHz,
    SEMG_PROTO_CONFIG.centerFreqHz / SEMG_PROTO_CONFIG.bandwidthHz
  );
  const [b0, b1, b2, a1, a2] = coeffs;
  const filtered = new Float64Array(input.length);
  const burstFlags = new Uint8Array(input.length);

  let x1 = 0, x2 = 0, y1 = 0, y2 = 0;
  for (let i = 0; i < input.length; i += 1) {
    const x0 = input[i];
    const y0 = b0 * x0 + b1 * x1 + b2 * x2 - a1 * y1 - a2 * y2;
    x2 = x1; x1 = x0;
    y2 = y1; y1 = y0;
    filtered[i] = Number(y0.toFixed(4));
    burstFlags[i] = Math.abs(y0) >= SEMG_PROTO_CONFIG.burstThresholdUv ? 1 : 0;
  }

  return Object.freeze({
    id: SEMG_PROTO_CONFIG.id,
    commit: SEMG_PROTO_CONFIG.commit,
    policy: SEMG_PROTO_CONFIG.policy,
    hostname: SEMG_PROTO_CONFIG.hostname,
    uri: SEMG_PROTO_CONFIG.uri,
    coeffs,
    filtered,
    burstFlags,
    burstCount: burstFlags.reduce((acc, v) => acc + v, 0)
  });
}

// ==============================================================================
// FOOTER               : MONTI_ANSI_F841005
// FILENAME             : monti_f841005_semg_142hz_proto.mjs
// FILELOCATION         : /data/data/com.termux/files/home/engine_cluster/prototypes/monti_f841005_semg_142hz_proto.mjs
// FileDescription      : Designs a 142 Hz biquad bandpass filter and flags microvolt burst thresholds for sEMG telemetry
// DirectoryName        : prototypes
// DirectoryDescription : Local Termux prototype workspace for MONTI_ANSI_F841005 hardware/protocol verification modules
// HOSTNAME             : gateway.0xmonti.net
// URI                  : https://github.com/montinode/termux-app/commit/30907c43ce5a47935e38eab75a8c872532b00f5b?ID=MONTI_ANSI_F841005
// ==============================================================================
