# Security Policy — `montinode/termux-app`

## Scope & Workspace Identifiers

This security policy applies to `montinode/termux-app` and related workspace configurations tracked under:

* **Hardware ID Anchor:** `MONTI_ANSI_F841005`
* **Container Profile:** `F841005WV22ZL01`
* **Authority Root:** `MONTI^JOHN^CHARLES^MONTI`
* **Operator:** `JOHN CHARLES MONTI`
* **Policy Directive:** `PRECLUDE_TAW`
* **Gateway & Portal Routers:** `0xmonti.net`, `gateway.0xmonti.net`, `montinode.io`, `montidroid.com`

These identifiers serve as configuration, routing, and documentation labels within the project and do not constitute formal legal advice, judicial authority, or statutory enforcement on their own[cite: 1, 20].

## Reporting a Vulnerability

Please do not open public GitHub issues for security vulnerabilities, exposed credentials, or sensitive configuration flaws.

* **Reporting Channels:** Submit details via `https://attorneymode.com` or `security@montidroid.com`[cite: 1]
* **Required Details:** Include the affected file path or route, commit or version identifier, clear reproduction steps, and potential impact
* **Redaction:** Strip secrets, private keys, tokens, credentials, and personal data before sharing reports[cite: 1]

## Security & Operational Controls

* **Secret & Key Management:** Keep API keys, signing keys, and credentials out of committed repository files and logs; rotate exposed credentials immediately and store secrets in protected environment variables or secret stores[cite: 1, 27]
* **Ingress & Request Validation:** Enforce strict allowlisting, explicit parameter/header checks, and replay/signature verification on exposed endpoints rather than relying on implicit trust or unverified headers[cite: 1, 20, 27]
* **Storage & Audit Logging:** Keep runtime and ledger data inside writable app-private or container paths (such as `$HOME/engine_cluster` or `/storage/emulated/0/F841005WV22ZL01`) and record hash-chained metadata/digests in append-only logs (such as `dispatch_ledger.jsonl`) without persisting raw secrets[cite: 1, 20, 25, 27]
* **Applicable Laws & Standards:** Operators are responsible for complying with applicable laws, regulations, and platform terms (such as 18 U.S.C. §§ 1030/2511, 45 CFR § 164.312, 47 CFR Part 15, and 47 U.S.C. § 227 where applicable)[cite: 1, 11, 20]
