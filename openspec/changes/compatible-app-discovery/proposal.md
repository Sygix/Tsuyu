# Compatible app discovery

## Why

Users setting up Tsuyu need a short, TV-usable list of things they can do with it. Maintaining that list outside the APK lets compatibility information change independently of Tsuyu releases.

## What Changes

- Add a discovery screen with one official source in a dedicated public GitHub repository and optional user-added public GitHub repositories.
- List TV-usable Tsuyu or Shizuku clients with an app summary, one primary category and the source of the compatibility claim. Retain the last valid list from each source for offline use.
- Offer distinct actions to open the official page on the TV or show its QR code. Discovery does not install apps or give them access.

## Capabilities

### New Capabilities

- `compatible-app-discovery`: source management, list refresh, attribution, and official links.

### Modified Capabilities

None.

## Impact

Home, ordinary manager-side HTTPS and local storage, external intents and QR rendering in both builds. A canonical official feed must be published before release; a fixture feed can be used to implement and test the reader. No dependency on the other new changes.

## Non-goals

APK downloads or installation, app-supplied actions, automatic discovery of network repositories, and changes to either distribution channel are outside this change.
