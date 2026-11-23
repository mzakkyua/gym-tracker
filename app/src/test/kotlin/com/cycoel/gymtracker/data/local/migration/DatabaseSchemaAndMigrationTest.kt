package com.cycoel.gymtracker.data.local.migration

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.cycoel.gymtracker.data.local.database.GymTrackerDatabase
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Verifies Room schema export, migration registry wiring, and clean DB open on schema version 1.
 * When schema version is bumped to 2+, add explicit MigrationTestHelper upgrade tests here
 * and in androidTest/GymTrackerMigrationInstrumentedTest.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class DatabaseSchemaAndMigrationTest {

    @Test
    fun exportedSchemaV1_existsAndContainsAllExpectedTables() {
        val relativePath = "${GymTrackerDatabase::class.java.name}/${GymTrackerDatabase.SCHEMA_VERSION}.json"
        val schemaFile = listOf(
            File("schemas/$relativePath"),
            File("app/schemas/$relativePath"),
        ).firstOrNull { it.isFile }
            ?: error("Exported Room schema not found at schemas/$relativePath (cwd=${File(".").absolutePath})")

        val schemaJson = schemaFile.readText()
        assertTrue(schemaJson.contains("\"version\": ${GymTrackerDatabase.SCHEMA_VERSION}"))

        val expectedTables = listOf(
            "exercises",
            "categories",
            "exercise_categories",
            "workout_plans",
            "workout_plan_exercises",
            "workout_sessions",
            "workout_session_exercises",
            "workout_sets",
            "active_workout_draft",
            "active_draft_exercises",
            "active_draft_sets",
            "personal_record_projections",
        )
        expectedTables.forEach { tableName ->
            assertTrue(
                "Expected table '$tableName' in exported Room schema ${schemaFile.path}",
                schemaJson.contains("\"tableName\": \"$tableName\""),
            )
        }
    }

    @Test
    fun databaseBuilder_opensCleanlyWithRegisteredMigrations_andNoDestructiveFallback() {
        val context: Context = ApplicationProvider.getApplicationContext()
        val db = Room.inMemoryDatabaseBuilder(context, GymTrackerDatabase::class.java)
            .addMigrations(*DatabaseMigrations.ALL_MIGRATIONS)
            .allowMainThreadQueries()
            .build()
        try {
            assertEquals(GymTrackerDatabase.SCHEMA_VERSION, db.openHelper.readableDatabase.version)
        } finally {
            db.close()
        }
    }
}
