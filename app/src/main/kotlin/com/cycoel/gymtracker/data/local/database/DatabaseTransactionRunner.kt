package com.cycoel.gymtracker.data.local.database

import androidx.room.withTransaction

/**
 * Abstraction for executing multi-DAO operations inside a single atomic Room transaction.
 */
interface DatabaseTransactionRunner {
    suspend fun <T> runInTransaction(block: suspend () -> T): T
}

class RoomDatabaseTransactionRunner(
    private val database: GymTrackerDatabase,
) : DatabaseTransactionRunner {
    override suspend fun <T> runInTransaction(block: suspend () -> T): T =
        database.withTransaction(block)
}
