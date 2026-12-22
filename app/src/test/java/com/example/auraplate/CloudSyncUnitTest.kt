package com.example.auraplate

import com.example.auraplate.data.sync.CloudSyncConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CloudSyncUnitTest {

    @Test
    fun normalizeDatabaseUrl_cleansTrailingSlashAndJsonSuffix() {
        assertEquals(
            "https://auraplate-demo-default-rtdb.asia-southeast1.firebasedatabase.app",
            CloudSyncConfig.normalizeDatabaseUrl("  https://auraplate-demo-default-rtdb.asia-southeast1.firebasedatabase.app/  ")
        )
        assertEquals(
            "https://auraplate-demo.firebaseio.com",
            CloudSyncConfig.normalizeDatabaseUrl("auraplate-demo.firebaseio.com/.json?auth=abc")
        )
        assertEquals("", CloudSyncConfig.normalizeDatabaseUrl("   "))
    }

    @Test
    fun isValidFirebaseUrl_acceptsHttpsAndRejectsInvalid() {
        assertTrue(CloudSyncConfig.isValidFirebaseUrl("https://my-app-default-rtdb.asia-southeast1.firebasedatabase.app"))
        assertTrue(CloudSyncConfig.isValidFirebaseUrl("my-app.firebaseio.com/"))
        assertFalse(CloudSyncConfig.isValidFirebaseUrl(""))
        assertFalse(CloudSyncConfig.isValidFirebaseUrl("http://insecure.firebaseio.com"))
        assertFalse(CloudSyncConfig.isValidFirebaseUrl("not a url"))
    }

    @Test
    fun encodeEmailKey_producesSafeCollisionFreeFirebaseKeys() {
        val k1 = CloudSyncConfig.encodeEmailKey("An.Nguyen@AuraPlate.vn")
        val k2 = CloudSyncConfig.encodeEmailKey("an.nguyen@auraplate.vn")
        val k3 = CloudSyncConfig.encodeEmailKey("an_nguyen@auraplate.vn")

        assertEquals(k1, k2)
        assertNotEquals(k1, k3)

        val forbidden = charArrayOf('.', '#', '$', '[', ']', '/')
        forbidden.forEach { ch ->
            assertFalse("Key must not contain '$ch'", k1.contains(ch))
        }
    }

    @Test
    fun encodeNodeKey_stripsForbiddenFirebaseCharacters() {
        val key = CloudSyncConfig.encodeNodeKey("food.id#1/test[0]")
        val forbidden = charArrayOf('.', '#', '$', '[', ']', '/', ' ')
        forbidden.forEach { ch ->
            assertFalse("Node key must not contain '$ch'", key.contains(ch))
        }
    }
}
