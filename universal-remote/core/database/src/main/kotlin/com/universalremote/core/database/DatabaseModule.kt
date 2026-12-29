package com.universalremote.core.database

import android.content.Context
import com.universalremote.core.database.catalog.CatalogDao
import com.universalremote.core.database.catalog.CatalogDatabase
import com.universalremote.core.database.user.UserDatabase
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
internal object DatabaseModule {
    @Provides
    @Singleton
    fun catalog(@ApplicationContext context: Context): CatalogDatabase = CatalogDatabase.open(context)

    @Provides
    fun catalogDao(database: CatalogDatabase): CatalogDao = database.dao()

    @Provides
    @Singleton
    fun user(@ApplicationContext context: Context): UserDatabase = UserDatabase.open(context)
}
