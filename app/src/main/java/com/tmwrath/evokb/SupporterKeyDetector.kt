package com.tmwrath.evokb

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import java.security.MessageDigest
import java.util.Locale

/**
 * Detects the optional **EvoKB Supporter Key** companion app ([SUPPORTER_PACKAGE]) so the main
 * keyboard can show supporter status. See TASKS/evokb-supporter-key-companion-app.md.
 *
 * EvoKB stays fully free; this only flips a thank-you / "Support EvoKB" card. To avoid a trivial
 * spoof (any sideloaded app claiming the package name), [status] requires a trusted signing
 * certificate, not just the package name. The supporter app handles no payment itself — purchase is
 * a normal paid-app sale on Google Play — so nothing sensitive is read here.
 */
object SupporterKeyDetector {

    const val SUPPORTER_PACKAGE = "com.tmwrath.evokb.supporter"

    enum class Status {
        /** Supporter Key app not installed. Show the "Support EvoKB" card. */
        NOT_INSTALLED,

        /** Installed and signed by a trusted certificate. Show "Supporter: Active". */
        ACTIVE,

        /** Installed but the signature did not match — likely a spoof or a non-Play build. */
        UNVERIFIED,
    }

    // SHA-256 fingerprints (uppercase hex, no colons) of certificates allowed to sign the supporter
    // app. Google Play re-signs uploaded apps with its per-app "app signing key", so the value that
    // matters in production is the Play app-signing certificate for com.tmwrath.evokb.supporter,
    // found under Play Console > App integrity > App signing.
    //
    // TODO(supporter-key): add the Play app-signing SHA-256 for com.tmwrath.evokb.supporter once the
    // app is uploaded to Play (Play re-signs with its own app-signing key, so the Play cert will
    // differ from the release keystore below). Format: uppercase hex, colons removed.
    private val TRUSTED_SHA256_FINGERPRINTS: Set<String> = setOf(
        // driftkey-release.jks (alias "driftkey") — the shared release keystore the supporter app is
        // signed with for direct-APK / sideload distribution.
        "4E3B4EA83C19566C596D612D0E7C74F2F5EB5B6712664CCBAA6E01FFBE94E973",
    )

    /** True when the supporter package is present, regardless of signature. */
    fun isSupporterKeyInstalled(context: Context): Boolean =
        runCatching {
            context.packageManager.getPackageInfo(SUPPORTER_PACKAGE, 0)
            true
        }.getOrDefault(false)

    /** True only when the supporter package is present AND signed by a trusted certificate. */
    fun isSupporterKeyTrusted(context: Context): Boolean = status(context) == Status.ACTIVE

    /** Full tri-state used to drive the Support card UI. */
    fun status(context: Context): Status {
        if (!isSupporterKeyInstalled(context)) return Status.NOT_INSTALLED
        val supporterFingerprints = signingSha256Fingerprints(context, SUPPORTER_PACKAGE)
        if (supporterFingerprints.isEmpty()) return Status.UNVERIFIED

        if (supporterFingerprints.any { it in TRUSTED_SHA256_FINGERPRINTS }) return Status.ACTIVE

        // Debuggable builds: also trust a supporter app signed by the same certificate as this EvoKB
        // build, so a locally signed test APK (same release keystore) verifies before the Play
        // app-signing fingerprint is known. Never granted in a production (non-debuggable) build.
        if (isDebuggable(context)) {
            val ownFingerprints = signingSha256Fingerprints(context, context.packageName)
            if (ownFingerprints.isNotEmpty() && supporterFingerprints.any { it in ownFingerprints }) {
                return Status.ACTIVE
            }
        }
        return Status.UNVERIFIED
    }

    private fun isDebuggable(context: Context): Boolean =
        (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0

    /** SHA-256 fingerprints (uppercase hex) of every certificate that signed [packageName]. */
    private fun signingSha256Fingerprints(context: Context, packageName: String): Set<String> {
        val pm = context.packageManager
        val certBytes: List<ByteArray> = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                @Suppress("DEPRECATION") // GET_SIGNING_CERTIFICATES needs the SigningInfo accessor below
                val info = pm.getPackageInfo(packageName, PackageManager.GET_SIGNING_CERTIFICATES)
                val signing = info.signingInfo ?: return emptySet()
                val signers = if (signing.hasMultipleSigners()) signing.apkContentsSigners
                    else signing.signingCertificateHistory
                signers?.map { it.toByteArray() }.orEmpty()
            } else {
                @Suppress("DEPRECATION", "PackageManagerGetSignatures")
                val info = pm.getPackageInfo(packageName, PackageManager.GET_SIGNATURES)
                @Suppress("DEPRECATION")
                info.signatures?.map { it.toByteArray() }.orEmpty()
            }
        }.getOrDefault(emptyList())

        val digest = MessageDigest.getInstance("SHA-256")
        return certBytes.mapNotNull { bytes ->
            runCatching { digest.digest(bytes).toHex() }.getOrNull().also { digest.reset() }
        }.toSet()
    }

    private fun ByteArray.toHex(): String =
        joinToString("") { "%02X".format(Locale.US, it) }
}
