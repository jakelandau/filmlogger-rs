#!/usr/bin/env bash
set -euo pipefail

script_dir="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
package_dir="$(cd "$script_dir/.." && pwd)"
repo_root="$(cd "$package_dir/../.." && pwd)"

cd "$repo_root"
cargo build -p filmlogger-rs-ffi

lib_dir="$repo_root/target/debug"
case "$(uname -s)" in
    Darwin) lib="$lib_dir/libfilmlogger_rs_ffi.dylib" ;;
    Linux) lib="$lib_dir/libfilmlogger_rs_ffi.so" ;;
    MINGW* | MSYS* | CYGWIN*) lib="$lib_dir/filmlogger_rs_ffi.dll" ;;
    *)
        echo "Unsupported host for Swift binding generation: $(uname -s)" >&2
        exit 1
        ;;
esac
if [[ ! -f "$lib" ]]; then
    echo "Missing native library: $lib" >&2
    exit 1
fi

tmp_dir="$(mktemp -d)"
trap 'rm -rf "$tmp_dir"' EXIT

cargo run -p filmlogger-rs-ffi --example bindgen -- \
    generate -l swift --no-format --crate filmlogger_rs_ffi \
    --out-dir "$tmp_dir" "$lib"

rm -f "$package_dir/Sources/FilmLoggerFFI/filmlogger_rs_ffi.swift"
rm -f "$package_dir/Sources/filmlogger_rs_ffiFFI/include/filmlogger_rs_ffiFFI.h"
mkdir -p "$package_dir/Sources/FilmLoggerFFI"
mkdir -p "$package_dir/Sources/filmlogger_rs_ffiFFI/include"
cp "$tmp_dir/filmlogger_rs_ffi.swift" \
    "$package_dir/Sources/FilmLoggerFFI/filmlogger_rs_ffi.swift"
cp "$tmp_dir/filmlogger_rs_ffiFFI.h" \
    "$package_dir/Sources/filmlogger_rs_ffiFFI/include/filmlogger_rs_ffiFFI.h"
