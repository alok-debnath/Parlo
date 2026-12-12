package io.github.alokdebnath.parlo.core.model

/** One call in the phone's call history. */
data class CallLogEntry(
    val id: Long,
    val number: String,
    val presentation: NumberPresentation,
    val type: CallType,
    val dateMillis: Long,
    val durationSeconds: Long,
    val account: PhoneAccount?,
    /** The contact name Android cached when the call happened. */
    val cachedName: String?,
    val cachedNumberLabel: String?,
    val cachedPhotoUri: String?,
    /** True until the user has seen this missed call. */
    val isNew: Boolean,
    val isVideo: Boolean,
    /** Where the number is from, when Android knows ("California", "India"). */
    val location: String?,
)

enum class CallType { Incoming, Outgoing, Missed, Rejected, Blocked, Voicemail, AnsweredElsewhere }

val CallType.isMissedKind: Boolean get() = this == CallType.Missed || this == CallType.Rejected ||
    this == CallType.Blocked

/** Calls in a row from the same number, shown as one line with a count, as One UI does. */
data class CallLogGroup(val entries: List<CallLogEntry>) {
    val latest: CallLogEntry get() = entries.first()
    val count: Int get() = entries.size
    val key: Long get() = latest.id
}
