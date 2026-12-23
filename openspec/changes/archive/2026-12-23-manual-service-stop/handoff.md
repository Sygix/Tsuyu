# Implementation handoff: four user features

Planning branch: `docs/spec-user-features`. Base examined: `83d3a0a3d984e55dbaad8fe66bcbc9d3ba784ddf`.

This branch provides specifications only. After Simon authorizes implementation, use one feature branch and one worktree per change. Fetch current main first; if the planning branch has not been merged, bring the matching change's directory from the planning branch tip, including its latest task list. Then invoke the OpenSpec apply workflow for that change. Read its proposal, design, deltas and tasks. No implementation or TV verification is recorded by this handoff.

| Change | Entry point | Integration focus |
| --- | --- | --- |
| `manual-service-stop` | [Tasks](tasks.md) | Manager exit, restart/refresh gates and existing Home start route. |
| `temporary-client-access` | [Tasks](../temporary-client-access/tasks.md) | Server consent and per-UID lifecycle, permission/access screens. |
| `client-connection-diagnostics` | [Tasks](../client-connection-diagnostics/tasks.md) | Read-only client evidence and its own Home entry. |
| `compatible-app-discovery` | [Tasks](../compatible-app-discovery/tasks.md) | Independent source, cache and presentation; a separate Home entry. |

Use the reference TV baseline tasks before relying on device-specific behavior. Coordinate access to the shared TV, and run memory-intensive jobs under the VM lock. Stop or report a blocked device check if the fixture is unavailable; a waiver must be explicit. Do not mark a check complete based only on an emulator or unit tests.

The four changes have no implementation dependency on each other. Manual stop and discovery are the easiest to start independently. Temporary access and diagnostics both touch `ClientService` and manager IPC; complete the access changes first in those files or coordinate the shared boundary and rebase diagnostics before verification. Integrate the independent Home routes without moving existing entries relative to one another.

Each change updates the existing Penpot file before implementing its UI. Coordinate shared Home board edits and link each feature's updated boards and exported TV previews in its delivery report.

Before delivery, verify together that a manual stop ends temporary grants, guards automatic restart and refresh even if a committed update replaces Tsuyu, and leaves discovery available. After a successful start, diagnostics must show new live evidence and current consent. Follow existing acceptance/merge rules. Archive `consent-and-persistence-controls` before manual stop and temporary access, `android9-compatibility` before temporary access, and `multi-store-distribution` before manual stop because both change the standalone update requirements. Diagnostics and discovery add independent capabilities.

The official public discovery repository is a release dependency, not an implementation prerequisite. Use fixtures for feature work. Confirm the canonical repository and publish an evidenced first list only with the operator's authorization.
