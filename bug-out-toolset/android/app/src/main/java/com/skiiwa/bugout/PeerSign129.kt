package com.skiiwa.bugout

import android.content.Context
import android.content.pm.PackageManager
import java.io.File

/**
 * vc129 W-2 (Saxon): a release build never installs a debug-signed APK from a peer without an explicit confirm.
 * Unknown signer (unreadable APK) is refused in release. Debug builds allow (developer phones).
 */
object PeerSign129 {
    enum class Policy { ALLOW, CONFIRM, REFUSE }
    const val CONFIRM_TEXT = "This copy is a developer build signed with a debug key. Only install it if it came from a team phone."
    const val REFUSED = "This copy's signature can't be read, so it won't be installed. Ask for a release build."
    /** [peerDebug]: true = debug-signed, false = release-signed, null = unreadable. */
    fun policy(selfRelease: Boolean, peerDebug: Boolean?): Policy = when {
        !selfRelease -> Policy.ALLOW
        peerDebug == null -> Policy.REFUSE
        peerDebug -> Policy.CONFIRM
        else -> Policy.ALLOW }
    /** The Android debug keystore subject is "C=US, O=Android, CN=Android Debug". */
    fun isDebugSubject(subject: String): Boolean = subject.contains("CN=Android Debug", ignoreCase = true)
    fun apkIsDebugSigned(ctx: Context, apk: File): Boolean? = runCatching {
        @Suppress("DEPRECATION") val sigs = if (android.os.Build.VERSION.SDK_INT >= 28)
            ctx.packageManager.getPackageArchiveInfo(apk.path, PackageManager.GET_SIGNING_CERTIFICATES)?.signingInfo?.apkContentsSigners
        else ctx.packageManager.getPackageArchiveInfo(apk.path, PackageManager.GET_SIGNATURES)?.signatures
        if (sigs.isNullOrEmpty()) return null
        val cf = java.security.cert.CertificateFactory.getInstance("X.509")
        sigs.any { s -> isDebugSubject((cf.generateCertificate(s.toByteArray().inputStream()) as java.security.cert.X509Certificate).subjectX500Principal.name) }
    }.getOrNull()
}
