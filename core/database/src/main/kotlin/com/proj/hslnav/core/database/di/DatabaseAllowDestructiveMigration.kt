package com.proj.hslnav.core.database.di

import javax.inject.Qualifier

@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class DatabaseAllowDestructiveMigration
