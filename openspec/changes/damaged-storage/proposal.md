# Damaged storage

## Why

If the DataStore file behind automatic startup, app authorizations or added catalogs cannot be decoded, Tsuyu fails until its data is cleared; with damaged authorizations the server cannot start at all. Language and updates already restart from empty in this case.

## What Changes

- Each of these three files restarts from empty on its own when DataStore cannot decode it, through the handler already used by language and updates.
- Automatic startup is then off, every app has to ask again, and added catalogs are gone.
- An empty restart never grants access.

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `boot-persistence`: damaged automatic-startup storage means automatic startup is off.
- `client-access`: damaged authorization storage means no recorded decision.
- `compatible-app-discovery`: damaged catalog storage leaves the official source only.

## Impact

- **Code:** one argument in `PersistenceStore`, `ConsentStorage` and `CatalogStore`, and tests. No server, IPC, string or dependency change.
- **Depends on:** step 5 of `standard-libraries`, which provides `emptyOnCorruption`.

## Non-goals

- Malformed values inside a file that DataStore can decode: unchanged, not planned.
- Backup or repair, and any new screen: not planned.
- A short message about a lost setting: comes with the TV redesign.
- The ADB key, which is not a DataStore file: handled by the `damaged-adb-key` change.
