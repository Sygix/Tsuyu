# Design

## Context

`StartCoordinator` verifies readiness; `TsuyuGraph` already uses `ServerShutdown` for package replacement. The manager-only `ITsuyuServer.exit()` reaches the existing shutdown hook in `ServerMain`. `RestartRunner` and `KeyRefreshRunner` currently check the automatic-start preference independently.

## Goals / Non-Goals

Keep actual liveness, configured auto-start and the intentionally stopped state distinct. Reuse authenticated shutdown and the existing process cleanup; do not launch a new ADB session to kill a server or change global settings.

## Decisions

- Store the pause separately from `enabled` in `PersistenceStore`. A missing field on an existing installation means unpaused. Commit the pause before requesting exit so a process death or replacement cannot undo the decision. Keep a committed pause if exit cannot be verified; show the pause independently from the real or unknown liveness and permit retry. If writing the pause fails, reconcile storage without sending exit. Use the same `ServerShutdown` path for replacement without recording a user pause.
- Coordinate manual stop/resume and background activation in the shared graph. Cancel and join in-flight background activation and key refresh before reporting the stop complete; gate queued work again at execution and before the side effect, even if enqueuing also checks the pause. Reuse the startup synchronization instead of starting from each UI or worker separately. Ensure work skipped under a pause cannot be replayed as a new launch after resume. Treat unreadable persisted pause as blocked for automatic work.
- Use the live, verified binder captured for the confirmation, not a later unrelated binder. Reconcile binder death and current liveness with the existing readiness checks. If the target disappears before confirmation, return to its actual state; if it dies during confirmed shutdown, reconcile against any replacement before declaring success. Persist readiness-based resume only after the explicit start succeeds. If clearing the pause fails, explain that the service may be running but automation is still paused or unverified, and allow recovery without a duplicate start.
- Keep current Home return-to-caller focus and persistence disclosures. A confirmed pause may still need an explicit start after visiting persistence settings; those settings are not a second start trigger.
- In the standalone installer, keep existing service and persistence prerequisites and coordinate the PackageInstaller commit boundary with recording the manual pause. A pre-commit pause prevents commit even if the installer previously saw a ready server; a session already committed to Android may still replace the manager. Do not hold the lifecycle gate while waiting for Android's installation or replacement result. Re-read the persisted pause on replacement, no matter what the outgoing process observed, and treat a skipped restart separately from an installer failure.

## Risks / Trade-offs

- [Lost ADB authorization while paused] → Use the existing explicit authorization flow when the user next starts; never enable debugging automatically.
- [Binder death before all owned children exit] → Check the existing shutdown hook on the reference TV before implementation; keep the existing owned-process and UserService cleanup. Acknowledge only verified shutdown with no replacement.
- [Simultaneous boot/update events] → Preserve normal event deduplication and finite budgets; make skipped work and successful startup distinguishable.

Archive after `consent-and-persistence-controls` for the established refresh and disable behavior, and after `multi-store-distribution` for its standalone `self-update` requirements. This delta retains the predecessor scenarios and adds the manual pause conditions.
