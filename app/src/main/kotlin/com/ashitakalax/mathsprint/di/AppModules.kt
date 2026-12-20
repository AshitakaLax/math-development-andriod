package com.ashitakalax.mathsprint.di

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStoreFile
import androidx.room.Room
import com.ashitakalax.mathsprint.data.db.MathSprintDatabase
import com.ashitakalax.mathsprint.data.repository.RoomAchievementRepository
import com.ashitakalax.mathsprint.data.repository.RoomCosmeticRepository
import com.ashitakalax.mathsprint.data.repository.RoomLevelRepository
import com.ashitakalax.mathsprint.data.repository.RoomProfileRepository
import com.ashitakalax.mathsprint.data.repository.RoomProgressRepository
import com.ashitakalax.mathsprint.data.settings.DataStoreSettingsRepository
import com.ashitakalax.mathsprint.domain.repository.AchievementRepository
import com.ashitakalax.mathsprint.domain.repository.CosmeticRepository
import com.ashitakalax.mathsprint.domain.repository.LevelRepository
import com.ashitakalax.mathsprint.domain.repository.ProfileRepository
import com.ashitakalax.mathsprint.domain.repository.ProgressRepository
import com.ashitakalax.mathsprint.domain.repository.SettingsRepository
import com.ashitakalax.mathsprint.domain.usecase.Clock
import com.ashitakalax.mathsprint.domain.usecase.SystemClock
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import javax.inject.Qualifier
import javax.inject.Singleton

/** A scope that lives as long as the app, for work that outlives a screen. */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class ApplicationScope

@Module
@InstallIn(SingletonComponent::class)
object DataModule {
    @Provides
    @Singleton
    fun database(@ApplicationContext context: Context): MathSprintDatabase =
        Room.databaseBuilder(context, MathSprintDatabase::class.java, MathSprintDatabase.NAME).build()

    @Provides
    @Singleton
    fun preferences(@ApplicationContext context: Context): DataStore<Preferences> =
        PreferenceDataStoreFactory.create { context.preferencesDataStoreFile("app_preferences") }

    @Provides
    @Singleton
    @ApplicationScope
    fun applicationScope(): CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
}

@Module
@InstallIn(SingletonComponent::class)
abstract class BindingsModule {
    @Binds abstract fun profiles(impl: RoomProfileRepository): ProfileRepository

    @Binds abstract fun progress(impl: RoomProgressRepository): ProgressRepository

    @Binds abstract fun levels(impl: RoomLevelRepository): LevelRepository

    @Binds abstract fun achievements(impl: RoomAchievementRepository): AchievementRepository

    @Binds abstract fun cosmetics(impl: RoomCosmeticRepository): CosmeticRepository

    @Binds abstract fun settings(impl: DataStoreSettingsRepository): SettingsRepository

    @Binds abstract fun clock(impl: SystemClock): Clock
}
