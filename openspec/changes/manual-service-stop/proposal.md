# Manual service stop

## Why

Users can start the service or disable automatic startup, but cannot end a running service from the remote. An intentional stop should stay in effect until the user chooses to start again.

## What Changes

- Add a confirmed stop action on Home and show a verified stopped state with a start action.
- Persist a manual stop across reboot and app replacement; suspend automatic restart and background ADB authorization refresh until a successful explicit start.
- Keep the configured automatic-start preference, ADB key, system debugging settings and durable client decisions intact.

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `local-start`: manual stop, shutdown verification and Home recovery.
- `boot-persistence`: gate automatic activation during an intentional stop.
- `self-update`: honor manual stop before installer commit and when deciding whether to restart after standalone replacement.

## Impact

Manager-only shutdown, startup coordination, persistence workers, the standalone installer, Home and persistence status. Builds on the behavior already shipped by `consent-and-persistence-controls` and `multi-store-distribution`. Archive this change after both to retain their requirements; there is no implementation dependency on the other new feature changes.

## Non-goals

Scheduling the service, changing USB debugging, and modifying client consent policy are outside this change.
