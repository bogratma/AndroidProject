package com.simpleplayer.di

import android.content.Context
import androidx.room.Room
import com.simpleplayer.BuildConfig
import com.simpleplayer.data.connectivity.observeNetwork
import com.simpleplayer.data.local.CatalogDatabase
import com.simpleplayer.data.remote.CatalogRemote
import com.simpleplayer.data.remote.jamendo.JamendoDataSource
import com.simpleplayer.data.repository.DefaultTrackRepository
import com.simpleplayer.data.settings.CatalogSettings
import com.simpleplayer.search.domain.SearchSettings
import com.simpleplayer.search.domain.TrackRepository
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow

@Module
@InstallIn(SingletonComponent::class)
internal object CatalogModule {
    @Provides
    @Singleton
    fun database(@ApplicationContext context: Context) =
        Room.databaseBuilder(context, CatalogDatabase::class.java, "catalog.db")
            .addMigrations(
                CatalogDatabase.MIGRATION_1_2,
                CatalogDatabase.MIGRATION_2_3,
                CatalogDatabase.MIGRATION_3_4
            ).build()

    @Provides
    fun syncDao(database: CatalogDatabase) = database.syncTasks()

    @Provides
    @Singleton
    fun api() = JamendoDataSource.createApi(clientId = BuildConfig.JAMENDO_CLIENT_ID)

    @Provides
    fun remote(source: JamendoDataSource): CatalogRemote = source

    @Provides
    @Singleton
    fun repository(database: CatalogDatabase, remote: CatalogRemote): TrackRepository =
        DefaultTrackRepository(database, remote, BuildConfig.JAMENDO_CLIENT_ID)

    @Provides
    @Singleton
    fun settings(settings: CatalogSettings): SearchSettings = settings

    @Provides
    fun network(@ApplicationContext context: Context): Flow<Boolean> = observeNetwork(context)
}
