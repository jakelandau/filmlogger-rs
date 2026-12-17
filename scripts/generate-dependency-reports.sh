#!/usr/bin/env bash
# Generate Rust and Gradle dependency/license reports for release maintenance.
set -euo pipefail

script_dir="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
repo_root="$(cd "$script_dir/.." && pwd)"

out_arg="${1:-build/reports/third-party}"
case "$out_arg" in
    /* | [A-Za-z]:*)
        out_dir="$out_arg"
        ;;
    *)
        out_dir="$repo_root/$out_arg"
        ;;
esac
mkdir -p "$out_dir"

python_bin="${PYTHON:-}"
if [[ -z "$python_bin" ]]; then
    if command -v python3 >/dev/null 2>&1; then
        python_bin="python3"
    else
        python_bin="python"
    fi
fi

cd "$repo_root"

echo "Generating Rust dependency metadata..."
cargo metadata --format-version 1 --locked > "$out_dir/cargo-metadata.json"
cargo tree --workspace --locked --edges normal,build > "$out_dir/cargo-tree.txt"

"$python_bin" - "$out_dir/cargo-metadata.json" "$out_dir/rust-licenses.tsv" <<'PY'
import json
import sys

with open(sys.argv[1], encoding="utf-8") as metadata_file:
    metadata = json.load(metadata_file)

rows = sorted(
    {
        (package["name"], package["version"], package.get("license") or "UNKNOWN")
        for package in metadata["packages"]
    }
)
with open(sys.argv[2], "w", encoding="utf-8", newline="") as report:
    report.write("name\tversion\tlicense\n")
    for name, version, license_name in rows:
        report.write(f"{name}\t{version}\t{license_name}\n")
PY

echo "Generating Gradle dependency reports..."
gradle_args=(
    :desktopApp:dependencies --configuration runtimeClasspath
    :androidApp:dependencies --configuration releaseRuntimeClasspath
    --console=plain
)
(
    cd "$repo_root/apps/client"
    if command -v cmd.exe >/dev/null 2>&1; then
        cmd.exe /c "gradlew.bat ${gradle_args[*]}"
    else
        # The wrapper is committed without the execute bit; use bash on POSIX.
        bash ./gradlew "${gradle_args[@]}"
    fi
) > "$out_dir/gradle-dependencies.txt"

echo "Dependency reports written to $out_dir"
