# FilmLoggerKit (Swift foundations)

Preemptive Swift package for a future macOS/iOS/iPadOS FilmLogger client. There
is no SwiftUI app yet. The package proves the shared Rust core and UniFFI
surface are usable from Swift before UI work starts.

## Layout

- `Sources/FilmLoggerFFI` — generated UniFFI Swift bindings (gitignored)
- `Sources/filmlogger_rs_ffiFFI` — generated UniFFI C header (gitignored) and
  the C target that exposes it to Swift
- `Sources/FilmLoggerKit` — async wrapper around the blocking `Logger` facade,
  home-format catalog grouping, and badge helpers
- `Tests/FilmLoggerKitTests` — format round-trip checks and an empty-library
  open/export smoke test

## Generate bindings

The bindings are build output, not checked-in source:

```sh
bash apps/swift-client/scripts/generate-bindings.sh
```

The script builds the host `filmlogger-rs-ffi` library and runs the `bindgen`
example with `-l swift`. It works on macOS, Linux, and Git Bash on Windows.

## Run the smoke tests

Requires macOS with Xcode/Swift 5.9 or newer:

```sh
bash apps/swift-client/scripts/test.sh
```

The script generates bindings and runs `swift test`, linking the host debug
`libfilmlogger_rs_ffi.dylib`. Set `TMDB_API_KEY` before running to exercise the
database open/export test; without a compiled key that test skips, while the
format/badge tests still run.

The `Rust core (macos)` CI job runs this package plus iOS-target `cargo check`s
(`aarch64-apple-ios` and `aarch64-apple-ios-sim`) on every CI run.

## Not yet included

- SwiftUI app targets or screens
- platform database/cache path selection
- file import/export pickers, update installation, signing, notarization, or
  packaging
