package com.example.passportcheck

import com.vendid.passport.VendIdVerify

/** Where the sample's key comes from, and what it says when there is none. */
object ApiKeySetup {

    const val MISSING = "VendID API key missing. Set VENDID_API_KEY in local.properties or as an environment variable."

    /** The key the field starts with: the build's (local.properties `vendid.apiKey` or env VENDID_API_KEY), else one typed earlier. */
    fun initial(built: String, typedBefore: String?): String = built.trim().ifEmpty { typedBefore?.trim().orEmpty() }

    /** Start is enabled only with a key. */
    fun canStart(key: String): Boolean = key.isNotBlank()

    /** The SDK's answer to a run without a key → the same dialog; anything else → null. */
    fun dialogFor(result: VendIdVerify.Result?): String? =
        MISSING.takeIf { result == VendIdVerify.Result.Failed(VendIdVerify.MISSING_API_KEY) }
}
