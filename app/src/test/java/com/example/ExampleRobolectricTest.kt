package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @Test
    fun `app name matches Facebook Glass`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("Facebook Glass", context.getString(R.string.app_name))
    }

    @Test
    fun `xposed scope targets only com_facebook_katana`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val scopes = context.resources.getStringArray(R.array.xposed_scope)
        assertEquals(1, scopes.size)
        assertEquals("com.facebook.katana", scopes[0])
    }
}
