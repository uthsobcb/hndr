package dev.uthsob.hndr.app.di

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStore
import androidx.room.Room
import dev.uthsob.hndr.core.database.HackerDeckDatabase
import dev.uthsob.hndr.core.network.externalContentClient
import dev.uthsob.hndr.data.remote.HnApi
import dev.uthsob.hndr.data.remote.hnJson
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import okhttp3.Cache
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.io.File
import java.util.concurrent.TimeUnit
import javax.inject.Qualifier
import javax.inject.Singleton

/** OkHttp client for third-party article hosts (metadata, reader, images). */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class ExternalClient

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore("settings")

@Module
@InstallIn(SingletonComponent::class)
object AppModule {
    @Provides @Singleton
    fun okHttp(@ApplicationContext context: Context): OkHttpClient = OkHttpClient.Builder()
        .cache(Cache(File(context.cacheDir, "http"), 20L * 1024 * 1024))
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .callTimeout(20, TimeUnit.SECONDS)
        .build()

    @Provides @Singleton @ExternalClient
    fun externalClient(base: OkHttpClient): OkHttpClient = base.externalContentClient()

    @Provides @Singleton
    fun hnApi(client: OkHttpClient): HnApi = Retrofit.Builder()
        .baseUrl("https://hacker-news.firebaseio.com/v0/")
        .client(client)
        .addConverterFactory(hnJson.asConverterFactory("application/json".toMediaType()))
        .build()
        .create(HnApi::class.java)

    @Provides @Singleton
    fun database(@ApplicationContext context: Context): HackerDeckDatabase =
        Room.databaseBuilder(context, HackerDeckDatabase::class.java, HackerDeckDatabase.NAME)
            .addMigrations(*HackerDeckDatabase.MIGRATIONS)
            .build()

    @Provides @Singleton
    fun dataStore(@ApplicationContext context: Context): DataStore<Preferences> = context.dataStore
}
