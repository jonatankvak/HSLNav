package com.proj.hslnav.core.network

import com.apollographql.apollo.exception.ApolloException
import com.apollographql.apollo.exception.ApolloHttpException
import java.time.Duration
import java.time.Instant
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

internal fun ApolloException.toNetworkFailure(now: Instant = Instant.now()): NetworkFailure =
    if (this is ApolloHttpException) {
        NetworkFailure.Http(
            statusCode = statusCode,
            retryAfterSeconds = headers
                .firstOrNull { it.name.equals("Retry-After", ignoreCase = true) }
                ?.value
                ?.parseRetryAfterSeconds(now),
            cause = this,
        )
    } else {
        NetworkFailure.Transport(this)
    }

internal fun String.parseRetryAfterSeconds(now: Instant): Long? =
    trim().toLongOrNull()?.takeIf { it >= 0 }
        ?: runCatching {
            Duration.between(
                now,
                ZonedDateTime.parse(trim(), DateTimeFormatter.RFC_1123_DATE_TIME).toInstant(),
            ).seconds.coerceAtLeast(0)
        }.getOrNull()
