package com.ariful.euthopiar.update

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import androidx.core.content.pm.PackageInfoCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.security.MessageDigest

sealed interface ApkVerificationResult {
    data object Verified : ApkVerificationResult
    data class Failed(val reason: String) : ApkVerificationResult
}

object ApkInstaller {

    suspend fun verifyDownloadedApk(
        context: Context,
        apkFile: File,
        expectedConfig: UpdateConfig,
        installedVersionCode: Int
    ): ApkVerificationResult = withContext(Dispatchers.IO) {
        if (!apkFile.exists() || apkFile.length() == 0L) {
            return@withContext ApkVerificationResult.Failed("Downloaded APK file is missing.")
        }

        // 1. Verify SHA-256 checksum
        val expectedSha = expectedConfig.sha256.trim().lowercase()
        if (!Regex("^[a-f0-9]{64}$").matches(expectedSha)) {
            return@withContext ApkVerificationResult.Failed("Missing or malformed SHA-256 checksum in update metadata.")
        }

        val actualSha = computeFileSha256(apkFile)
        if (!actualSha.equals(expectedSha, ignoreCase = true)) {
            apkFile.delete()
            return@withContext ApkVerificationResult.Failed(
                "APK integrity check failed (SHA-256 mismatch). Update aborted for your security."
            )
        }

        // 2. Inspect APK archive metadata & prevent package/rollback spoofing
        val pm = context.packageManager
        val archiveInfo = getArchivePackageInfo(pm, apkFile.absolutePath)
            ?: run {
                apkFile.delete()
                return@withContext ApkVerificationResult.Failed("Unable to parse downloaded APK package.")
            }

        if (archiveInfo.packageName != context.packageName) {
            apkFile.delete()
            return@withContext ApkVerificationResult.Failed(
                "APK package mismatch (${archiveInfo.packageName}). Expected ${context.packageName}."
            )
        }

        val archiveVersionCode = PackageInfoCompat.getLongVersionCode(archiveInfo).toInt()
        if (archiveVersionCode <= installedVersionCode) {
            apkFile.delete()
            return@withContext ApkVerificationResult.Failed(
                "Version rollback blocked: downloaded build ($archiveVersionCode) is not newer than installed build ($installedVersionCode)."
            )
        }

        // 3. Verify signing certificate compatibility with the installed app
        val installedHashes = getInstalledSignerSha256Set(context)
        val archiveHashes = extractSignerSha256Set(archiveInfo)

        if (archiveHashes.isEmpty()) {
            apkFile.delete()
            return@withContext ApkVerificationResult.Failed(
                "Downloaded APK is unsigned or has no readable signing certificates."
            )
        }

        if (installedHashes.isNotEmpty() && installedHashes.intersect(archiveHashes).isEmpty()) {
            apkFile.delete()
            return@withContext ApkVerificationResult.Failed(
                "APK signing certificate does not match the currently installed AVOPLAY build."
            )
        }

        ApkVerificationResult.Verified
    }

    fun canRequestPackageInstalls(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.packageManager.canRequestPackageInstalls()
        } else {
            true
        }
    }

    fun buildManageUnknownSourcesIntent(context: Context): Intent {
        return Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.parse("package:${context.packageName}")
        )
    }

    fun launchSystemInstaller(context: Context, apkFile: File): Result<Unit> {
        return try {
            val authority = "${context.packageName}.fileprovider"
            val contentUri = FileProvider.getUriForFile(context, authority, apkFile)
            val installIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(contentUri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(installIntent)
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun computeFileSha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(64 * 1024)
        FileInputStream(file).use { fis ->
            while (true) {
                val read = fis.read(buffer)
                if (read <= 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    @Suppress("DEPRECATION")
    private fun getArchivePackageInfo(pm: PackageManager, apkPath: String): PackageInfo? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val flags = PackageManager.GET_SIGNING_CERTIFICATES or PackageManager.GET_SIGNATURES
            pm.getPackageArchiveInfo(apkPath, flags)
        } else {
            pm.getPackageArchiveInfo(apkPath, PackageManager.GET_SIGNATURES)
        }
    }

    @Suppress("DEPRECATION")
    private fun getInstalledSignerSha256Set(context: Context): Set<String> {
        return try {
            val pm = context.packageManager
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                pm.getPackageInfo(
                    context.packageName,
                    PackageManager.GET_SIGNING_CERTIFICATES or PackageManager.GET_SIGNATURES
                )
            } else {
                pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNATURES)
            }
            extractSignerSha256Set(info)
        } catch (_: Exception) {
            emptySet()
        }
    }

    @Suppress("DEPRECATION")
    private fun extractSignerSha256Set(info: PackageInfo): Set<String> {
        val signatures = mutableListOf<Signature>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            info.signingInfo?.let { si ->
                si.apkContentsSigners?.let { signatures.addAll(it) }
                si.signingCertificateHistory?.let { signatures.addAll(it) }
            }
        }
        info.signatures?.let { signatures.addAll(it) }

        return signatures
            .mapNotNull { sig ->
                try {
                    val digest = MessageDigest.getInstance("SHA-256").digest(sig.toByteArray())
                    digest.joinToString("") { "%02x".format(it) }
                } catch (_: Exception) {
                    null
                }
            }
            .toSet()
    }
}
