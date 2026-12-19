package ca.jakelandau.filmlogger.ui

/** Third-party libraries shown in Settings. Keep in step with THIRD_PARTY.md. */
internal data class Credit(val name: String, val license: String)

internal data class CreditGroup(val title: String, val items: List<Credit>)

internal val CREDIT_GROUPS = listOf(
    CreditGroup(
        "Rust core",
        listOf(
            Credit("Jiff", "Unlicense OR MIT"),
            Credit("reqwest", "MIT OR Apache-2.0"),
            Credit("rustls", "Apache-2.0 OR ISC OR MIT"),
            Credit("ring (rustls crypto provider)", "Apache-2.0 AND ISC"),
            Credit("webpki-root-certs (Mozilla CA roots)", "CDLA-Permissive-2.0"),
            Credit("rusqlite", "MIT"),
            Credit("serde", "MIT OR Apache-2.0"),
            Credit("serde_json", "MIT OR Apache-2.0"),
            Credit("thiserror", "MIT OR Apache-2.0"),
            Credit("SQLite (via rusqlite)", "Public domain"),
        ),
    ),
    CreditGroup(
        "Compose client",
        listOf(
            Credit("Kotlin", "Apache-2.0"),
            Credit("Compose Multiplatform (UI, Material 3)", "Apache-2.0"),
            Credit("AndroidX Activity Compose", "Apache-2.0"),
            Credit("AndroidX Core KTX", "Apache-2.0"),
            Credit("kotlinx.coroutines", "Apache-2.0"),
            Credit("Coil 3 (Compose, SVG, network)", "Apache-2.0"),
            Credit("OkHttp (via Coil)", "Apache-2.0"),
            Credit("Okio (via OkHttp)", "Apache-2.0"),
            Credit("Bouncy Castle (desktop Ed25519 verification)", "MIT"),
            Credit("Gson (GitHub release parsing)", "Apache-2.0"),
            Credit("JNA", "Apache-2.0 OR LGPL-2.1"),
            Credit("UniFFI", "MPL-2.0"),
        ),
    ),
    CreditGroup(
        "Shipped runtime",
        listOf(
            Credit(
                "Eclipse Temurin / Microsoft Build of OpenJDK 25 LTS runtime",
                "GPL-2.0-with-Classpath-Exception",
            ),
            Credit("Skiko (Compose Desktop graphics)", "Apache-2.0"),
            Credit("Skia (via Skiko)", "BSD-3-Clause"),
        ),
    ),
    CreditGroup(
        "Test-only",
        listOf(
            Credit("kotlin-test / JUnit 4", "Apache-2.0 / EPL-1.0"),
            Credit("tokio", "MIT"),
            Credit("wiremock", "MIT OR Apache-2.0"),
            Credit("tempfile", "MIT OR Apache-2.0"),
        ),
    ),
    CreditGroup(
        "Assets and data",
        listOf(
            Credit(
                "Official rating symbols",
                "Wikimedia Commons contributors (individual file licenses)",
            ),
            Credit("Country and region flags (circle-flags)", "MIT"),
            Credit(
                "Not-rated placeholder artwork",
                "FilmLogger contributors (AGPL-3.0-or-later)",
            ),
            Credit("TMDB logo and API metadata", "The Movie Database (TMDB) attribution"),
        ),
    ),
)

internal const val TMDB_ATTRIBUTION =
    "This product uses the TMDB API but is not endorsed or certified by TMDB. " +
        "Film metadata and images come from The Movie Database (TMDB)."
