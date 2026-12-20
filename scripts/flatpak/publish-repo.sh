#!/usr/bin/env bash
# Merge per-architecture builds into a signed Flatpak repository snapshot for
# GitHub Pages and write the versionless install descriptors.
#
# Usage:
#   scripts/flatpak/publish-repo.sh \
#     --site /path/to/pages-worktree --release-assets /path/to/dist \
#     --version 0.1.0-rc.2 --source-branch beta --prerelease true \
#     --repo x86_64=/path/to/x86_64/repo --repo aarch64=/path/to/aarch64/repo
#
# The site directory is owned by this script: its flatpak/ tree and .nojekyll
# are replaced. The release-assets directory is only added to (descriptors).

set -euo pipefail
source "$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)/common.sh"

site=""
release_assets=""
version=""
source_branch=""
prerelease=""
declare -A arch_repos=()
declare -a arches=()

while (( $# > 0 )); do
    case "$1" in
        --site) site="$2"; shift 2 ;;
        --release-assets) release_assets="$2"; shift 2 ;;
        --version) version="$2"; shift 2 ;;
        --source-branch) source_branch="$2"; shift 2 ;;
        --prerelease) prerelease="$2"; shift 2 ;;
        --repo)
            entry="$2"
            shift 2
            [[ "$entry" == *=* ]] || die "--repo must be ARCH=PATH"
            arch="${entry%%=*}"
            [[ "$arch" == "x86_64" || "$arch" == "aarch64" ]] ||
                die "--repo architecture must be x86_64 or aarch64"
            [[ -z "${arch_repos[$arch]:-}" ]] || die "duplicate --repo for $arch"
            arch_repos["$arch"]="${entry#*=}"
            arches+=("$arch")
            ;;
        -h|--help)
            sed -n '2,14p' "$0"
            exit 0
            ;;
        *) die "unknown argument: $1" ;;
    esac
done

[[ -n "$site" ]] || die "--site is required"
[[ -n "$release_assets" ]] || die "--release-assets is required"
[[ -n "$version" ]] || die "--version is required"
[[ "$version" =~ ^[0-9A-Za-z.+-]+$ ]] || die "invalid version: $version"
[[ "$source_branch" == "stable" || "$source_branch" == "beta" ]] ||
    die "--source-branch must be stable or beta"
[[ "$prerelease" == "true" || "$prerelease" == "false" ]] ||
    die "--prerelease must be true or false"

check_signing_environment
for command in flatpak ostree base64 du; do
    require_command "$command"
done

