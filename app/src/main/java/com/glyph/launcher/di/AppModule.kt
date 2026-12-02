package com.glyph.launcher.di

import android.content.Context
import androidx.room.Room
import com.glyph.launcher.BuildConfig
import com.glyph.launcher.data.local.GameDao
import com.glyph.launcher.data.local.GlyphDatabase
import com.glyph.launcher.data.remote.MobyGamesApi
import com.glyph.launcher.data.remote.RawgApi
import com.glyph.launcher.data.remote.ScreenScraperApi
import com.glyph.launcher.data.remote.TheGamesDbApi
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.serialization.json.Json
import javax.inject.Qualifier
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import java.util.concurrent.TimeUnit
import javax.inject.Singleton

@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class TheGamesDbRetrofit

@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class RawgRetrofit

@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class MobyGamesRetrofit

@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class ScreenScraperRetrofit

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides
    @Singleton
    fun provideJson(): Json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    @Provides
    @Singleton
    fun provideOkHttpClient(): OkHttpClient {
        return OkHttpClient.Builder()
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .addInterceptor { chain ->
                // Identify ourselves politely; LibRetro and ScreenScraper both ask for this.
                chain.proceed(
                    chain.request().newBuilder()
                        .header("User-Agent", "RomVeil/${BuildConfig.VERSION_NAME} (Android)")
                        .build()
                )
            }
            .addInterceptor(
                HttpLoggingInterceptor().apply {
                    // BASIC, not BODY: bodies include downloaded cover images and API keys.
                    level = if (BuildConfig.DEBUG)
                        HttpLoggingInterceptor.Level.BASIC
                    else
                        HttpLoggingInterceptor.Level.NONE
                    redactHeader("Authorization")
                }
            )
            .build()
    }

    @Provides
    @Singleton
    @TheGamesDbRetrofit
    fun provideTheGamesDbRetrofit(okHttpClient: OkHttpClient, json: Json): Retrofit {
        val contentType = "application/json".toMediaType()
        return Retrofit.Builder()
            .baseUrl("https://api.thegamesdb.net/")
            .client(okHttpClient)
            .addConverterFactory(json.asConverterFactory(contentType))
            .build()
    }

    @Provides
    @Singleton
    fun provideTheGamesDbApi(@TheGamesDbRetrofit retrofit: Retrofit): TheGamesDbApi {
        return retrofit.create(TheGamesDbApi::class.java)
    }

    @Provides
    @Singleton
    @RawgRetrofit
    fun provideRawgRetrofit(okHttpClient: OkHttpClient, json: Json): Retrofit {
        val contentType = "application/json".toMediaType()
        return Retrofit.Builder()
            .baseUrl("https://api.rawg.io/api/")
            .client(okHttpClient)
            .addConverterFactory(json.asConverterFactory(contentType))
            .build()
    }

    @Provides
    @Singleton
    fun provideRawgApi(@RawgRetrofit retrofit: Retrofit): RawgApi {
        return retrofit.create(RawgApi::class.java)
    }

    @Provides
    @Singleton
    @MobyGamesRetrofit
    fun provideMobyGamesRetrofit(okHttpClient: OkHttpClient, json: Json): Retrofit {
        val contentType = "application/json".toMediaType()
        return Retrofit.Builder()
            .baseUrl("https://api.mobygames.com/v1/")
            .client(okHttpClient)
            .addConverterFactory(json.asConverterFactory(contentType))
            .build()
    }

    @Provides
    @Singleton
    fun provideMobyGamesApi(@MobyGamesRetrofit retrofit: Retrofit): MobyGamesApi {
        return retrofit.create(MobyGamesApi::class.java)
    }

    @Provides
    @Singleton
    @ScreenScraperRetrofit
    fun provideScreenScraperRetrofit(okHttpClient: OkHttpClient, json: Json): Retrofit {
        val contentType = "application/json".toMediaType()
        return Retrofit.Builder()
            .baseUrl("https://api.screenscraper.fr/api2/")
            .client(okHttpClient)
            .addConverterFactory(json.asConverterFactory(contentType))
            .build()
    }

    @Provides
    @Singleton
    fun provideScreenScraperApi(@ScreenScraperRetrofit retrofit: Retrofit): ScreenScraperApi {
        return retrofit.create(ScreenScraperApi::class.java)
    }

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): GlyphDatabase {
        return Room.databaseBuilder(
            context,
            GlyphDatabase::class.java,
            "glyph_database"
        )
            .addMigrations(*GlyphDatabase.ALL_MIGRATIONS)
            // Only wipe on downgrade (e.g. sideloading an older build). Upgrades always migrate,
            // so a user's library, favourites and play history are never silently deleted.
            .fallbackToDestructiveMigrationOnDowngrade()
            .build()
    }

    @Provides
    @Singleton
    fun provideGameDao(database: GlyphDatabase): GameDao {
        return database.gameDao()
    }
}
