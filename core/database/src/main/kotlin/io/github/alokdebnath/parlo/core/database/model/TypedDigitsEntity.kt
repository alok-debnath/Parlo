package io.github.alokdebnath.parlo.core.database.model

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/** What was typed on the in-call keypad during one call, kept for a few days to show in Recents. */
@Entity(tableName = "typed_digits", indices = [Index("saved_at")])
data class TypedDigitsEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "phone_number") val phoneNumber: String,
    /** When the call connected, in epoch millis. */
    @ColumnInfo(name = "call_started_at") val callStartedAtMillis: Long,
    @ColumnInfo(name = "digits") val digits: String,
    @ColumnInfo(name = "saved_at") val savedAtMillis: Long,
)
