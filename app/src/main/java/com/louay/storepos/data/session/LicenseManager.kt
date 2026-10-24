package com.louay.storepos.data.session

import com.louay.storepos.licensing.LicenseCore
import java.time.LocalDate
import java.time.YearMonth
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Subscription state for the POS gate. Active = a monthly code was verified
 * for the CURRENT shop identity; Trial = the 3 free calendar days from
 * first run; Expired = neither. A stored month also covers its first
 * 3 days of the following month (grace into the renewal).
 */
sealed interface LicenseStatus {
    data class Active(val throughMonth: String) : LicenseStatus
    data class Trial(val daysLeft: Int) : LicenseStatus
    data class Expired(val wasActive: Boolean) : LicenseStatus
}

/** Selling (POS checkout) is the ONLY gated capability in the app. */
val LicenseStatus.canSell: Boolean
    get() = this is LicenseStatus.Active || this is LicenseStatus.Trial

/** Outcome of one activation attempt (see [LicenseManager.verify]). */
sealed interface VerifyResult {
    data object SUCCESS : VerifyResult
    data object WRONG : VerifyResult
    data class LOCKED(val minutesLeft: Int) : VerifyResult
    data object NO_PROFILE : VerifyResult
}

/**
 * Offline licensing engine: owns the trial clock (with a last-seen-day
 * rollback guard), the activation snapshot, and the attempt throttle.
 * Verification is fully offline — codes are checked by [LicenseCore]
 * against the current profile identity. The state recomputes whenever the
 * profile or the persisted license prefs change (and at app start, when
 * this manager is created); a midnight rollover mid-session is picked up
 * on the next recompute/restart.
 */
class LicenseManager(
    private val settingsRepository: SettingsRepository,
    private val sessionRepository: SessionRepository,
    scope: CoroutineScope
) {

    private val _state = MutableStateFlow<LicenseStatus>(LicenseStatus.Trial(daysLeft = 3))
    val state: StateFlow<LicenseStatus> = _state.asStateFlow()

    private val _profile = MutableStateFlow(SessionState())
    val profile: StateFlow<SessionState> = _profile.asStateFlow()

    init {
        scope.launch {
            combine(sessionRepository.session, settingsRepository.licensePrefs) { profile, prefs ->
                profile to prefs
            }.collect { (profile, prefs) ->
                _profile.value = profile
                val (status, updated) = compute(profile, prefs)
                if (updated != prefs) settingsRepository.saveLicensePrefs(updated)
                _state.value = status
            }
        }
    }

    /**
     * Pure status computation; the second element is the prefs copy with
     * the guarded clock advanced (first-run stamped once, last-seen moved
     * forward only) for the caller to persist when it differs.
     */
    private fun compute(profile: SessionState, prefs: LicensePrefs): Pair<LicenseStatus, LicensePrefs> {
        var p = prefs
        val today = LocalDate.now()
        val lastSeen = if (p.lastSeenDay > 0L) LocalDate.ofEpochDay(p.lastSeenDay) else today
        val effective = if (today.isAfter(lastSeen)) today else lastSeen
        if (p.firstRunDay == 0L) p = p.copy(firstRunDay = effective.toEpochDay())
        if (p.lastSeenDay != effective.toEpochDay()) p = p.copy(lastSeenDay = effective.toEpochDay())

        val storedMonth = p.month.takeIf { it.isNotBlank() }
            ?.let { runCatching { YearMonth.parse(it) }.getOrNull() }
        val snapshotMatches = storedMonth != null &&
            profile.storeName.isNotBlank() &&
            LicenseCore.normalizeShopName(p.name) == LicenseCore.normalizeShopName(profile.storeName) &&
            LicenseCore.normalizePhone(p.phone) == LicenseCore.normalizePhone(profile.ownerPhone)
        val currentMonth = YearMonth.from(effective)
        val status = when {
            snapshotMatches && storedMonth != null &&
                (currentMonth <= storedMonth ||
                    (currentMonth == storedMonth.plusMonths(1) && effective.dayOfMonth <= 3)) ->
                LicenseStatus.Active(throughMonth = p.month)

            effective.toEpochDay() <= p.firstRunDay + 2 ->
                LicenseStatus.Trial(daysLeft = (p.firstRunDay + 3 - effective.toEpochDay()).toInt())

            else -> LicenseStatus.Expired(wasActive = storedMonth != null)
        }
        return status to p
    }

    /**
     * Checks a typed code against the current profile identity for the
     * current month — plus the PREVIOUS month during its 3 grace days (the
     * code that carries the grace). Success stores the matched month and
     * the raw identity snapshot and clears the throttle. Failures count
     * toward a lockout: 5 fails → 15 minutes, 8 fails → 60 minutes.
     */
    suspend fun verify(rawCode: String): VerifyResult {
        val prefs = settingsRepository.licensePrefs.first()
        val nowMs = System.currentTimeMillis()
        if (nowMs < prefs.lockoutUntil) {
            return VerifyResult.LOCKED(minutesLeft = ceilMinutes(prefs.lockoutUntil - nowMs))
        }
        val profile = sessionRepository.session.first()
        if (profile.storeName.isBlank() || profile.ownerPhone.isBlank()) {
            return VerifyResult.NO_PROFILE
        }
        // Advance the guarded clock exactly as the status computation does,
        // so the month window below is the same one the status shows.
        val (_, base) = compute(profile, prefs)
        val effective = LocalDate.ofEpochDay(base.lastSeenDay)
        val currentMonth = YearMonth.from(effective)
        val acceptableMonths = buildList {
            add(currentMonth)
            if (effective.dayOfMonth <= 3) add(currentMonth.minusMonths(1))
        }
        for (month in acceptableMonths) {
            if (LicenseCore.matches(rawCode, profile.storeName, profile.ownerPhone, month.toString())) {
                settingsRepository.saveLicensePrefs(
                    base.copy(
                        month = month.toString(),
                        name = profile.storeName,
                        phone = profile.ownerPhone,
                        fails = 0,
                        lockoutUntil = 0L
                    )
                )
                return VerifyResult.SUCCESS
            }
        }
        val fails = base.fails + 1
        var lockoutUntil = base.lockoutUntil
        var triggeredMinutes = 0
        when {
            fails >= 8 -> {
                lockoutUntil = nowMs + 60 * 60_000L
                triggeredMinutes = 60
            }
            fails >= 5 -> {
                lockoutUntil = nowMs + 15 * 60_000L
                triggeredMinutes = 15
            }
        }
        settingsRepository.saveLicensePrefs(base.copy(fails = fails, lockoutUntil = lockoutUntil))
        return if (triggeredMinutes > 0) {
            VerifyResult.LOCKED(minutesLeft = triggeredMinutes)
        } else {
            VerifyResult.WRONG
        }
    }

    private fun ceilMinutes(msLeft: Long): Int =
        ((msLeft + 59_999L) / 60_000L).toInt().coerceAtLeast(1)
}
