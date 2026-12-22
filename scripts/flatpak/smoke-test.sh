#!/usr/bin/env bash
# Destructive local smoke test for the signed repository and update flow.
#
# It uses the current user's Flatpak installation, removes any installed copy of
# FilmLogger, installs the test app from a locally generated beta descriptor,
# checks that the database survives an update through a pruned repository
# snapshot, publishes a stable release that also advances beta, verifies both
# branches and the stable descriptor, and removes the test app and remote
# afterwards. Run only on a disposable user/CI runner.
#
# Usage:
#   scripts/flatpak/smoke-test.sh --repo PATH --bundle PATH \
#     --version VERSION --work PATH
#
# Requires GNUPGHOME and FLATPAK_GPG_KEY_ID as for build.sh, a preinstalled
# org.freedesktop.Platform//25.08 runtime, xvfb-run, python3, and Flatpak.

set -euo pipefail
source "$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)/common.sh"

repo=""
bundle=""
version=""
work=""

while (( $# > 0 )); do
    case "$1" in
        --repo) repo="$2"; shift 2 ;;
        --bundle) bundle="$2"; shift 2 ;;
        --version) version="$2"; shift 2 ;;
        --work) work="$2"; shift 2 ;;
        -h|--help)
            sed -n '2,14p' "$0"
            exit 0
            ;;
        *) die "unknown argument: $1" ;;
    esac
done

[[ -n "$repo" && -n "$bundle" && -n "$version" && -n "$work" ]] ||
    die "--repo, --bundle, --version, and --work are required"
[[ -d "$repo/objects" ]] || die "missing built repository: $repo"
require_file "$bundle"
check_signing_environment
for command in flatpak ostree xvfb-run python3 curl; do
    require_command "$command"
done

arch="$(flatpak --default-arch)"
ref="app/$APP_ID/$arch/beta"
flatpak info "org.freedesktop.Platform//25.08" >/dev/null 2>&1 ||
    die "org.freedesktop.Platform//25.08 must be installed for the current user"

work="$(mkdir -p "$work" && cd "$work" && pwd)"
server_pid=""
app_pid=""

cleanup() {
    if [[ -n "$app_pid" ]]; then
        kill "$app_pid" 2>/dev/null || true
    fi
    flatpak kill "$APP_ID" >/dev/null 2>&1 || true
    flatpak uninstall --user -y --delete-data "$APP_ID" >/dev/null 2>&1 || true
    flatpak remote-delete --user --force filmlogger >/dev/null 2>&1 || true
    rm -f "$HOME/Documents/filmlogger-sandbox-write-test" \
        "$HOME/Downloads/filmlogger-sandbox-write-test"
    if [[ -n "$server_pid" ]]; then
        kill "$server_pid" 2>/dev/null || true
    fi
}
trap cleanup EXIT

cleanup
rm -rf "$work/site" "$work/release" "$work/app.log" "$work/port"
mkdir -p "$work/site" "$work/release"

start_site() {
    python3 - "$work/site" "$work/port" <<'PY' >"$work/http.log" 2>&1 &
import functools
import http.server
import sys

site, port_file = sys.argv[1], sys.argv[2]
handler = functools.partial(http.server.SimpleHTTPRequestHandler, directory=site)
httpd = http.server.ThreadingHTTPServer(("127.0.0.1", 0), handler)
with open(port_file, "w", encoding="utf-8") as f:
    f.write(str(httpd.server_address[1]))
httpd.serve_forever()
PY
    server_pid=$!
    for _ in $(seq 1 50); do
        [[ -s "$work/port" ]] && break
        sleep 0.1
    done
    [[ -s "$work/port" ]] || die "local HTTP server did not start"
}

start_site
port="$(cat "$work/port")"
export FLATPAK_SITE_URL="http://127.0.0.1:${port}/flatpak/"
export FLATPAK_REPO_URL="http://127.0.0.1:${port}/flatpak/repo/"

