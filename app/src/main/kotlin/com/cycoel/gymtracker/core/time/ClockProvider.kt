package com.cycoel.gymtracker.core.time

import java.time.ZoneId
import java.time.Instant

/**
 * Time abstraction so persistence timestamps and timezone snapshots remain deterministic in tests.
 */
interface ClockProvider {
    fun nowEpochMs(): Long
    fun currentZoneId(): ZoneId
    fun currentUtcOffsetSeconds(epochMs: Long = nowEpochMs()): Int =
        currentZoneId().rules.getOffset(Instant.ofEpochMilli(epochMs)).totalSeconds
}

class SystemClockProvider : ClockProvider {
    override fun nowEpochMs(): Long = System.currentTimeMillis()
    override fun currentZoneId(): ZoneId = ZoneId.systemDefault()
}
