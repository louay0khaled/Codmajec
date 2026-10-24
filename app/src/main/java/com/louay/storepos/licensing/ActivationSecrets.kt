package com.louay.storepos.licensing

/**
 * The activation HMAC key, stored XOR-masked so the raw key bytes never
 * appear in the APK as a contiguous literal. The owner's private generator
 * holds the same key and produces identical codes fully offline.
 */
object ActivationSecrets {

    private val MASK = byteArrayOf(-86, 50, 108, -76, 80, 71, -38, 16)

    private val MASKED_KEY = byteArrayOf(
        -58, -120, 104, -36, 120, -78, 0, 86,
        -100, -115, 113, 93, -11, -34, -32, -44,
        -124, 15, -98, -114, 20, 75, 3, 94,
        55, -84, -95, -82, -94, 71, 64, 11
    )

    fun key(): ByteArray =
        ByteArray(MASKED_KEY.size) { i -> (MASKED_KEY[i].toInt() xor MASK[i % 8].toInt()).toByte() }
}
