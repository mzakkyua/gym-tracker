package com.cycoel.gymtracker.core.common

import java.util.UUID

/**
 * Generates stable, unique entity IDs.
 * PRD §5.1 / HANDOFF §5: stable IDs must never be reused after permanent deletion.
 */
interface IdGenerator {
    fun nextId(): String
}

class UuidGenerator : IdGenerator {
    override fun nextId(): String = UUID.randomUUID().toString()
}
