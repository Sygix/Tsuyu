# Temporary client access

## Why

An app may need access for only one task. Today users must remember to revoke a grant or give the app no access at all.

## What Changes

- Offer both an in-memory grant until Tsuyu stops and a shorter grant until the last connected client process of the access group disconnects.
- Keep the permanent grant and refusal choices. Show the effective duration in the existing access list and support immediate revocation.
- Keep normal Shizuku permission callbacks and privileged call checks for all grant durations.

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `client-access`: define temporary grant lifetime, enforcement, and presentation.
- `shizuku-api`: end daemon UserServices on connection grant expiry while preserving ordinary daemon behavior.
- `tv-navigation`: support the additional consent choices in the existing permission surface.

## Impact

Manager consent transport, server authorization and process lifecycle, permission and access UI. Builds on `consent-and-persistence-controls` and `android9-compatibility` behavior already on main; manual stop is useful for ending a session, but is not a dependency.

## Non-goals

Elapsed-time grants, foreground-only observation, new Shizuku API options and finer-than-group privileges are outside this change.