(( ${#arches[@]} > 0 )) || die "at least one --repo ARCH=PATH is required"
for arch in "${arches[@]}"; do
    [[ -d "${arch_repos[$arch]}/objects" ]] ||
        die "not an OSTree repository for $arch: ${arch_repos[$arch]}"
done

mkdir -p "$site" "$release_assets"
rm -rf "$site/flatpak"
rm -f "$site/.nojekyll" "$release_assets/filmlogger.flatpakrepo" \
    "$release_assets/filmlogger-stable.flatpakref" \
    "$release_assets/filmlogger-beta.flatpakref"
mkdir -p "$site/flatpak"
: > "$site/.nojekyll"
repo="$site/flatpak/repo"
ostree --repo="$repo" init --mode=archive-z2

if [[ "$prerelease" == "true" ]]; then
    destination_branches=(beta)
else
    destination_branches=(stable beta)
fi

for arch in "${arches[@]}"; do
    source_repo="${arch_repos[$arch]}"
    source_ref="app/$APP_ID/$arch/$source_branch"
    ostree --repo="$source_repo" rev-parse "$source_ref" >/dev/null ||
        die "missing $source_ref in $source_repo"
    for destination_branch in "${destination_branches[@]}"; do
        destination_ref="app/$APP_ID/$arch/$destination_branch"
        flatpak build-commit-from \
            --untrusted \
            --src-repo="$source_repo" \
            --src-ref="$source_ref" \
            --gpg-sign="$FLATPAK_GPG_KEY_ID" \
            --gpg-homedir="$GNUPGHOME" \
            --subject="FilmLogger $version" \
            --body="FilmLogger $version ($destination_branch)" \
            --no-update-summary \
            "$repo" "$destination_ref"
    done
done

has_stable=false
if ostree --repo="$repo" rev-parse "app/$APP_ID/${arches[0]}/stable" >/dev/null 2>&1; then
    has_stable=true
    default_branch=stable
else
    default_branch=beta
fi

# Keep only the current branch tips. Clients on older commits can still fetch
# the new commit and the objects they do not already have locally.
flatpak build-update-repo \
    --gpg-import="$PUBLIC_KEY" \
    --gpg-sign="$FLATPAK_GPG_KEY_ID" \
    --gpg-homedir="$GNUPGHOME" \
    --title="FilmLogger" \
    --comment="FilmLogger desktop releases for Linux" \
    --description="FilmLogger desktop releases for Linux on x86_64 and aarch64" \
    --homepage="https://github.com/jakelandau/filmlogger-rs" \
    --default-branch="$default_branch" \
    --prune \
    --prune-depth=0 \
    "$repo"

gpg_key="$(gpg_key_base64)"
for directory in "$site/flatpak" "$release_assets"; do
    render_template \
        "$PACKAGING_DIR/filmlogger.flatpakrepo.in" \
        "$directory/filmlogger.flatpakrepo" \
        REPO_URL "$REPO_URL" GPG_KEY "$gpg_key"
    render_template \
        "$PACKAGING_DIR/filmlogger-beta.flatpakref.in" \
        "$directory/filmlogger-beta.flatpakref" \
        REPO_URL "$REPO_URL" GPG_KEY "$gpg_key" RUNTIME_REPO "$RUNTIME_REPO_URL"
    if [[ "$has_stable" == true ]]; then
        render_template \
            "$PACKAGING_DIR/filmlogger-stable.flatpakref.in" \
            "$directory/filmlogger-stable.flatpakref" \
            REPO_URL "$REPO_URL" GPG_KEY "$gpg_key" RUNTIME_REPO "$RUNTIME_REPO_URL"
    fi
done

{
    cat <<EOF
<!doctype html>
<html lang="en">
<head>
  <meta charset="utf-8">
  <meta name="viewport" content="width=device-width, initial-scale=1">
  <title>FilmLogger for Linux</title>
  <style>
    body { font-family: sans-serif; line-height: 1.5; margin: 2rem auto; max-width: 48rem; padding: 0 1rem; }
    code, pre { background: #f2f2f2; border-radius: 4px; padding: 0.15rem 0.3rem; }
    pre { padding: 0.75rem; overflow-x: auto; }
  </style>
</head>
<body>
  <h1>FilmLogger for Linux</h1>
  <p>This site hosts the signed Flatpak repository for FilmLogger. Updates are delivered by Flatpak.</p>
EOF
    if [[ "$has_stable" == true ]]; then
        cat <<EOF
  <h2>Stable</h2>
  <p><a href="filmlogger-stable.flatpakref">Install stable</a></p>
  <pre>flatpak install --from ${SITE_URL}filmlogger-stable.flatpakref</pre>
EOF
    fi
    cat <<EOF
  <h2>Beta</h2>
  <p><a href="filmlogger-beta.flatpakref">Install beta</a></p>
  <pre>flatpak install --from ${SITE_URL}filmlogger-beta.flatpakref</pre>
  <p>Update with your software center or <code>flatpak update ${APP_ID}</code>.
     Per-tag offline bundles are attached to <a href="https://github.com/jakelandau/filmlogger-rs/releases">GitHub Releases</a>.</p>
</body>
</html>
EOF
} > "$site/flatpak/index.html"

max_bytes="${FLATPAK_PAGES_MAX_BYTES:-943718400}"
site_bytes="$(du -sb "$site" | cut -f1)"
if (( site_bytes > max_bytes )); then
    die "Pages snapshot is $site_bytes bytes, over the ${max_bytes}-byte budget; refusing to publish"
fi

echo "Published $version to $([ "$prerelease" == true ] && echo beta || echo stable) in the working tree."
echo "Pages snapshot size: $site_bytes bytes (budget $max_bytes bytes)."
