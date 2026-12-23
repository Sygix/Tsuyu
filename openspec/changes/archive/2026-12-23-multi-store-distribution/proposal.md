# Proposal

## Why

Tsuyu needs store-managed distribution alongside its existing GitHub updater. A build that cannot update itself, coherent signed artifacts and safe upgrades between channels are the base that store publication needs.

## What Changes

- Introduce `store` and `standalone` distribution variants; exclude the internal updater and its privileged installer from store builds.
- Publish `tsuyu-X.Y.Z-standalone.apk` and `tsuyu-X.Y.Z-store.apk` on GitHub. Retain the standalone alias `tsuyu.apk` in 0.5.0 as a bridge for older updaters. Build `tsuyu-X.Y.Z-store.aab` independently on configured release tags or manual request. All artifacts carry the version of one committed version file.
- Replace the tag-supplied version variable with a committed version file (versionName and versionCode) read by the build. A bump commit precedes each tag, the release job refuses a tag that does not match the file, and F-Droid detects new versions from it.
- Make release builds without signing inputs truly unsigned instead of debug-signed. Sign the two APKs with the existing release key and the Play bundle with a separate upload key; publication fails when either identity is missing or swapped.
- Preserve app data across compatible-signature upgrades and prevent a previously scheduled standalone updater from running after migration to store. Store-side cleanup is silent, retried at every process start and logged on failure.
- Reset automatic updating to off when a standalone build finds it was replaced outside its own updater, which covers a return from a store build and a manual installation.
- Accept that Google Play may replace an installation made from the GitHub APK with its store build at a later version; document it in the README, with no in-app notice.

Store publication, reproducible F-Droid delivery and community evidence were planned here and moved to `store-publication`. The design and the handoff still describe them, and that change refers to them.

## Capabilities

### New Capabilities

- `release-distribution`: build variants, artifacts, version source, signing, migration and release publication contracts.

### Modified Capabilities

- `self-update`: scope the existing updater requirements to standalone builds and remove their UI/work/installation capability from store builds through the distribution contract.

The existing `tv-navigation`, `local-start`, `boot-persistence`, `client-access` and `shizuku-api` contracts are preserved and referenced, not duplicated. Store builds keep every persistence control, including those added by `consent-and-persistence-controls`.

## Impact

App/server source sets, composition root, home navigation, manager IPC implementation, updater scheduling/storage, manifest, Gradle packaging and version source, release/test CI and its production secrets. The README and the release runbook are updated. This change adds no user-visible string.

## Dependencies and order

Depends on `android9-compatibility`, which must be implemented and archived first. This change does not modify its baseline or caller-return requirements. It refers to the persistence controls of the open `consent-and-persistence-controls` change without modifying its requirements. Archive order: `consent-and-persistence-controls`, then `android9-compatibility`, then `multi-store-distribution`. The proposals can be reviewed together; their implementations remain ordered.

## Non-goals

Publishing on a store and collecting community evidence belong to `store-publication`. Automatic submission to store consoles, a new privileged-start mechanism, data export between incompatible signatures and guarantees of store approval are outside this change. Future store automation or additional device-start methods require separate scope. Current same-signature restart and Shizuku consent semantics remain owned by their existing capabilities.

Amazon Appstore publication is postponed: it is no part of this change, and `openspec/backlog.md` records the evidence and what would reopen it. Returning package-visibility data through the shell server, the planned fallback if Play refuses QUERY_ALL_PACKAGES, is described in the design and is not implemented here.
