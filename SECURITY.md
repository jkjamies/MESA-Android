# Security Policy

## Supported versions

MESA-Android is pre-1.0. Only the latest released version receives fixes.

| Version | Supported |
|:---|:---|
| latest release | ✅ |
| older releases | ❌ |

## Reporting a vulnerability

Please report suspected vulnerabilities privately via
[GitHub Security Advisories](https://github.com/jkjamies/MESA-Android/security/advisories/new)
rather than opening a public issue.

Include the affected library (`trapeze`, `trapeze-navigation`, `strata`, `trapeze-test`, or
`mesa-bom`), version, what an attacker can achieve, and a reproduction if you have one. You can
expect an initial response within 7 days.

## Scope

MESA-Android is a UI-architecture and business-logic library suite for Kotlin Multiplatform and
Compose. It performs no networking, no cryptography, and no authentication. The most likely
findings are state/navigation isolation bugs, saved-state leaks, R8/keep-rule issues, or
concurrency bugs in `strata` — those are in scope and welcome.

Out of scope:

- Issues in the sample `app/` or `features/` modules that do not also affect the published
  libraries. The sample is illustrative and is not intended for production use.
- Anything requiring push access to `main`.

## Notes for adopters

- **Transient messages (`TrapezeMessage`):** `TrapezeMessage` requires an explicit user-facing
  `message: String` and takes an optional `cause: Throwable?` for logging/diagnostics only.
  Never pipe `throwable.message` or stack traces into `message` — exception text routinely carries
  request URLs, query parameters, SQL fragments, or file paths.
- **Saved state (`Parcelable` / `rememberSaveable`):** On Android, `TrapezeScreen` and
  `TrapezeNavigationResult` implement `Parcelable` and are persisted across process death in the
  saved-state `Bundle`. Do not store secrets, tokens, or unencrypted PII in screens, navigation
  results, or `rememberSaveable` state.
- **External inputs:** Validate parameters received from Android `Intent` extras or deep links
  before constructing a `TrapezeScreen` or passing data to interactors.
- **Backup rules:** Review `android:allowBackup`, `data_extraction_rules.xml`, and
  `backup_rules.xml` in your app to exclude sensitive local stores from cloud backup and device
  transfer.
