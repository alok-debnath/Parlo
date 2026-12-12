package io.github.alokdebnath.parlo.core.data.repository

import io.github.alokdebnath.parlo.core.database.model.RecordingEntity
import io.github.alokdebnath.parlo.core.model.CallDirection
import kotlin.time.Duration.Companion.seconds
import org.junit.Assert.assertEquals
import org.junit.Test

class RecordingMappingTest {
    @Test
    fun entityMapsToModel() {
        val entity = RecordingEntity(
            id = 7,
            phoneNumber = "+911234567890",
            contactName = null,
            direction = "incoming",
            startedAtEpochMillis = 1_000,
            durationMillis = 42_000,
            filePath = "/recordings/7.m4a",
            sizeBytes = 2048,
        )

        val model = entity.toModel()

        assertEquals(7, model.id)
        assertEquals(CallDirection.Incoming, model.direction)
        assertEquals(42.seconds, model.duration)
        assertEquals(1_000, model.startedAt.toEpochMilliseconds())
    }
}
