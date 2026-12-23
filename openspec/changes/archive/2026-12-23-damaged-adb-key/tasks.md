# Tasks

One PR. Tests use no sleep and no real-time deadline.

- [x] 1.1 Replace a damaged key in `AdbKeyStore.load()`, following the table in the design. Done when tests show that an undecodable, truncated or exponent-3 key is replaced once and that a second load returns the same new key. The size limit has no test: the JVM decoder also rejects those files. Rewrite the two `AdbTest` tests that expect a damaged key to be kept.
- [x] 1.2 Keep the file on any other failure. Done when tests show that the file is unchanged and the load fails for:
  - an I/O error: a key path that is a symbolic link to itself, which today's code would replace;
  - no `KeyFactory` for RSA, while a key generator stays available so that a wrong classification would replace the file. Restore the providers in `finally`.
- [x] 1.3 Share the lock between instances. Done when two instances, loading at the same time from a missing and from a damaged file, create one key and return the same public key as the file.
- [x] 1.4 Check the callers, and let `BUSY` through in `LocalAdbClient`. Done when tests starting from a damaged file, with a fake connection, show:
  - three refreshes from a damaged file use the same key; one that meets an unknown key ends as `AUTHENTICATION` with no public key sent;
  - a restart whose prompt times out (the fake throws `SocketTimeoutException` after `awaiting`, and the test `BoundedIo` yields before returning so the runner sees `AUTHORIZING`): outcome `AUTHENTICATION`, no second launch for the same event, and the same key for the next event;
  - a new key that cannot be saved: `Failure.KEY` and no connection; a full work queue gives `Failure.BUSY`.
- [x] 1.5 Reword `error_key` in the five languages: the key could not be read or saved, try again, and restart the TV if it continues. Done when no language asks for a reinstall.
- [x] 1.6 Done when `./gradlew test lint assembleRelease bundleStoreRelease` and `openspec validate --all --strict` pass.
- [x] 1.7 On a debug build in the emulator, damage the key with Tsuyu stopped, then check a manual start, a refresh, and a reboot where nobody answers. Done when each ends as specified, the number of system prompts on screen is noted for each, the other stored files are unchanged, and the result is in the PR.
- [x] 1.8 Validate a release build on the real TV: after the update, the existing key is kept and no new authorization is asked, including after a reboot. Then archive the change. Verified on the Android TV emulator with release builds, owner-approved substitute for the reference TV.
