# Damaged ADB key

## Why

If Tsuyu's stored ADB private key is damaged, every start, automatic restart and authorization refresh fails. Retrying never helps: the only way out is to clear Tsuyu's data or reinstall it, which also loses the authorizations, catalogs and settings.

## What Changes

- A damaged key is replaced by a new one the next time Tsuyu needs it. Android then asks the user to authorize debugging again, as on first use.
- A key that only could not be read this time is never replaced. This includes a case where today's code would: a file whose status cannot be read is taken for a missing one.
- The key error now only means that the key could not be read or saved. Its text offers to try again instead of asking for a reinstall.

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `local-start`: a damaged private key is replaced; an unreadable one is kept.
- `boot-persistence`: background work with a replaced key ends in the existing authorization-required state.

## Impact

- **Code:** `AdbKeyStore`, one line in `LocalAdbClient`, the `error_key` string in five languages, and tests. No change to the server, IPC or dependencies.
- **Depends on:** nothing. Independent of `damaged-storage`.

## Non-goals

- A new screen or button, a message saying that the key was replaced, and a backup of the key: not planned.
- Retrying an automatic restart after a temporary key error: unchanged, it waits for the next boot or a manual start.
- Moving the key to the Android Keystore: backlog topic 5.
