package com.popcorn.live.update

import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.os.Build
import java.io.File

/**
 * Call after checking the APK digest, package name and version.
 * The installed package is always the trust reference.
 */
@Suppress("DEPRECATION")
internal fun requireMatchingUpdateSigners(
    pm: PackageManager,
    apk: File,
    archive: PackageInfo,
    installed: PackageInfo,
) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
        checkUpdateSigners(installed.signatures, archive.signatures, false) { null }
        return
    }
    val trusted = installed.signingInfo?.apkContentsSigners
    val candidate = archive.signingInfo?.apkContentsSigners
    val fireOs7 = Build.VERSION.SDK_INT == Build.VERSION_CODES.P &&
        Build.MANUFACTURER.equals("Amazon", ignoreCase = true)

    checkUpdateSigners(trusted, candidate, fireOs7 && archive.signingInfo == null) {
        // Fire OS 7 can omit signingInfo for archives even when explicitly requested.
        val legacy = requireNotNull(pm.getPackageArchiveInfo(apk.path, PackageManager.GET_SIGNATURES))
        require(legacy.packageName == archive.packageName &&
            legacy.longVersionCode == archive.longVersionCode &&
            legacy.versionName == archive.versionName)
        legacy.signatures
    }
}

internal fun checkUpdateSigners(
    trusted: Array<Signature>?,
    candidate: Array<Signature>?,
    allowLegacyRead: Boolean,
    readLegacy: () -> Array<Signature>?,
) {
    require(!trusted.isNullOrEmpty()) { "Missing installed signer" }
    val actual = if (candidate == null && allowLegacyRead) readLegacy() else candidate
    require(!actual.isNullOrEmpty()) { "Missing APK signer" }
    require(actual.toSet() == trusted.toSet()) { "APK signer mismatch" }
}
