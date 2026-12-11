package com.example.passportcheck

import com.vendid.passport.VendIdVerify
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ApiKeySetupTest {

    @Test
    fun `the built-in key fills the field and allows Start`() {
        assertEquals("vid_built", ApiKeySetup.initial("vid_built", "vid_typed"))
        assertTrue(ApiKeySetup.canStart("vid_built"))
    }

    @Test
    fun `no built-in key - a key typed earlier, else empty and Start off`() {
        assertEquals("vid_typed", ApiKeySetup.initial("", "vid_typed"))
        assertEquals("", ApiKeySetup.initial("", null))
        assertFalse(ApiKeySetup.canStart(""))
        assertFalse(ApiKeySetup.canStart("   "))
    }

    @Test
    fun `the SDK's missing_api_key answer shows the dialog, nothing else does`() {
        assertEquals(
            "VendID API key missing. Set VENDID_API_KEY in local.properties or as an environment variable.",
            ApiKeySetup.dialogFor(VendIdVerify.Result.Failed(VendIdVerify.MISSING_API_KEY)),
        )
        assertNull(ApiKeySetup.dialogFor(VendIdVerify.Result.Cancelled))
        assertNull(ApiKeySetup.dialogFor(null))
    }
}
