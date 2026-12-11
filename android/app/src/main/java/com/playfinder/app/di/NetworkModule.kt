package com.playfinder.app.di

import com.playfinder.app.BuildConfig
import com.playfinder.app.data.remote.LcsdApi
import com.playfinder.app.data.remote.LenientDoubleAdapter
import com.playfinder.app.data.remote.LenientIntAdapter
import com.playfinder.app.data.remote.LenientStringAdapter
import com.squareup.moshi.Moshi
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object NetworkModule {

    private const val BASE_URL =
        "https://data.smartplay.lcsd.gov.hk/rest/cms/api/v1/publ/contents/open-data/"

    @Provides
    @Singleton
    fun provideMoshi(): Moshi = Moshi.Builder()
        // The LCSD feed is not type-stable (numbers as strings and vice
        // versa); lenient adapters keep one bad cell from aborting a
        // whole snapshot with JsonDataException.
        .add(LenientStringAdapter())
        .add(LenientDoubleAdapter())
        .add(LenientIntAdapter())
        .build()

    @Provides
    @Singleton
    fun provideOkHttp(): OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, java.util.concurrent.TimeUnit.SECONDS)
        .readTimeout(30, java.util.concurrent.TimeUnit.SECONDS)
        .writeTimeout(15, java.util.concurrent.TimeUnit.SECONDS)
        .addInterceptor(HttpLoggingInterceptor().apply {
            // Logging every request in a release build leaks the user's
            // browsing pattern into logcat.
            level = if (BuildConfig.DEBUG) {
                HttpLoggingInterceptor.Level.BASIC
            } else {
                HttpLoggingInterceptor.Level.NONE
            }
        })
        .build()

    @Provides
    @Singleton
    fun provideRetrofit(client: OkHttpClient, moshi: Moshi): Retrofit = Retrofit.Builder()
        .baseUrl(BASE_URL)
        .client(client)
        .addConverterFactory(MoshiConverterFactory.create(moshi))
        .build()

    @Provides
    @Singleton
    fun provideLcsdApi(retrofit: Retrofit): LcsdApi = retrofit.create(LcsdApi::class.java)
}