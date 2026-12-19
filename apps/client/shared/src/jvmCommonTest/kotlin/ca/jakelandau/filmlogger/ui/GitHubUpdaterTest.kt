package ca.jakelandau.filmlogger.ui

import java.security.SecureRandom
import java.util.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import org.bouncycastle.crypto.params.Ed25519PrivateKeyParameters
import org.bouncycastle.crypto.signers.Ed25519Signer

class GitHubUpdaterTest {
    private val assets = listOf(
        "filmlogger-v0.2.0-windows-x64.exe",
        "filmlogger-v0.2.0-windows-arm64.exe",
        "filmlogger-v0.2.0-linux-x64.deb",
        "filmlogger-v0.2.0-linux-arm64.deb",
        "filmlogger-v0.2.0-linux-x64.rpm",
        "filmlogger-v0.2.0-linux-arm64.rpm",
        "filmlogger-v0.2.0-android.apk",
        "SHA256SUMS",
        "SHA256SUMS.sig",
    )

    @Test
    fun selectsTheWindowsArtifactForX64() {
        assertEquals(
            "filmlogger-v0.2.0-windows-x64.exe",
            GitHubUpdater.selectAsset(assets, UpdateArtifactKind.WINDOWS_INSTALLER, "x64"),
        )
    }

    @Test
    fun selectsTheWindowsArtifactForArm64() {
        assertEquals(
            "filmlogger-v0.2.0-windows-arm64.exe",
            GitHubUpdater.selectAsset(assets, UpdateArtifactKind.WINDOWS_INSTALLER, "arm64"),
        )
    }

    @Test
    fun selectsTheDebForArm64() {
        assertEquals(
            "filmlogger-v0.2.0-linux-arm64.deb",
            GitHubUpdater.selectAsset(assets, UpdateArtifactKind.LINUX_DEB, "arm64"),
        )
    }

    @Test
    fun selectsTheRpmForX64() {
        assertEquals(
            "filmlogger-v0.2.0-linux-x64.rpm",
            GitHubUpdater.selectAsset(assets, UpdateArtifactKind.LINUX_RPM, "x64"),
        )
    }

    @Test
    fun androidUsesTheApkWhateverTheArchitecture() {
        assertEquals(
            "filmlogger-v0.2.0-android.apk",
            GitHubUpdater.selectAsset(assets, UpdateArtifactKind.ANDROID_APK, "arm64"),
        )
    }

    @Test
    fun missingArchitectureReturnsNothing() {
        assertNull(GitHubUpdater.selectAsset(assets, UpdateArtifactKind.WINDOWS_INSTALLER, "x86"))
    }

    @Test
    fun rejectsUnsafeAssetNames() {
        assertNull(GitHubUpdater.safeAssetName("../evil.exe"))
        assertNull(GitHubUpdater.safeAssetName("dir/evil.exe"))
        assertNull(GitHubUpdater.safeAssetName("dir\\evil.exe"))
        assertNull(GitHubUpdater.safeAssetName(".."))
        assertEquals(
            "filmlogger-v0.2.0-windows-x64.exe",
            GitHubUpdater.safeAssetName("filmlogger-v0.2.0-windows-x64.exe"),
        )
    }

    @Test
    fun parsesChecksumLinesAndStarPrefixes() {
        val parsed = GitHubUpdater.parseChecksums(
            "abc123  film.apk\ndef456 *film.exe\nnot-a-line\n".toByteArray(),
        )
        assertEquals("abc123", parsed["film.apk"])
        assertEquals("def456", parsed["film.exe"])
        assertEquals(2, parsed.size)
    }

    @Test
    fun verifiesAnEd25519Signature() {
        val privateKey = Ed25519PrivateKeyParameters(SecureRandom())
        val publicKey = privateKey.generatePublicKey().encoded
        val message = "film-logger-checksums".toByteArray()
        val signature = sign(privateKey, message)
        GitHubUpdater.verifySignature(
            message,
            signature,
            Base64.getEncoder().encodeToString(publicKey),
        )
    }

    @Test
    fun rejectsATamperedMessage() {
        val privateKey = Ed25519PrivateKeyParameters(SecureRandom())
        val publicKey = privateKey.generatePublicKey().encoded
        val signature = sign(privateKey, "original".toByteArray())
        assertFailsWith<IllegalStateException> {
            GitHubUpdater.verifySignature(
                "tampered".toByteArray(),
                signature,
                Base64.getEncoder().encodeToString(publicKey),
            )
        }
    }

    private fun sign(key: Ed25519PrivateKeyParameters, message: ByteArray): ByteArray =
        Ed25519Signer().run {
            init(true, key)
            update(message, 0, message.size)
            generateSignature()
        }
}
