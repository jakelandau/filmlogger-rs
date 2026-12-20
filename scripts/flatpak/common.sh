#!/usr/bin/env bash
# Shared constants and helpers for the Flatpak build and publication scripts.

set -euo pipefail

APP_ID="ca.jakelandau.filmlogger"
RUNTIME_REPO_URL="${FLATPAK_RUNTIME_REPO_URL:-https://dl.flathub.org/repo/flathub.flatpakrepo}"
DEFAULT_SITE_URL="https://jakelandau.github.io/filmlogger-rs/flatpak/"
SITE_URL="${FLATPAK_SITE_URL:-$DEFAULT_SITE_URL}"
[[ "$SITE_URL" == */ ]] || SITE_URL="$SITE_URL/"
REPO_URL="${FLATPAK_REPO_URL:-${SITE_URL}repo/}"

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO_ROOT="$(cd "$SCRIPT_DIR/../.." && pwd)"
PACKAGING_DIR="$REPO_ROOT/packaging/flatpak"
PUBLIC_KEY="${FLATPAK_PUBLIC_KEY:-$PACKAGING_DIR/filmlogger.gpg}"

die() {
    echo "error: $*" >&2
    exit 1
}

require_command() {
    command -v "$1" >/dev/null 2>&1 || die "required command not found: $1"
}

require_file() {
    [[ -f "$1" ]] || die "required file not found: $1"
}

render_template() {
    local source="$1"
    local destination="$2"
    shift 2
    require_file "$source"
    local sed_args=()
    while (( $# > 0 )); do
        local key="$1"
        local value="$2"
        shift 2
        sed_args+=(-e "s|@${key}@|${value}|g")
    done
    sed "${sed_args[@]}" "$source" > "$destination"
}

gpg_key_base64() {
    require_file "$PUBLIC_KEY"
    base64 -w0 "$PUBLIC_KEY"
}

check_signing_environment() {
    [[ -n "${GNUPGHOME:-}" ]] || die "GNUPGHOME must point at a GnuPG home containing the Flatpak signing key"
    [[ -d "$GNUPGHOME" ]] || die "GNUPGHOME does not exist: $GNUPGHOME"
    [[ -n "${FLATPAK_GPG_KEY_ID:-}" ]] || die "FLATPAK_GPG_KEY_ID must name the Flatpak signing key"
    require_command gpg
    require_file "$PUBLIC_KEY"
}
