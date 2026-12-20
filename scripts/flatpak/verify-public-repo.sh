#!/usr/bin/env bash
# Wait until the public GitHub Pages repository serves the expected release.
#
# Usage:
#   scripts/flatpak/verify-public-repo.sh --site /path/to/pages-worktree \
#     --version 0.1.0-rc.2 --branch beta [--branch stable] \
#     [--arch x86_64] [--arch aarch64] [--attempts 30] [--delay 10]

set -euo pipefail
source "$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)/common.sh"

site=""
version=""
attempts=30
delay=10
declare -a branches=()
declare -a arches=()

while (( $# > 0 )); do
    case "$1" in
        --site) site="$2"; shift 2 ;;
        --version) version="$2"; shift 2 ;;
        --branch) branches+=("$2"); shift 2 ;;
        --arch) arches+=("$2"); shift 2 ;;
        --attempts) attempts="$2"; shift 2 ;;
        --delay) delay="$2"; shift 2 ;;
        -h|--help)
            sed -n '2,7p' "$0"
            exit 0
            ;;
        *) die "unknown argument: $1" ;;
    esac
done

[[ -n "$site" ]] || die "--site is required"
[[ "$version" =~ ^[0-9A-Za-z.+-]+$ ]] || die "--version is required"
[[ -d "$site/flatpak/repo/objects" ]] || die "missing local Pages snapshot at $site/flatpak/repo"
(( ${#branches[@]} > 0 )) || die "at least one --branch is required"
for branch in "${branches[@]}"; do
    [[ "$branch" == "stable" || "$branch" == "beta" ]] ||
        die "--branch must be stable or beta"
done
if (( ${#arches[@]} == 0 )); then
    arches=(x86_64 aarch64)
fi
for arch in "${arches[@]}"; do
    [[ "$arch" == "x86_64" || "$arch" == "aarch64" ]] ||
        die "--arch must be x86_64 or aarch64"
done
require_command flatpak
require_command ostree
require_command curl
require_file "$PUBLIC_KEY"

check_remote() {
    local temp branch arch expected listing
    temp="$(mktemp -d)"
    export FLATPAK_USER_DIR="$temp/flatpak"
    export XDG_CONFIG_HOME="$temp/config"
    export XDG_CACHE_HOME="$temp/cache"
    export XDG_DATA_HOME="$temp/data"
    mkdir -p "$XDG_CONFIG_HOME" "$XDG_CACHE_HOME" "$XDG_DATA_HOME"

    flatpak remote-add --user --if-not-exists \
        --gpg-import="$PUBLIC_KEY" filmlogger "$REPO_URL" >/dev/null 2>&1 || {
        rm -rf "$temp"
        return 1
    }

    for branch in "${branches[@]}"; do
        for arch in "${arches[@]}"; do
            expected="$(ostree --repo="$site/flatpak/repo" \
                rev-parse "app/$APP_ID/$arch/$branch")" || {
                rm -rf "$temp"
                return 1
            }
            # Without --arch, remote-ls defaults to the host architecture and
            # would hide the other architecture's ref on a native runner.
            listing="$(flatpak remote-ls --user --app --arch="$arch" \
                --columns=application,branch,arch,commit filmlogger 2>/dev/null)" || {
                rm -rf "$temp"
                return 1
            }
            # remote-ls prints an abbreviated commit. Require it to be a
            # non-empty prefix of the full commit recorded in the snapshot we
            # just pushed.
            awk -v app="$APP_ID" -v branch="$branch" -v arch="$arch" -v expected="$expected" '
                $1 == app && $2 == branch && $3 == arch && $4 != "" && index(expected, $4) == 1 { found = 1 }
                END { exit(found ? 0 : 1) }
            ' <<< "$listing" || {
                rm -rf "$temp"
                return 1
            }
        done
    done
    rm -rf "$temp"
    return 0
}

check_descriptors() {
    local descriptor branch
    for descriptor in filmlogger.flatpakrepo filmlogger-beta.flatpakref; do
        curl --fail --silent --show-error --location \
            "${SITE_URL}${descriptor}" --output /dev/null || return 1
    done
    for branch in "${branches[@]}"; do
        curl --fail --silent --show-error --location \
            "${SITE_URL}filmlogger-${branch}.flatpakref" --output /dev/null || return 1
    done
}

for (( attempt = 1; attempt <= attempts; attempt++ )); do
    if check_descriptors && check_remote; then
        echo "Verified ${SITE_URL} serves FilmLogger $version on ${branches[*]} for ${arches[*]}."
        exit 0
    fi
    if (( attempt < attempts )); then
        echo "Waiting for GitHub Pages to serve FilmLogger $version (attempt $attempt/$attempts)…"
        sleep "$delay"
    fi
done

die "public repository did not serve FilmLogger $version on ${branches[*]} after $attempts attempts"
