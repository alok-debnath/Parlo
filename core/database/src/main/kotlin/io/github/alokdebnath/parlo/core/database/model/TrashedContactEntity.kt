package io.github.alokdebnath.parlo.core.database.model

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/** A deleted contact, kept as a vCard so it can be restored. */
@Entity(tableName = "trashed_contacts", indices = [Index("deleted_at")])
data class TrashedContactEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "name") val name: String,
    @ColumnInfo(name = "vcard") val vCard: String,
    @ColumnInfo(name = "deleted_at") val deletedAtMillis: Long,
)
