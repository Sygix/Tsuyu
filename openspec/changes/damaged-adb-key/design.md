# Design

## Context

`LocalAdbClient.use` loads the key before every connection, for the manual start, the restart after a boot or an update, the periodic refresh and the renewal. Any failure becomes `Failure.KEY`:

| Path | Today with a damaged key |
|---|---|
| Manual start | error screen asking for a reinstall; Retry fails again |
| Restart after boot or update | outcome `KEY`, no retry, Home shows the restart failure |
| Periodic refresh | `FAILED`, up to three tries per period |
| Renewal | the refresh failure stays |

Nothing deletes or rewrites the file.

## Decision

`AdbKeyStore.load()` creates a new key when the file is missing or damaged, with the code that creates the first one. In `LocalAdbClient`, a full work queue keeps its own `BUSY` failure instead of becoming a key error; nothing else changes in the callers.

| Reading the file | Result |
|---|---|
| Missing (`NoSuchFileException`) | create, as today |
| Empty or larger than 4096 bytes | damaged: create |
| `InvalidKeySpecException` when decoding the private key | damaged: create |
| Decoded, but the existing signature check returns false (exponent other than 65537) | damaged: create |
| Anything else: I/O error, `NoSuchAlgorithmException`, an exception while signing or verifying | fail with `Failure.KEY`, file untouched |

- **Reading:** use `Files.size` and `Files.readAllBytes`, which throw on an I/O error. `File.exists()` returns false and `File.length()` returns 0 in that case, so a good key could be taken for a missing or empty one.
- **Coverage:** Conscrypt 2.8.0, from the provider family Android uses, was run on a 2048-bit key with each byte altered in turn, and with the file truncated or zero-filled at regular offsets. Every case failed with `InvalidKeySpecException`, so exceptions while signing do not need to count as damage.
- **One key per process:** each call builds its own `AdbKeyStore`, so today's `@Synchronized` does not protect the file. The lock becomes shared by all instances. Otherwise a renewal and a refresh, or a load that timed out and its retry, could each create a key, and the user could authorize the one that is lost.

## Writing

The existing write is enough: a temporary file in the same folder, synced, restricted to the app, then an atomic move that replaces the target. An interruption leaves the damaged file or the complete new one. The key is returned only after the move, so a key that could not be saved is never shown to Android.

## Nobody in front of the TV

- **Periodic refresh:** it stops before sending an unknown public key, so there is no prompt. It records `AUTHORIZATION_REQUIRED`, which is not retried, and the renewal action is offered.
- **Restart after boot or update:** it sends the new public key once and waits at most 120 seconds. No answer or a refusal gives `AUTHENTICATION`, which is final for that event.
- **Next tries:** the saved key is valid, so they reuse it. This is the existing behavior for an expired authorization, with the same number of prompts.

## A new key grants nothing

Android does not know the new public key and gives it no access until the user accepts the system prompt. The old authorization stays in Android's list, without a usable private key, until it expires or is revoked.

## Risks / Trade-offs

- **[Silent replacement]** The user only sees the authorization request, with the existing guidance.
- **[Damage without a decoding error]** A key that decodes but cannot sign stays an explicit error. Accepted: replacing it could lose a good key.
- **[Power loss just after the move]** The damaged file may come back and be replaced again, with one more authorization.
