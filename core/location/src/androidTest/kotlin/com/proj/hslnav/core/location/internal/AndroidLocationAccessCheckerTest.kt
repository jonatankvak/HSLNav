package com.proj.hslnav.core.location.internal

import android.Manifest
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.PackageManager
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AndroidLocationAccessCheckerTest {
    private val context = FakePermissionContext(InstrumentationRegistry.getInstrumentation().targetContext)
    private val checker = AndroidLocationAccessChecker(context)

    @Test
    fun permissionsMapToApproximateAndPreciseAccess() {
        assertEquals(LocationPermission.NONE, checker.currentAccess().permission)

        context.grantedPermissions = setOf(Manifest.permission.ACCESS_COARSE_LOCATION)
        assertEquals(LocationPermission.APPROXIMATE, checker.currentAccess().permission)

        context.grantedPermissions += Manifest.permission.ACCESS_FINE_LOCATION
        assertEquals(LocationPermission.PRECISE, checker.currentAccess().permission)
    }
}

private class FakePermissionContext(base: Context) : ContextWrapper(base) {
    var grantedPermissions = emptySet<String>()

    override fun checkPermission(permission: String, pid: Int, uid: Int): Int =
        if (permission in grantedPermissions) PackageManager.PERMISSION_GRANTED else PackageManager.PERMISSION_DENIED
}
