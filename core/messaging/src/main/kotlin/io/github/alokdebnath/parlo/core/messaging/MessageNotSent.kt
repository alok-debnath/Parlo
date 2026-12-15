package io.github.alokdebnath.parlo.core.messaging

/** A message that could not even be handed to the network; [reason] says why, for the user. */
class MessageNotSent(val reason: Reason, cause: Throwable? = null) : Exception(reason.name, cause) {
    enum class Reason {
        /** Only the default SMS app may send; Parlo isn't it. */
        NotDefaultApp,

        /** An attachment is bigger than the carrier takes in one message. */
        TooLarge,

        /** An attachment could not be read or prepared. */
        AttachmentUnreadable,

        /** The message store or the radio refused it. */
        Failed,
    }
}
