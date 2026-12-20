#!/usr/bin/env bash
# Build and sign one architecture's Flatpak commit and single-file bundle.
#
# Usage:
#   scripts/flatpak/build.sh \
#     --version VERSION --date YYYY-MM-DD --arch x86_64|aarch64 \
#     --branch stable|beta --app-image /path/to/FilmLogger \
#     --work /path/to/build --repo /path/to/repo --bundle /path/to/file.flatpak

set -euo pipefail
source "$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)/common.sh"

version=""
date=""
arch=""
branch=""
app_image=""
work=""
repo=""
bundle=""

while (( $# > 0 )); do
    case "$1" in
        --version) version="$2"; shift 2 ;;
        --date) date="$2"; shift 2 ;;
        --arch) arch="$2"; shift 2 ;;
        --branch) branch="$2"; shift 2 ;;
        --app-image) app_image="$2"; shift 2 ;;
        --work) work="$2"; shift 2 ;;
        --repo) repo="$2"; shift 2 ;;
        --bundle) bundle="$2"; shift 2 ;;
        -h|--help)
            sed -n '2,11p' "$0"
            exit 0
            ;;
        *) die "unknown argument: $1" ;;
    esac
done

[[ -n "$version" ]] || die "--version is required"
[[ "$version" =~ ^[0-9A-Za-z.+-]+$ ]] || die "invalid version: $version"
[[ "$date" =~ ^[0-9]{4}-[0-9]{2}-[0-9]{2}$ ]] || die "--date must be YYYY-MM-DD"
[[ "$arch" == "x86_64" || "$arch" == "aarch64" ]] || die "--arch must be x86_64 or aarch64"
[[ "$branch" == "stable" || "$branch" == "beta" ]] || die "--branch must be stable or beta"
[[ -n "$work" && -n "$repo" && -n "$bundle" ]] || die "--work, --repo, and --bundle are required"
[[ -x "$app_image/bin/FilmLogger" ]] || die "jpackage app image not found at $app_image (missing bin/FilmLogger)"

check_signing_environment
for command in flatpak flatpak-builder appstreamcli desktop-file-validate; do
    require_command "$command"
done

actual_arch="$(flatpak --default-arch)"
[[ "$actual_arch" == "$arch" ]] || die "host Flatpak architecture is $actual_arch, expected $arch"

rm -rf "$work" "$repo" "$bundle"
mkdir -p "$work/stage/app-image" "$work/build" "$repo" "$(dirname "$bundle")"

stage="$work/stage"
cp "$PACKAGING_DIR/ca.jakelandau.filmlogger.yml" "$stage/ca.jakelandau.filmlogger.yml"
cp "$PACKAGING_DIR/launcher.sh" "$stage/launcher.sh"
cp "$PACKAGING_DIR/ca.jakelandau.filmlogger.desktop" "$stage/ca.jakelandau.filmlogger.desktop"
cp "$REPO_ROOT/apps/client/desktopApp/src/main/resources/icons/filmlogger-linux.png" \
    "$stage/ca.jakelandau.filmlogger.png"
cp -a "$app_image/." "$stage/app-image/"
render_template \
    "$PACKAGING_DIR/ca.jakelandau.filmlogger.metainfo.xml.in" \
    "$stage/ca.jakelandau.filmlogger.metainfo.xml" \
    VERSION "$version" DATE "$date"

desktop-file-validate "$stage/ca.jakelandau.filmlogger.desktop"
appstreamcli validate --no-net "$stage/ca.jakelandau.filmlogger.metainfo.xml"

flatpak-builder \
    --force-clean \
    --disable-rofiles-fuse \
    --state-dir="$work/state" \
    --repo="$repo" \
    --default-branch="$branch" \
    "$work/build" \
    "$stage/ca.jakelandau.filmlogger.yml"

flatpak build-sign \
    --arch="$arch" \
    --gpg-sign="$FLATPAK_GPG_KEY_ID" \
    --gpg-homedir="$GNUPGHOME" \
    "$repo" "$APP_ID" "$branch"

flatpak build-update-repo \
    --gpg-import="$PUBLIC_KEY" \
    --gpg-sign="$FLATPAK_GPG_KEY_ID" \
    --gpg-homedir="$GNUPGHOME" \
    --title="FilmLogger" \
    --default-branch="$branch" \
    "$repo"

flatpak build-bundle \
    --arch="$arch" \
    --repo-url="$REPO_URL" \
    --runtime-repo="$RUNTIME_REPO_URL" \
    --gpg-keys="$PUBLIC_KEY" \
    "$repo" "$bundle" "$APP_ID" "$branch"

echo "Built $APP_ID ($arch/$branch):"
echo "  repository: $repo"
echo "  bundle:     $bundle"
