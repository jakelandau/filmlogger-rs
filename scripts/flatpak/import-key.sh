#!/usr/bin/env bash
# Import the Flatpak signing secret into GNUPGHOME and verify it matches the
# checked-in public key. Prints the primary key fingerprint.
#
# Environment:
#   GNUPGHOME                 writable GnuPG home for this build/publish run
#   FLATPAK_GPG_PRIVATE_KEY   ASCII-armored or binary OpenPGP private key
#   FLATPAK_PUBLIC_KEY        optional override for packaging/flatpak/filmlogger.gpg

set -euo pipefail
source "$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)/common.sh"

require_command gpg
require_file "$PUBLIC_KEY"
[[ -n "${FLATPAK_GPG_PRIVATE_KEY:-}" ]] || die "FLATPAK_GPG_PRIVATE_KEY is not set"
[[ -n "${GNUPGHOME:-}" ]] || die "GNUPGHOME must be set"

mkdir -p "$GNUPGHOME"
chmod 700 "$GNUPGHOME"

printf '%s' "$FLATPAK_GPG_PRIVATE_KEY" | gpg --batch --quiet --import

secret_fingerprint="$(
    gpg --batch --with-colons --list-secret-keys 2>/dev/null |
        awk -F: '$1 == "fpr" { print $10; exit }'
)"
[[ -n "$secret_fingerprint" ]] || die "no secret key was imported into GNUPGHOME"

public_fingerprint="$(
    gpg --batch --with-colons --show-keys "$PUBLIC_KEY" 2>/dev/null |
        awk -F: '$1 == "fpr" { print $10; exit }'
)"
[[ -n "$public_fingerprint" ]] || die "could not read a fingerprint from $PUBLIC_KEY"

if [[ "$secret_fingerprint" != "$public_fingerprint" ]]; then
    die "FLATPAK_GPG_PRIVATE_KEY does not match the public key $PUBLIC_KEY"
fi

printf '%s\n' "$secret_fingerprint"
