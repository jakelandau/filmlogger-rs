package ca.jakelandau.filmlogger.ui

/**
 * Verify a detached Ed25519 signature over [message] using a raw 32-byte
 * public key encoded as base64. Desktop downloads and installs signed release
 * artifacts; Android hands the download to the browser and relies on Android's
 * APK signing verification instead.
 */
internal expect fun verifyEd25519(
    message: ByteArray,
    signature: ByteArray,
    publicKeyBase64: String,
)
