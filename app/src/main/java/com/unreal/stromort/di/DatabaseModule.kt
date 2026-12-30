package com.unreal.stromort.di

import android.content.Context
import androidx.room.Room
import com.unreal.stromort.data.local.StationDao
import com.unreal.stromort.data.local.StromOrtDatabase
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): StromOrtDatabase =
        Room.databaseBuilder(
            context,
            StromOrtDatabase::class.java,
            "stromort.db"
        ).build()

    @Provides
    fun provideStationDao(database: StromOrtDatabase): StationDao =
        database.stationDao()
}