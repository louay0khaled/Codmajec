package com.louay.storepos.util

import java.math.BigDecimal
import java.math.RoundingMode

/**
 * Dual-currency core (v1.2-dev.3) — the SINGLE source for every SYP/USD
 * conversion and format in the app. No screen, renderer or export does its
 * own FX math; they all call here.
 *
 * The model (dual-currency spec, owner-approved 2026-10-24):
 *  - OLD Syrian pounds are the canonical accounting currency: every ledger,
 *    debt, report and stored total/paid/remaining in the DB is SYP-old.
 *  - The NEW lira is a pure display scale: new = old ÷ 100 (the site's own
 *    relation, and the fetcher's parse sanity check).
 *  - USD figures derive from the SAVED quote ([RateQuote]): display and
 *    sales convert at the quote's SELL-old rate, purchase costs at its
 *    BUY-old rate. An invoice issued in USD snapshots both rates (plus its
 *    USD total) at issue time, so its figures never drift with later rates.
 *
 * Rounding rule: USD amounts are rounded to cents (2dp, HALF_UP) at the
 * moment they are DISPLAYED or ENTERED. The canonical SYP values are never
 * rounded through USD: a payment typed in USD converts back at the same
 * captured rate (usd × rate) and is stored in SYP at full precision, so
 * total − paid − remaining always reconciles exactly in SYP; a displayed
 * USD remainder is derived from the stored SYP remainder at the invoice's
 * own captured rate, never from subtracting rounded USD figures.
 */
object Currency {

    /** Stored invoice currency codes (DB v7 `currency` column). */
    const val SYP = "SYP"
    const val USD = "USD"

    /** OLD → NEW lira (display scale only). */
    fun sypToNew(sypOld: Double): Double = sypOld / 100.0

    /** OLD lira → USD at [sellOldRate] (SYP-old per 1 USD); null on a missing/implausible rate. */
    fun sypToUsd(sypOld: Double, sellOldRate: Double?): Double? =
        if (sellOldRate != null && sellOldRate > 0.0) sypOld / sellOldRate else null

    /** USD → OLD lira at [rate] (whichever side's captured rate applies). */
    fun usdToSyp(usd: Double, rate: Double): Double = usd * rate

    /** Rounds a USD figure to cents — the only USD precision the app ever shows or stores. */
    fun roundUsd(value: Double): Double =
        BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP).toDouble()

    /** «$1,234.56» — dollar sign + the app's standard 2dp grouped number. */
    fun moneyUsd(value: Double): String = "$" + Numbers.money(roundUsd(value))

    /** A USD amount converted from OLD lira at [sellOldRate], formatted; null when no rate. */
    fun moneyUsdFromSyp(sypOld: Double, sellOldRate: Double?): String? =
        sypToUsd(sypOld, sellOldRate)?.let { moneyUsd(it) }

    /** OLD lira shown on the NEW scale: «1,234.56 ل.س جديدة». */
    fun moneyNew(sypOld: Double): String = Numbers.money(sypToNew(sypOld)) + " ل.س جديدة"

    /**
     * The compact secondary price line shown under an OLD-lira price when
     * the USD feature is on and a quote exists: new-lira equivalent first,
     * then the USD equivalent — «≈ 756.00 ل.س جديدة • $5.34». Null when
     * there is no usable rate (callers then render exactly the pre-dev.3
     * single-price display — no invented numbers, ever).
     */
    fun secondaryLine(sypOld: Double, sellOldRate: Double?): String? {
        val usd = moneyUsdFromSyp(sypOld, sellOldRate) ?: return null
        return "≈ ${moneyNew(sypOld)} • $usd"
    }
}
