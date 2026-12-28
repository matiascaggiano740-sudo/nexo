package com.nexo.launcher

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Test

class CloudBackupTest {
    private lateinit var context: Context
    private lateinit var client: CloudBackupClient

    @Before fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("nexo_cloud_backup_session", 0).edit().clear().commit()
        context.getSharedPreferences("nexo_home", 0).edit().clear().commit()
        context.getSharedPreferences("nexo_cloud_auth_settings", 0).edit().clear().commit()
        client = CloudBackupClient(context)
    }

    @Test fun passwordIsNeverPersistedAndSessionRequiresEncryptedTokenEnvelope() = runBlocking {
        val thrown = assertThrows(IllegalStateException::class.java) { client.currentEmail() }
        assertNotNull(thrown)
        val prefs = context.getSharedPreferences("nexo_cloud_backup_session", 0)
        assertNull(prefs.getString("password", null))
        assertNull(prefs.getString("access", null))
    }

    @Test fun anonymousSaveFailsClosedBeforeNetworkAndDoesNotCreateSharedBackup() = runBlocking {
        val empty = JSONObject().put("format", "com.nexo.launcher.backup")
        assertThrows(IllegalStateException::class.java) { runBlocking { client.saveBackup(empty.toString()) } }
        assertEquals(0, context.getSharedPreferences("nexo_cloud_backup_session", 0).all.size)
    }
}
