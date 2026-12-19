package ca.jakelandau.filmlogger.ui

import java.util.Base64
import org.bouncycastle.math.ec.rfc8032.Ed25519

internal actual fun verifyEd25519(
    message: ByteArray,
    signature: ByteArray,
    publicKeyBase64: String,
) {
    val publicKey = Base64.getDecoder().decode(publicKeyBase64)
    val valid = Ed25519.verify(
        signature,
        0,
        publicKey,
        0,
        message,
        0,
        message.size,
    )
    check(valid) { "release checksum signature is invalid" }
}
