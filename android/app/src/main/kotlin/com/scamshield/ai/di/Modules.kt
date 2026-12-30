package com.scamshield.ai.di

import android.content.Context
import androidx.room.Room
import com.scamshield.ai.data.*
import com.scamshield.engine.Analyzer
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DataModule {
    @Provides @Singleton fun db(@ApplicationContext c: Context): AppDatabase = Room.databaseBuilder(c, AppDatabase::class.java, "scamshield.db").addMigrations(MIGRATION_1_2, MIGRATION_2_3).build()
    @Provides fun scans(d: AppDatabase) = d.scans()
    @Provides fun alerts(d: AppDatabase) = d.alerts()
    @Provides fun reports(d: AppDatabase) = d.reports()
    @Provides fun events(d: AppDatabase) = d.events()
    @Provides @Singleton fun engine(rules: Rules): Analyzer = rules.engine()
}

@Module
@InstallIn(SingletonComponent::class)
interface BindModule {
    @Binds fun crypto(b: KeystoreCryptoBox): CryptoBox
    @Binds fun settings(b: DataStoreSettings): SettingsStore
    @Binds fun waiting(b: DataStoreWaiting): WaitingStore
    @Binds fun deep(b: Strong): Deep
    @Binds fun account(b: SealedAccountStore): AccountStore
    @Binds fun remote(b: RetrofitAnalyzer): RemoteAnalyzer
}