"$SCRIPT_DIR/publish-repo.sh" \
    --site "$work/site" \
    --release-assets "$work/release" \
    --version "$version" \
    --source-branch beta \
    --prerelease true \
    --repo "$arch=$repo"

curl --fail --silent --show-error "${FLATPAK_SITE_URL}filmlogger-beta.flatpakref" --output /dev/null
flatpak install -y --user --from "${FLATPAK_SITE_URL}filmlogger-beta.flatpakref"
flatpak info --user "$APP_ID" >/dev/null

# The non-portal Swing file chooser relies on exactly these two mounts for
# database export and import. Verify writes from inside the sandbox land in the
# host Documents and Downloads directories.
sandbox_file="filmlogger-sandbox-write-test"
for directory in Documents Downloads; do
    mkdir -p "$HOME/$directory"
    host_file="$HOME/$directory/$sandbox_file"
    rm -f "$host_file"
    flatpak run --command=sh "$APP_ID" -c \
        "printf flatpak-sandbox-ok > \"\$HOME/$directory/$sandbox_file\""
    [[ "$(cat "$host_file" 2>/dev/null || true)" == "flatpak-sandbox-ok" ]] ||
        die "Flatpak could not write a database-style file to $directory"
    rm -f "$host_file"
done

website_repo="$work/site/flatpak/repo"
published_old="$(ostree --repo="$website_repo" rev-parse "$ref")"
installed_old="$(flatpak info --user --show-commit "$APP_ID")"
[[ "$published_old" == "$installed_old" ]] ||
    die "installed commit $installed_old does not match published commit $published_old"

db="$HOME/.var/app/$APP_ID/config/$APP_ID/watch_log.db"
start_app() {
    rm -f "$work/app.log"
    xvfb-run -a env FILMLOGGER_RENDER_API=SOFTWARE \
        flatpak run "$APP_ID" >"$work/app.log" 2>&1 &
    app_pid=$!
    for _ in $(seq 1 60); do
        if [[ -f "$db" ]]; then
            break
        fi
        if ! kill -0 "$app_pid" 2>/dev/null; then
            break
        fi
        sleep 1
    done
    # On a relaunch the database already exists. Keep the process alive briefly
    # so a quick exit is still detected and Flatpak has registered the instance
    # before stop_app tries to kill it.
    if [[ -f "$db" ]] && sleep 3 && kill -0 "$app_pid" 2>/dev/null; then
        return 0
    fi
    echo "--- FilmLogger Flatpak launch log ---" >&2
    cat "$work/app.log" >&2 || true
    return 1
}

stop_app() {
    flatpak kill "$APP_ID" >/dev/null 2>&1 || true
    for _ in $(seq 1 20); do
        kill -0 "$app_pid" 2>/dev/null || break
        sleep 0.5
    done
    if kill -0 "$app_pid" 2>/dev/null; then
        # The wrapper can outlive flatpak kill briefly; do not hang the test.
        kill "$app_pid" 2>/dev/null || true
        flatpak kill "$APP_ID" >/dev/null 2>&1 || true
    fi
    wait "$app_pid" 2>/dev/null || true
    app_pid=""
}

start_app || die "FilmLogger did not create its database under Xvfb"
inode_before="$(stat -c %i "$db")"
stop_app

# Simulate the next release: a new signed source commit, then a fresh signed
# Pages snapshot containing only the new branch tip.
flatpak build-commit-from \
    --src-repo="$repo" \
    --src-ref="$ref" \
    --gpg-sign="$FLATPAK_GPG_KEY_ID" \
    --gpg-homedir="$GNUPGHOME" \
    --subject="FilmLogger $version smoke update" \
    --force \
    "$repo" "$ref"

"$SCRIPT_DIR/publish-repo.sh" \
    --site "$work/site" \
    --release-assets "$work/release" \
    --version "$version" \
    --source-branch beta \
    --prerelease true \
    --repo "$arch=$repo"

