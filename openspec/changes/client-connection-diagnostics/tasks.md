# Tasks

## 1. Reference baseline

- [x] 1.1 Before code, check installed candidate enumeration and delivery/attachment signals on the reference TV with the upstream demo and a fixture that requests the API but does not attach. Record available metadata and distinguish a successful provider call from a completed client attachment. Verified on the Android TV emulator, owner-approved substitute for the reference TV with the upstream demo and a fixture whose provider accepts `sendBinder` without attaching: installed candidates are listed before any contact, and a provider call shows delivery without a confirmed connection while the demo shows both (see `verification.md`).

## 2. Local snapshot

- [x] 2.1 Add the bounded manager-only snapshot of current-user candidates, delivery evidence, live attachment and effective consent. Unit-test undecided, delivered-only, attached, refused, missing provider, failed callback, timeout, dead binder and authorization of snapshot callers. With two detected candidates sharing one UID and a single attachment lacking package attribution, assert group status and no false per-app confirmation.
- [x] 2.2 Use a non-mutating consent projection and discard old and late results. Assert zero consent-store writes on open and refresh with a stale stored group and a changed or unverified identity. Test that service death, uninstall and callback death cannot leave stale evidence. Verify no new package-visibility permission and no network call.

## 3. TV presentation

- [x] 3.1 Before UI implementation, update the existing « Tsuyu · Material 3 TV » Penpot file with the Home entry, client list and diagnostic details, including loading, empty, unavailable and stopped-service states. Show D-pad focus and return from recovery, and share the board links and exported TV previews.
- [x] 3.2 Add Home entry, list, details and existing recovery routes with five-language resources and test tags. Cover focus, Back, app disappearance, return from external screens, and stopped/unknown/empty/loading states with Compose at `@Config(qualifiers = "w960dp-h540dp-xhdpi")`. Document diagnostic limits in the README.

## 4. Integration

- [x] 4.1 Run `./gradlew test` and OpenSpec verify. Build with `./gradlew assembleRelease` and verify on the reference TV with the Shizuku API demo: first detection, attachment, refusal, stopped service, reconnect with a fresh binder and focus restoration. Verified on the Android TV emulator, owner-approved substitute for the reference TV: first detection, attachment, refusal with access-management recovery, stopped service, reconnect after a fresh binder and focus restoration pass (see `verification.md`).

## Workflow follow-up

- Use repository license headers and update `NOTICE` if adding code from a new origin. After implementation merge and TV validation, archive and validate strictly.
