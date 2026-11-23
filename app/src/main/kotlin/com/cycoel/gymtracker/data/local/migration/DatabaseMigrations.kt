package com.cycoel.gymtracker.data.local.migration

import androidx.room.migration.Migration

/**
 * Central registry for all Room schema migrations (TA §12; HANDOFF §5).
 *
 * Guardrails:
 * - Never use fallbackToDestructiveMigration().
 * - Every version increment in GymTrackerDatabase MUST register an explicit migration here
 *   (or unambiguous AutoMigration) and add a corresponding migration test before shipping.
 */
object DatabaseMigrations {
    val ALL_MIGRATIONS: Array<Migration> = emptyArray()
}
