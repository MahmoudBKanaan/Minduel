package com.minduel.app

import android.Manifest
import android.security.NetworkSecurityPolicy
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ManifestSecurityInstrumentedTest {
    @Test
    fun packagedApplicationRequestsOnlyMicrophonePermission() {
        val context = ApplicationProvider.getApplicationContext<MinduelApplication>()
        val packageInfo =
            context.packageManager.getPackageInfo(
                context.packageName,
                android.content.pm.PackageManager.GET_PERMISSIONS,
            )

        assertEquals(listOf(Manifest.permission.RECORD_AUDIO), packageInfo.requestedPermissions?.toList())
    }

    @Test
    fun packagedNetworkPolicyRejectsCleartextTraffic() {
        assertFalse(NetworkSecurityPolicy.getInstance().isCleartextTrafficPermitted)
    }
}
