# Design

The decisions were made in `multi-store-distribution` and still apply. Its archived `design.md` covers signing, reproducibility, package visibility and store delivery; its `handoff.md` gives the publication steps for each store and the community test protocol.

## Decisions

- **One change for both stores.** They share the store APK, the listing text and the evidence. Each channel still advances alone and has its own row in the « Availability » table.
- **Delivered behavior stays in the current specs.** A check here that finds a defect in the delivered variants is fixed in its own change.

## Risks / Trade-offs

- **[Some migration cases were only checked by unit tests]** → group 2 runs them on the emulator before any store submission.
- **[Store policies change]** → task 1.1 checks them again before the materials are written.
