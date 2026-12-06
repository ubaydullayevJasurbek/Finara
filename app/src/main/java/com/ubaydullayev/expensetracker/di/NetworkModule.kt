package com.ubaydullayev.expensetracker.di

import com.ubaydullayev.expensetracker.data.remote.CbuApi
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/** Tarmoq: Markaziy bank kurslari API (Retrofit). */
@Module
@InstallIn(SingletonComponent::class)
object NetworkModule {

    @Provides
    @Singleton
    fun provideCbuApi(): CbuApi = CbuApi.create()
}
