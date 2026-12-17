package com.emusetup.app.core.di

import android.content.Context
import androidx.room.Room
import com.emusetup.app.core.data.EmuSetupDatabase
import com.emusetup.app.core.data.EmulatorInstallStateDao
import com.emusetup.app.core.data.OperationLogDao
import com.emusetup.app.core.data.OperationLogger
import com.emusetup.app.core.download.AndroidApkInspector
import com.emusetup.app.core.download.ResumableDownloader
import com.emusetup.app.core.providers.ForgejoReleaseProvider
import com.emusetup.app.core.providers.GitHubReleaseProvider
import com.emusetup.app.core.providers.ReleaseProvider
import com.emusetup.app.core.providers.RetroArchBuildbotProvider
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object CoreModule {

    @Provides
    @Singleton
    fun provideJson(): Json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    @Provides
    @Singleton
    fun provideOkHttpClient(): OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): EmuSetupDatabase =
        Room.databaseBuilder(context, EmuSetupDatabase::class.java, "emu_setup.db")
            .addMigrations(EmuSetupDatabase.MIGRATION_1_2)
            .fallbackToDestructiveMigration()
            .build()

    @Provides
    fun provideOperationLogDao(db: EmuSetupDatabase): OperationLogDao = db.operationLogDao()

    @Provides
    fun provideInstallStateDao(db: EmuSetupDatabase): EmulatorInstallStateDao = db.installStateDao()

    @Provides
    @Singleton
    fun provideOperationLogger(dao: OperationLogDao): OperationLogger = OperationLogger(dao)

    @Provides
    @Singleton
    fun provideResumableDownloader(client: OkHttpClient): ResumableDownloader =
        ResumableDownloader(client, allowCleartextInTests = false)

    @Provides
    @Singleton
    fun provideApkInspector(@ApplicationContext context: Context): AndroidApkInspector =
        AndroidApkInspector(context.packageManager)

    @Provides
    @IntoSet
    fun provideGitHubReleaseProvider(client: OkHttpClient, json: Json): ReleaseProvider =
        GitHubReleaseProvider(client, json)

    @Provides
    @IntoSet
    fun provideForgejoReleaseProvider(client: OkHttpClient, json: Json): ReleaseProvider =
        ForgejoReleaseProvider(client, json)

    @Provides
    @IntoSet
    fun provideRetroArchBuildbotProvider(client: OkHttpClient, json: Json): ReleaseProvider =
        RetroArchBuildbotProvider(client, json)
}
