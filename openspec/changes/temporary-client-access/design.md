# Design

## Context

`ConsentRequests` validates live requests and calls `AccessAuthority`; `ClientService` uses that authority for privileged operations, responses and UID flags. `ClientRecord` holds the authenticated attaching UID/PID separately from its callback; callback death is tracked today, while `ClientDelivery` receives process death only for delivery bookkeeping. `PrivilegeLifecycle` coordinates process and UserService activity by UID.

## Goals / Non-Goals

Keep a single effective authorization read path. Leave the persisted decision schema and public Shizuku protocol intact; expose the new choices only through the authenticated manager path.

## Decisions

- Represent the explicit refusal and the three grant choices in the manager consent transport. Permanent answers keep the current store and semantics. Record temporary grants in the server only, keyed by the verified `AccessGroup` rather than a bare UID. Use the same effective answer for attach, request, permission checks, UID flag reads, forwarding, processes and UserServices. Administrative upstream entry points retain their existing wire contract; do not turn an effective temporary flag into a persisted grant on a no-op flag update.
- Tie a connection grant to completed authenticated attachments whose originating processes and callbacks are still live. The authoritative process lifetime must come from the verified attaching process identity, with a way to distinguish process instances if a PID is reused. Use the existing process observation path if reference checks establish suitable coverage; a Binder callback death can end a connection, but a live callback alone cannot keep one open. If process observation is missing or unverified, fail closed for this duration without extending the grant. Record last disconnect under the same per-UID coordination used for authorization and process creation. Track exact records so a late death cannot remove a newer connection. A reattachment from the same still-live process without a gap is distinct from a new attachment after all verified connections ended.
- Deny access before cleanup on expiry, explicit revoke or group identity invalidation. Reuse owned-process and UserService cleanup and gate pending retry, without force-stopping unrelated apps on automatic expiry. Explicit revoke keeps its existing client cleanup. Prevent an old token or a deferred cleanup from granting to, or terminating work for, a newly authorized identity. Do not retain consent based only on package name, UID or a cached attach event.
- Keep `AccessActivity` and the existing consent token. Show verified identity and refusal first; the duration step offers the shortest choice, then until Tsuyu stops, then permanent. Explain that leaving the app screen may not disconnect it. Use existing dismissal and deadline behavior across both steps. Feed the list from effective decisions and observe changes with existing lifecycle/operation updates or a bounded local change notification, never continuous polling.

## Risks / Trade-offs

- [Clients cache a granted permission] → All privileged paths enforce the current server decision, and the next attachment reflects it; explicit revoke retains existing cleanup behavior.
- [A UserService outlives its app] → Use group-level owned-resource cleanup on connection grant expiry. Test that the daemon ends in that case and survives ordinary disconnect when the grant remains effective.
- [Current base still carries implemented deltas] → Archive `consent-and-persistence-controls` and `android9-compatibility` before this change. Preserve explicit refusal behavior and the localized focus contract. Edits to the existing MIT-derived consent code keep its provenance; no new upstream code is required.
