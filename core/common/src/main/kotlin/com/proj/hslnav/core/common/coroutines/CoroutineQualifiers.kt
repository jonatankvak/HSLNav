package com.proj.hslnav.core.common.coroutines

import javax.inject.Qualifier

/**
 * A scope that lives as long as the app process. Only for work that has to go on when the screen or
 * service that started it is gone. Android can close the process at any time, so work that has to
 * finish belongs in WorkManager instead.
 */
@Qualifier
@Retention(AnnotationRetention.BINARY)
@Target(AnnotationTarget.VALUE_PARAMETER, AnnotationTarget.FIELD, AnnotationTarget.FUNCTION)
annotation class ApplicationScope

/** For work that waits for the disk or the network. */
@Qualifier
@Retention(AnnotationRetention.BINARY)
@Target(AnnotationTarget.VALUE_PARAMETER, AnnotationTarget.FIELD, AnnotationTarget.FUNCTION)
annotation class IoDispatcher

/** For work that keeps the processor busy, such as matching rides or deriving progression. */
@Qualifier
@Retention(AnnotationRetention.BINARY)
@Target(AnnotationTarget.VALUE_PARAMETER, AnnotationTarget.FIELD, AnnotationTarget.FUNCTION)
annotation class DefaultDispatcher
