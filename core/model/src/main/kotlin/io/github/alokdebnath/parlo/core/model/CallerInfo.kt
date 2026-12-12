package io.github.alokdebnath.parlo.core.model

/** What Parlo knows about whoever is on the other end of a number. */
data class CallerInfo(
    val number: String,
    val contactId: Long?,
    val name: String?,
    val photoUri: String?,
    /** The number's label in the contact, such as "Mobile" or "Work". */
    val numberLabel: String?,
) {
    companion object {
        fun unknown(number: String) = CallerInfo(number, null, null, null, null)
    }
}
