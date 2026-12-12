# Compose Multiplatform handoff

Status: **complete**. The migration finished; this file is retained only as a
pointer.

The client now lives in `apps/client`, the shared UI/logic is in
`apps/client/shared/src/jvmCommonMain`, and the uniffi bridge is
`crates/filmlogger-ffi`. The Tauri and legacy Android clients were removed.

See:

- `docs/KMP_MIGRATION.md` — completed migration record and architecture.
- `AGENTS.md` — authoritative commands and invariants.
- `docs/RELEASING.md` — release, signing, and updater runbook.
