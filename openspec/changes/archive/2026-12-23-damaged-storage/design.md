# Design

## Context

All three files belong to Tsuyu's app process. The server never opens one: it reads and writes authorizations through `ManagerProvider`.

| File | Today when it cannot be decoded |
|---|---|
| `persistence` | the policy is unreadable: nothing starts automatically, and setup cannot be completed or automatic startup turned off |
| `consent` | the authorization read fails, so the server exits during startup |
| `discovery` | Discover shows its storage error, and retrying fails again |

## Decision

Pass `corruptionHandler = emptyOnCorruption` to the three `preferencesDataStore` declarations. Nothing else changes.

- **One file at a time:** each store has its own file, and the handler only replaces the file it was called for.
- **No loop:** the empty content is written back, so the next read is normal. If that write fails, the read fails as today and is tried again at the next access.
- **Other failures:** a file that cannot be opened, or a timeout, does not call the handler. When decoding fails, DataStore reads the file once more before replacing it, so a single failed read loses nothing.

## An empty file grants nothing

- **Authorizations:** the server treats a missing decision as not allowed and checks it on every privileged operation. Refusals are lost too, so a refused app can ask again; only the user's answer grants access.
- **Automatic startup:** the default is off. A manual stop is forgotten with the rest, but every automatic path first requires automatic startup to be on, including work already queued. The periodic key refresh stays scheduled after the reset and does nothing until automatic startup is enabled, which replaces it, or disabled, which cancels it.
- **Catalogs:** they carry no permission.

## Risks / Trade-offs

- **[Read error taken for damage]** DataStore also reports an I/O error in the middle of a read as corruption. If the second read fails too, the file is reset. Accepted: storage that fails twice in a row is treated as damaged, as for language and updates.
- **[Silent reset]** The user is not told until the TV redesign adds a short message. The setup screen, the new access requests and the missing sources show the result.
