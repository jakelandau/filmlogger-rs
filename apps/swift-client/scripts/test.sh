#!/usr/bin/env bash
set -euo pipefail

script_dir="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
package_dir="$(cd "$script_dir/.." && pwd)"
repo_root="$(cd "$package_dir/../.." && pwd)"

if [[ "$(uname -s)" != "Darwin" ]]; then
    echo "The Swift package tests require macOS and Xcode." >&2
    exit 1
fi

bash "$script_dir/generate-bindings.sh"

lib_dir="$repo_root/target/debug"
cd "$package_dir"
swift test \
    -Xlinker "-L$lib_dir" \
    -Xlinker -lfilmlogger_rs_ffi \
    -Xlinker -rpath -Xlinker "$lib_dir" \
    "$@"
