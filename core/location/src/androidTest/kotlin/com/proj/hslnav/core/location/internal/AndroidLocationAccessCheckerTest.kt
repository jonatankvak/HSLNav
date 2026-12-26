package com.proj.hslnav.core.location.internal

import android.Manifest
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.PackageManager
import android.location.LocationManager
import androidx.core.content.getSystemService
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AndroidLocationAccessCheckerTest {
    private val targetContext = InstrumentationRegistry.getInstrumentation().targetContext
    private val context = FakePermissionContext(targetContext)
    private val checker = AndroidLocationAccessChecker(context)

    @Test
    fun approximateOrPreciseAccessCountsAsPermission() {
        assertFalse(checker.hasPermission())
        assertFalse(checker.hasPrecisePermission())

        context.grantedPermissions = setOf(Manifest.permission.ACCESS_COARSE_LOCATION)
        assertTrue(checker.hasPermission())
        assertFalse(checker.hasPrecisePermission())

        context.grantedPermissions = setOf(Manifest.permission.ACCESS_FINE_LOCATION)
        assertTrue(checker.hasPermission())
        assertTrue(checker.hasPrecisePermission())
    }

    @Test
    fun locationEnabledReflectsLocationManagerOrFalseWhenServiceMissing() {
        val systemEnabled = targetContext.getSystemService<LocationManager>()?.isLocationEnabled == true
        assertEquals(systemEnabled, checker.isLocationEnabled())

        context.hideLocationService = true
        assertFalse(checker.isLocationEnabled())
    }
}

private class FakePermissionContext(base: Context) : ContextWrapper(base) {
    var grantedPermissions = emptySet<String>()
    var hideLocationService = false

    override fun checkPermission(permission: String, pid: Int, uid: Int): Int =
        if (permission in grantedPermissions) PackageManager.PERMISSION_GRANTED else PackageManager.PERMISSION_DENIED

    override fun getSystemService(name: String): Any? =
        if (hideLocationService && name == Context.LOCATION_SERVICE) null else super.getSystemService(name)
}
