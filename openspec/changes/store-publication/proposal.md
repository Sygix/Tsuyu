# Proposal

## Why

`multi-store-distribution` delivered the two builds, their migration rules and the signed release. Publishing on Google Play and F-Droid, the community test protocol and part of the runtime checks were never started or finished. Keeping them in that change blocks its delivered requirements, and the changes that build on them, from reaching the current specs.

## What Changes

- Move the unfinished requirements and tasks of `multi-store-distribution` here, without changing what they ask for.
- Publish the store build on Google Play and F-Droid once the inputs and authorizations exist.
- Add the community test protocol, the compatibility matrix and the « Availability » table to the public documentation.
- Finish the runtime checks of the delivered variants: migrations with pending updater work, replacement with a busy client, split delivery and the failure cases of the release workflows.

No application behavior changes.

## Capabilities

### New Capabilities

- `device-validation`: repeatable compatibility reports, evidence review and public support status.

### Modified Capabilities

- `release-distribution`: adds store-delivered runtime equivalence, developer-signed F-Droid delivery and store publication readiness.

## Impact

Public documentation, issue template, store metadata, the F-Droid recipe and tests. No server or app code is expected to change.

- **Depends on:** `multi-store-distribution`, archived first because it creates `release-distribution`.

## Non-goals

- Automatic submission to store consoles, and any guarantee of store approval.
- Amazon Appstore, which stays in `openspec/backlog.md`.
- Returning package visibility through the shell server if Play refuses QUERY_ALL_PACKAGES. That fallback needs its own change.

## Open questions

- Play account eligibility and any existing signing enrollment, the public location of the privacy page and the contact shown in the listings. Each one blocks its publication step only.
