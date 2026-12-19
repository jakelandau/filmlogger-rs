package ca.jakelandau.filmlogger.ui

internal actual fun verifyEd25519(
    message: ByteArray,
    signature: ByteArray,
    publicKeyBase64: String,
) {
    // Android never downloads or installs release files in-app; it opens the
    // release APK URL in the browser and Android verifies the APK signature.
    error("Release signature verification is only available on desktop")
}
