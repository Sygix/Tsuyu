# Design

## Context

`ClientDelivery` already enumerates requested permissions using the shell-side package APIs; `ClientService.deliveryResult` records delivery failures, and live `ClientRecord` callbacks already represent authenticated attachment. `AccessViewModel` categorizes recorded decisions for a separate, mutating management flow.

## Goals / Non-Goals

Use the evidence Tsuyu already has for the current Android user. Do not add package visibility permissions, probe arbitrary apps, or introduce a history of application use.

## Decisions

- Share the existing upstream API candidate predicate and current-user enumeration, independently of consent or whether delivery has run. Use a bounded manager-only snapshot through `ServerControl`; this does not extend public Shizuku AIDL. Transfer only candidate identity, diagnostic states and data needed for display. Keep the payload within Binder limits without silently dropping eligible clients.
- Keep provider outcome and authenticated attachment as different observations. Provider calls can return without a live attachment; use only completed `attachApplication` with a current live record. A package supplied by an attaching client in a shared UID only establishes membership, not package attribution. Use package-specific status only when trusted identity data establishes it (for example a verified single-member group); otherwise present the verified shared group observation. Track evidence against installed identity and server instance. Reject late outcomes for replaced packages and superseded attempts. Retain the information the existing access failure display needs.
- Read consent as a non-mutating projection from `AccessAuthority`, sharing its effective decision semantics including temporary status when present. Do not call a getter that purges mismatched decisions. Match the current verified identity against stored and live state and leave writes, reconciliation and cleanup to existing permission operations. Report undecided for a verified identity with no matching decision, and unverified if identity lookup fails.
- Add a separate diagnostics entry and use local StateFlow presentation. Fetch on entry, explicit refresh, return to the screen or relevant live-state change, within the existing bounded I/O convention. Discard a result from a dead/replaced binder or closed screen. While the server is absent, show the existing Home startup/recovery route rather than running a privileged enumeration or showing an empty list. Navigate to existing access management for a known refusal.

## Risks / Trade-offs

- [Different providers and client SDKs attach at different times] → Verify observed evidence on the reference TV; use unknown/no confirmed connection copy instead of a conclusion the server cannot establish.
- [Package changes while details are open] → Re-resolve identity on refresh and restore focus through a stable identity; never bring forward a row from another profile or installation.
- [Overlap with temporary access implementation] → Keep diagnostics read-only, consume the existing effective decision and use the same parent head before changing both server/control files in parallel. There is no required archive order relative to that change.
