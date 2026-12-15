package io.github.alokdebnath.parlo.core.messaging.di

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import io.github.alokdebnath.parlo.core.messaging.DefaultMessageSending
import io.github.alokdebnath.parlo.core.messaging.MessageSending
import io.github.alokdebnath.parlo.core.messaging.MessagesRepository
import io.github.alokdebnath.parlo.core.messaging.TelephonyMessagesRepository

@Module
@InstallIn(SingletonComponent::class)
internal abstract class MessagingModule {
    @Binds
    abstract fun bindMessagesRepository(impl: TelephonyMessagesRepository): MessagesRepository

    @Binds
    abstract fun bindMessageSending(impl: DefaultMessageSending): MessageSending
}
