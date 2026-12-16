package com.mrsep.musicrecognizer.crash

import android.content.Context
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.os.Build
import java.security.MessageDigest

class SigningCertificate private constructor(
    val sha256: String,
    val distribution: String,
) {
    val isOfficial: Boolean get() = distribution != DISTRIBUTION_UNKNOWN

    companion object {
        private const val DISTRIBUTION_GITHUB = "github"
        private const val DISTRIBUTION_FDROID = "f-droid"
        private const val DISTRIBUTION_UNKNOWN = "unknown"

        // Certificate SHA-256 from `apksigner verify --print-certs`
        private const val GITHUB_RELEASES_CERT_SHA256 = "a5a1dc1d78d7f03a953651b27d3a07c25e3af01327f45cdf8619a223b70357d0"
        private const val FDROID_CERT_SHA256 = "f466caa1df0dc2cb11a7ac78f5e0867ae30aa8a460f222be96ccd8ea41254711"

        fun read(context: Context): SigningCertificate {
            val fingerprints = signingCertificates(context).map { it.sha256() }.distinct()
            return SigningCertificate(
                sha256 = fingerprints.joinToString(),
                distribution = distributionOf(fingerprints),
            )
        }

        private fun distributionOf(fingerprints: List<String>): String {
            val digests = fingerprints.map(::normalizeFingerprint).toSet()
            return when {
                matchesKnown(GITHUB_RELEASES_CERT_SHA256, digests) -> DISTRIBUTION_GITHUB
                matchesKnown(FDROID_CERT_SHA256, digests) -> DISTRIBUTION_FDROID
                else -> DISTRIBUTION_UNKNOWN
            }
        }

        private fun matchesKnown(expected: String, digests: Set<String>): Boolean {
            val normalized = normalizeFingerprint(expected)
            return normalized.isNotEmpty() && normalized in digests
        }

        private fun normalizeFingerprint(value: String): String {
            return value.filterNot { it == ':' || it.isWhitespace() }.lowercase()
        }

        @Suppress("DEPRECATION")
        private fun signingCertificates(context: Context): Array<out Signature> {
            val packageManager = context.packageManager
            val packageName = context.packageName
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                return packageManager
                    .getPackageInfo(packageName, PackageManager.GET_SIGNING_CERTIFICATES)
                    .signingInfo
                    ?.apkContentsSigners
                    ?: emptyArray()
            }
            return packageManager
                .getPackageInfo(packageName, PackageManager.GET_SIGNATURES)
                .signatures
                ?: emptyArray()
        }

        private fun Signature.sha256(): String {
            return MessageDigest.getInstance("SHA-256").digest(toByteArray()).toHexString()
        }
    }
}
