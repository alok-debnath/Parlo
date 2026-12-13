package io.github.alokdebnath.parlo.core.updater

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.security.MessageDigest
import javax.inject.Inject

/** What decides whether an APK may replace the installed Parlo. */
internal data class ApkFacts(
    val packageName: String,
    val versionCode: Long,
    val versionName: String,
    val signerSha256: Set<String>,
)

internal enum class ApkCheck { Ok, Unreadable, WrongApp, NotNewer, WrongVersion, WrongSigner }

/**
 * Whether [downloaded] may replace [installed]: the same app, a higher versionCode, the version the
 * release offered ([expectedVersion]), and signed with exactly the same certificates. Android would
 * refuse another signer too; checking first gives a plain reason instead of a failed install.
 */
internal fun checkApk(downloaded: ApkFacts?, installed: ApkFacts, expectedVersion: String): ApkCheck = when {
    downloaded == null -> ApkCheck.Unreadable
    downloaded.packageName != installed.packageName -> ApkCheck.WrongApp
    downloaded.versionCode <= installed.versionCode -> ApkCheck.NotNewer
    downloaded.versionName != expectedVersion -> ApkCheck.WrongVersion
    downloaded.signerSha256.isEmpty() || downloaded.signerSha256 != installed.signerSha256 -> ApkCheck.WrongSigner
    else -> ApkCheck.Ok
}

/** Reads [ApkFacts] from a downloaded APK and from the installed Parlo. */
internal class ApkVerifier @Inject constructor(@ApplicationContext private val context: Context) {
    fun check(apk: File, expectedVersion: String): ApkCheck {
        val packages = context.packageManager
        val installed = packages.installedInfo(context.packageName)?.facts() ?: return ApkCheck.Unreadable
        val downloaded = packages.archiveInfo(apk.path)?.facts()
        return checkApk(downloaded, installed, expectedVersion)
    }

    private fun PackageManager.installedInfo(name: String): PackageInfo? = try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            getPackageInfo(name, PackageManager.PackageInfoFlags.of(FLAGS.toLong()))
        } else {
            @Suppress("DEPRECATION")
            getPackageInfo(name, FLAGS)
        }
    } catch (_: PackageManager.NameNotFoundException) {
        null
    }

    private fun PackageManager.archiveInfo(path: String): PackageInfo? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            getPackageArchiveInfo(path, PackageManager.PackageInfoFlags.of(FLAGS.toLong()))
        } else {
            @Suppress("DEPRECATION")
            getPackageArchiveInfo(path, FLAGS)
        }

    private fun PackageInfo.facts(): ApkFacts {
        // The certificates that signed this APK now, not ones it has rotated away from.
        val signers = signingInfo?.apkContentsSigners.orEmpty()
        val digest = { bytes: ByteArray ->
            MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
        }
        return ApkFacts(
            packageName = packageName,
            versionCode = longVersionCode,
            versionName = versionName.orEmpty(),
            signerSha256 = signers.map { digest(it.toByteArray()) }.toSet(),
        )
    }

    private companion object {
        const val FLAGS = PackageManager.GET_SIGNING_CERTIFICATES
    }
}
