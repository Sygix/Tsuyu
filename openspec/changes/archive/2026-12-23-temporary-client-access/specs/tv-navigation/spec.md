## MODIFIED Requirements

### Requirement: Centered permission surface and grouped access rows
Permission requests SHALL use a centered distinct surface containing verified identity, access explanation and horizontal refusal/duration actions. The duration screen SHALL show all three choices in a vertical action list. « Accès des applications » SHALL group each identity set, textual status and single visible action in one row surface. These compositions SHALL preserve `client-access` semantics and the Remote focus contract.

#### Scenario: Live request succeeds
- **WHEN** a live client calls `Shizuku.requestPermission(requestCode)` and the user chooses a grant duration
- **THEN** the verified identity and any shared group are visible before consent; the matching callback receives PERMISSION_GRANTED and `checkSelfPermission()` observes the grant under `client-access`

#### Scenario: Refusal and remote navigation
- **WHEN** the request opens and the user navigates or refuses
- **THEN** Refuser initially holds focus, left/right reaches only the opposite action without wrapping, up/down stays within the decision, and refusal or Back returns to the caller with PERMISSION_DENIED

#### Scenario: Duration choice and return
- **WHEN** the user opens duration selection, navigates its edges or returns from it
- **THEN** the shortest duration is initially focused, followed by the duration until Tsuyu stops and the permanent choice; up/down does not wrap, left/right stays within the list, Back restores focus to « Choisir la durée », and an invalidated screen follows the missing-request rule

#### Scenario: Missing request or unavailable service
- **WHEN** the client disappears or the service/request cannot be resolved
- **THEN** no authorizing action remains usable; dismissal returns to the caller or a non-authorizing recovery action receives focus

#### Scenario: Expired request
- **WHEN** the existing pending-request deadline expires
- **THEN** the surface stops accepting confirmation, the surviving client receives denial, and no late activation grants access

#### Scenario: Consent after reboot
- **WHEN** the server restarts after a TV reboot
- **THEN** no old permission surface can confirm a pre-reboot request and `checkSelfPermission()` reflects only the persisted matching decision after reattachment

#### Scenario: List navigation and revocation
- **WHEN** the list opens, the user revokes or resets a group or the focused row disappears
- **THEN** the first row action initially holds focus, up/down follows visible rows without wrapping, left/right cannot leave its action, Back returns home to the list entry, and removal selects next row, previous row or return in that order; revoked clients observe denial and reset clients stay denied until a new request under `client-access`

#### Scenario: Empty loading or incomplete list operation
- **WHEN** the list is empty, loading, unavailable or has an incomplete revoke or reset
- **THEN** a readable state replaces any misleading success, the existing return/retry action remains reachable, and retry of incomplete cleanup remains a revoke retry rather than a simple refresh
