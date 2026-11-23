package com.cycoel.gymtracker.data.local.migration

import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.cycoel.gymtracker.data.local.database.GymTrackerDatabase
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * On-device Room MigrationTestHelper harness (TA §12, §14).
 * Verifies baseline schema v1 creation and serves as the test anchor for all future v1->v2+ migrations.
 */
@RunWith(AndroidJUnit4::class)
class GymTrackerMigrationInstrumentedTest {

    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        GymTrackerDatabase::class.java,
    )

    @Test
    fun createDatabaseV1_succeeds() {
        helper.createDatabase(TEST_DB_NAME, GymTrackerDatabase.SCHEMA_VERSION).use { db ->
            // Baseline schema v1 created cleanly from exported Room JSON schema.
            db.query("SELECT COUNT(*) FROM exercises").close()
        }
    }

    companion object {
        private const val TEST_DB_NAME = "gym-tracker-migration-test.db"
    }
}
