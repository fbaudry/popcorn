package com.popcorn.live.update

import android.content.pm.Signature
import org.junit.Assert.assertThrows
import org.junit.Test

class UpdateSignersTest {
    private val a = Signature(byteArrayOf(1))
    private val b = Signature(byteArrayOf(2))
    private val trusted = arrayOf(a)

    @Test fun missingArchiveInfoCanUseMatchingLegacySigner() {
        checkUpdateSigners(trusted, null, true) { arrayOf(a) }
    }

    @Test fun matchingModernSignersNeedNoFallback() {
        checkUpdateSigners(arrayOf(a, b), arrayOf(b, a), true) { error("Unexpected fallback") }
    }

    @Test fun mismatchesAndEmptyArraysNeverTriggerFallback() {
        for (candidate in listOf(arrayOf(b), arrayOf(a, b), emptyArray())) {
            assertThrows(IllegalArgumentException::class.java) {
                checkUpdateSigners(trusted, candidate, true) { error("Unexpected fallback") }
            }
        }
    }

    @Test fun missingOrDifferentLegacySignersFail() {
        for (legacy in listOf(null, emptyArray(), arrayOf(b))) {
            assertThrows(IllegalArgumentException::class.java) {
                checkUpdateSigners(trusted, null, true) { legacy }
            }
        }
    }

    @Test fun noFallbackOnOtherDevicesOrWithoutTrustedSigner() {
        assertThrows(IllegalArgumentException::class.java) {
            checkUpdateSigners(trusted, null, false) { error("Unexpected fallback") }
        }
        assertThrows(IllegalArgumentException::class.java) {
            checkUpdateSigners(null, null, true) { error("Unexpected fallback") }
        }
    }
}
