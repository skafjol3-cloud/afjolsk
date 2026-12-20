package com.example

import android.Manifest
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  @Test
  fun `verify branding package and strict permissions`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    assertEquals("BanglaExamPreparation", context.getString(R.string.app_name))
    assertEquals("in.banglaexampreparation.app", context.packageName)

    val appInfo = context.applicationInfo
    assertEquals(0, appInfo.flags and ApplicationInfo.FLAG_ALLOW_BACKUP)
    assertFalse(
      "Cleartext traffic must be disabled",
      (appInfo.flags and ApplicationInfo.FLAG_USES_CLEARTEXT_TRAFFIC) != 0,
    )

    val pkgInfo =
      context.packageManager.getPackageInfo(
        context.packageName,
        PackageManager.GET_PERMISSIONS,
      )
    val permissions = pkgInfo.requestedPermissions?.toSet().orEmpty()
    val androidPermissions = permissions.filter { it.startsWith("android.permission.") }.toSet()
    assertEquals(setOf(Manifest.permission.INTERNET), androidPermissions)
    assertTrue(permissions.contains(Manifest.permission.INTERNET))
  }
}
