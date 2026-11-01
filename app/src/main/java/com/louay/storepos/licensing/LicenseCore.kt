package com.louay.storepos.licensing

import java.math.BigInteger
import java.security.MessageDigest
import java.text.Normalizer
import java.time.LocalDate
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * Pure-JVM activation-code core (no Android imports — the same math runs in
 * the owner's private generator). A code is an HMAC-SHA256 over
 * «shop name | phone | month» keyed by [ActivationSecrets]; its top 80 bits
 * render as 16 Crockford-Base32 chars in XXXX-XXXX-XXXX-XXXX form. Codes
 * look random, cannot be pattern-analyzed, and cannot be guessed: without
 * the key there is no way to derive a valid code for any shop or month.
 * Verification is 100% offline.
 */
object LicenseCore {

    const val ALPHABET = "0123456789ABCDEFGHJKMNPQRSTVWXYZ"

    /** Canonical shop-name form: Unicode NFC, whitespace runs collapsed, trimmed. */
    fun normalizeShopName(raw: String): String =
        Normalizer.normalize(raw, Normalizer.Form.NFC)
            .replace(Regex("\\s+"), " ")
            .trim()

    /**
     * Canonical phone form: digits only, international Syrian prefixes
     * (+963 / 00963) folded back to the local 0… form the owner typed.
     */
    fun normalizePhone(raw: String): String {
        val digits = raw.filter { it.isDigit() }
        return when {
            digits.startsWith("00963") -> "0" + digits.drop(5)
            digits.startsWith("963") && digits.length == 12 -> "0" + digits.drop(3)
            else -> digits
        }
    }

    /** The activation code for one shop identity and one month ("YYYY-MM"). */
    fun codeFor(name: String, phone: String, yearMonth: String): String {
        val payload = "${normalizeShopName(name)}|${normalizePhone(phone)}|$yearMonth"
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(ActivationSecrets.key(), "HmacSHA256"))
        val digest = mac.doFinal(payload.toByteArray(Charsets.UTF_8))
        // Top 80 bits of the MAC as one big-endian value, sliced into 5-bit groups.
        val value = BigInteger(1, digest.copyOfRange(0, 10))
        val raw = buildString(16) {
            for (i in 0 until 16) {
                val index = ((value shr (75 - 5 * i)) and BigInteger.valueOf(31L)).toInt()
                append(ALPHABET[index])
            }
        }
        return raw.chunked(4).joinToString("-")
    }

    /** What the user typed, canonicalized: uppercase, dashes and spaces removed. */
    fun normalizeCodeInput(raw: String): String =
        raw.uppercase().replace("-", "").replace(Regex("\\s+"), "")

    /**
     * SUNSET for this legacy format: the last epoch day on which an
     * HMAC code may still be redeemed (2027-01-31, inclusive). After
     * this day only developer-signed tokens ([SignedToken]) activate
     * the app, for redemption and for PIN-recovery identity checks
     * alike — the shared secret then stops being a live forgery
     * target even though its bytes still ship in the APK as dead
     * weight. The comparison belongs to the pure
     * core so it runs identically in the JVM test harness; callers
     * pass the manager's trusted effective day (wall clock clamped by
     * the max-seen day, floored by the elapsed-realtime anchor), never
     * a raw wall-clock date, so rolling the device date back cannot
     * resurrect the legacy format past its sunset.
     */
    val LEGACY_SUNSET_DAY: Long = LocalDate.of(2027, 1, 31).toEpochDay()

    /** True while legacy HMAC codes remain redeemable on [effectiveDay]. */
    fun legacyCodesAccepted(effectiveDay: Long): Boolean = effectiveDay <= LEGACY_SUNSET_DAY

    /** Constant-time-ish comparison of a typed code against the expected one. */
    fun matches(input: String, name: String, phone: String, yearMonth: String): Boolean {
        val typed = normalizeCodeInput(input).toByteArray(Charsets.UTF_8)
        val expected = normalizeCodeInput(codeFor(name, phone, yearMonth)).toByteArray(Charsets.UTF_8)
        return MessageDigest.isEqual(typed, expected)
    }
}