published_new="$(ostree --repo="$website_repo" rev-parse "$ref")"
[[ "$published_new" != "$published_old" ]] || die "test update did not create a new commit"
if ostree --repo="$website_repo" cat-file -t "$published_old" >/dev/null 2>&1; then
    die "old commit $published_old was not pruned from the site snapshot"
fi

flatpak update -y --user "$APP_ID"
installed_new="$(flatpak info --user --show-commit "$APP_ID")"
[[ "$installed_new" == "$published_new" ]] ||
    die "installed commit $installed_new does not match new published commit $published_new"
[[ -f "$db" ]] || die "database disappeared after the update"
[[ "$(stat -c %i "$db")" == "$inode_before" ]] ||
    die "database file was replaced during the update"

start_app || die "FilmLogger did not relaunch after the update"
stop_app

# Simulate the first stable release: create a new signed stable commit, publish
# it to stable while advancing beta, then verify the public-repo checker, a
# beta-to-stable update, and a fresh install from the stable descriptor.
stable_ref="app/$APP_ID/$arch/stable"
stable_version="${version}-stable"
flatpak build-commit-from \
    --src-repo="$repo" \
    --src-ref="$ref" \
    --gpg-sign="$FLATPAK_GPG_KEY_ID" \
    --gpg-homedir="$GNUPGHOME" \
    --subject="FilmLogger $stable_version stable" \
    --force \
    "$repo" "$stable_ref"

"$SCRIPT_DIR/publish-repo.sh" \
    --site "$work/site" \
    --release-assets "$work/release" \
    --version "$stable_version" \
    --source-branch stable \
    --prerelease false \
    --repo "$arch=$repo"

published_stable="$(ostree --repo="$website_repo" rev-parse "$stable_ref")"
published_beta="$(ostree --repo="$website_repo" rev-parse "$ref")"
# publish-repo.sh signs each destination branch separately, so stable and beta
# have distinct commit metadata even when they carry the same stable content.
for descriptor in \
    "$work/site/flatpak/filmlogger-stable.flatpakref" \
    "$work/site/flatpak/filmlogger-beta.flatpakref" \
    "$work/site/flatpak/filmlogger.flatpakrepo" \
    "$work/release/filmlogger-stable.flatpakref" \
    "$work/release/filmlogger-beta.flatpakref" \
    "$work/release/filmlogger.flatpakrepo"; do
    [[ -s "$descriptor" ]] ||
        die "missing descriptor after stable publication: $descriptor"
done

"$SCRIPT_DIR/verify-public-repo.sh" \
    --site "$work/site" \
    --version "$stable_version" \
    --branch beta \
    --branch stable \
    --arch "$arch" \
    --attempts 1 \
    --delay 0

flatpak update -y --user "$APP_ID"
installed_stable="$(flatpak info --user --show-commit "$APP_ID")"
[[ "$installed_stable" == "$published_beta" ]] ||
    die "beta install did not update to the advanced beta commit"
[[ -f "$db" && "$(stat -c %i "$db")" == "$inode_before" ]] ||
    die "database changed during the beta-to-stable update"

# Uninstall without --delete-data, remove the remote, then install from the
# stable descriptor to exercise the first-stable install path while preserving
# the user database.
flatpak uninstall -y --user "$APP_ID"
flatpak remote-delete --user --force filmlogger
flatpak install -y --user --from "${FLATPAK_SITE_URL}filmlogger-stable.flatpakref"
installed_fresh="$(flatpak info --user --show-commit "$APP_ID")"
[[ "$installed_fresh" == "$published_stable" ]] ||
    die "stable descriptor installed $installed_fresh, expected $published_stable"
start_app || die "FilmLogger did not launch from the stable descriptor"
stop_app

echo "Flatpak smoke test passed: descriptor install, launch, pruned update, database persistence, and beta-to-stable publication."
