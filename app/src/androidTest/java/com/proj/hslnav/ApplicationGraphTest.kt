package com.proj.hslnav

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.apollographql.apollo.ApolloClient
import com.proj.hslnav.core.data.nearby.NearbyTransitRepository
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import javax.inject.Inject
import org.junit.Assert.assertSame
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
class ApplicationGraphTest {
    @get:Rule
    val hiltRule = HiltAndroidRule(this)

    @Inject lateinit var repositoryA: NearbyTransitRepository

    @Inject lateinit var repositoryB: NearbyTransitRepository

    @Inject lateinit var apolloClientA: ApolloClient

    @Inject lateinit var apolloClientB: ApolloClient

    @Before
    fun inject() = hiltRule.inject()

    @Test
    fun repositoryAndApolloClientAreProcessSingletons() {
        assertSame(repositoryA, repositoryB)
        assertSame(apolloClientA, apolloClientB)
    }
}
