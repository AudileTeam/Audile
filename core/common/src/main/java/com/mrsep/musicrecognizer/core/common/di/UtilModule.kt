package com.mrsep.musicrecognizer.core.common.di

import com.mrsep.musicrecognizer.core.common.AppLocaleProvider
import com.mrsep.musicrecognizer.core.common.LocaleProvider
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Suppress("unused")
@Module
@InstallIn(SingletonComponent::class)
internal interface UtilModule {

    @Binds
    fun bindLocaleProvider(impl: AppLocaleProvider): LocaleProvider
}
