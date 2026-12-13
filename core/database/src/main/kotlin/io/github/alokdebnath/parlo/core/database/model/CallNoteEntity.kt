package io.github.alokdebnath.parlo.core.database.model

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/** A note typed on the call screen during one call. Kept until the call is deleted from the history. */
@Entity(tableName = "call_notes", indices = [Index(value = ["phone_number", "call_started_at"], unique = true)])
data class CallNoteEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "phone_number") val phoneNumber: String,
    /** When the call connected, in epoch millis. */
    @ColumnInfo(name = "call_started_at") val callStartedAtMillis: Long,
    @ColumnInfo(name = "note") val note: String,
    @ColumnInfo(name = "saved_at") val savedAtMillis: Long,
)
