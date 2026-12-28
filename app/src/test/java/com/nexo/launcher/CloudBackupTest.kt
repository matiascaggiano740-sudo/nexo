package com.nexo.launcher

import android.content.Context
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class CloudBackupTest {
    @Test fun cloudActionsRequireAnAuthenticatedSession() {
        val context = RuntimeEnvironment.getApplication() as Context
        context.getSharedPreferences("nexo_cloud_backup_session", 0).edit().clear().commit()
        val client = CloudBackupClient(context)
        assertThrows(IllegalStateException::class.java) { client.currentEmail() }
        assertThrows(IllegalStateException::class.java) {
            kotlinx.coroutines.runBlocking { client.saveBackup("{}") }
        }
        val prefs = context.getSharedPreferences("nexo_cloud_backup_session", 0)
        org.junit.Assert.assertNull(prefs.getString("password", null))
        org.junit.Assert.assertNull(prefs.getString("access", null))
    }
}
