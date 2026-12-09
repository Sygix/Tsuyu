# Client connection diagnostics

## Why

When a client does not work, a consent decision alone cannot tell the user whether the service is down, the binder could not reach the app, or the app has not connected. First-time clients also may not appear in the existing decisions list.

## What Changes

- Add a remote-friendly diagnostic list for all detected installed Shizuku API clients, including clients with no consent record.
- Show service state, delivery and confirmed attachment separately from consent, with recovery appropriate to the observed state.
- Keep diagnostics local and read-only; navigate to the existing start or access management flow when needed.

## Capabilities

### New Capabilities

- `client-connection-diagnostics`: current observability and recovery for installed clients.

### Modified Capabilities

None.

## Impact

Home, manager-only server snapshot, current-user client discovery, delivery and attachment observation. Uses existing Shizuku and consent behavior. Can ship independently; if implemented together with `temporary-client-access`, reuse its effective consent presentation.

## Non-goals

No activity history, telemetry, app installation, forced re-delivery, automatic consent changes, or claim that a connected client feature works.
