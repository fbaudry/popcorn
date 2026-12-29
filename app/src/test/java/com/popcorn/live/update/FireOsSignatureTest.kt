package com.popcorn.live.update

import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.content.pm.SigningInfo
import com.popcorn.live.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadow.api.Shadow
import org.robolectric.shadows.ShadowApplicationPackageManager
import org.robolectric.shadows.ShadowBuild
import org.robolectric.shadows.ShadowSigningInfo
import java.io.File

@Suppress("DEPRECATION")
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], shadows = [FireOsSignatureTest.Packages::class])
class FireOsSignatureTest {
    private val context = RuntimeEnvironment.getApplication()
    private val file = File(context.cacheDir, "updates/popcorn.apk")
    private val trusted = Signature("aabb")
    private val other = Signature("ccdd")
    private val release = AppRelease(
        BuildConfig.VERSION_CODE + 1, "test", "https://github.com/fbaudry/popcorn/releases/download/test/Popcorn.apk",
        3, "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", "Test",
    )
    private val client = OkHttpClient.Builder().addInterceptor { chain ->
        Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(200).message("OK")
            .body("abc".toResponseBody()).build()
    }.build()
    private val updates = AppUpdates(context, client, Dispatchers.IO)

    @Before
    fun fireOsArchiveWithoutSigningInfo() {
        ShadowBuild.setManufacturer("Amazon")
        Packages.reads.clear()
        Packages.installed = PackageInfo().apply {
            packageName = "com.popcorn.live"
            versionCode = BuildConfig.VERSION_CODE
            signingInfo = signing(trusted)
        }
        Packages.archive = PackageInfo().apply {
            packageName = "com.popcorn.live"
            versionCode = release.versionCode
            versionName = release.versionName
            signatures = arrayOf(trusted)
        }
    }

    @Test
    fun missingArchiveSigningInfoCanUseTheMatchingLegacyCertificate() = runTest {
        assertEquals("abc", updates.download(release) {}.readText())
        assertEquals(listOf(PackageManager.GET_SIGNING_CERTIFICATES, PackageManager.GET_SIGNATURES), Packages.reads)
    }

    @Test
    fun anAvailableButDifferentSignerIsNeverRetried() = runTest {
        Packages.archive.signingInfo = signing(other)
        assertTrue(runCatching { updates.download(release) {} }.exceptionOrNull() is IllegalArgumentException)
        assertEquals(listOf(PackageManager.GET_SIGNING_CERTIFICATES), Packages.reads)
        assertFalse(file.exists())
    }

    @Test
    fun incompleteSigningInfoIsNotTreatedAsMissing() = runTest {
        Packages.archive.signingInfo = Shadow.newInstanceOf(SigningInfo::class.java)
        assertTrue(runCatching { updates.download(release) {} }.exceptionOrNull() is IllegalArgumentException)
        assertEquals(listOf(PackageManager.GET_SIGNING_CERTIFICATES), Packages.reads)
    }

    @Test
    fun legacySignatureMustBePresentAndExactlyMatchTheInstalledSet() = runTest {
        Packages.archive.signatures = null
        assertTrue(runCatching { updates.download(release) {} }.exceptionOrNull() is IllegalArgumentException)
        Packages.archive.signatures = arrayOf(other)
        assertTrue(runCatching { updates.download(release) {} }.exceptionOrNull() is IllegalArgumentException)
        Packages.installed.signingInfo = signing(trusted, other)
        Packages.archive.signatures = arrayOf(trusted)
        assertTrue(runCatching { updates.download(release) {} }.exceptionOrNull() is IllegalArgumentException)
        assertFalse(file.exists())
    }

    @Test
    fun missingInstalledSigningInfoCannotBeReplacedByALegacyValue() = runTest {
        Packages.installed.signingInfo = null
        Packages.installed.signatures = arrayOf(trusted)
        assertTrue(runCatching { updates.download(release) {} }.exceptionOrNull() is IllegalArgumentException)
        assertFalse(file.exists())
    }

    @Test
    fun nonAmazonDevicesDoNotReadLegacySignatures() = runTest {
        ShadowBuild.setManufacturer("Google")
        assertTrue(runCatching { updates.download(release) {} }.exceptionOrNull() is IllegalArgumentException)
        assertEquals(listOf(PackageManager.GET_SIGNING_CERTIFICATES), Packages.reads)
    }

    @Test
    @Config(sdk = [35])
    fun newerAmazonDevicesDoNotReadLegacySignatures() = runTest {
        assertTrue(runCatching { updates.download(release) {} }.exceptionOrNull() is IllegalArgumentException)
        assertEquals(listOf(PackageManager.GET_SIGNING_CERTIFICATES), Packages.reads)
    }

    private fun signing(vararg values: Signature): SigningInfo = Shadow.newInstanceOf(SigningInfo::class.java).also {
        Shadow.extract<ShadowSigningInfo>(it).setSignatures(values)
    }

    @Implements(className = "android.app.ApplicationPackageManager", isInAndroidSdk = false)
    class Packages : ShadowApplicationPackageManager() {
        companion object {
            val reads = mutableListOf<Int>()
            lateinit var installed: PackageInfo
            lateinit var archive: PackageInfo
        }

        @Implementation
        public override fun getPackageInfo(name: String, flags: Int): PackageInfo? {
            if (name == "com.popcorn.live" && flags == PackageManager.GET_SIGNING_CERTIFICATES) return installed
            return super.getPackageInfo(name, flags)
        }

        @Implementation
        public override fun getPackageArchiveInfo(path: String, flags: Int): PackageInfo {
            reads += flags
            return archive
        }
    }
}
