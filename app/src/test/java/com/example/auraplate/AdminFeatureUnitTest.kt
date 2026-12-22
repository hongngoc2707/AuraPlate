package com.example.auraplate

import com.example.auraplate.data.local.room.AuraPlateDatabase
import com.example.auraplate.data.local.room.UserEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AdminFeatureUnitTest {

    @Test
    fun sha256_isDeterministicAndStandardLength() {
        val hash1 = AuraPlateDatabase.sha256(AuraPlateDatabase.DEFAULT_ADMIN_PASSWORD)
        val hash2 = AuraPlateDatabase.sha256(AuraPlateDatabase.DEFAULT_ADMIN_PASSWORD)
        val other = AuraPlateDatabase.sha256("DifferentPass123")

        assertEquals(64, hash1.length)
        assertEquals(hash1, hash2)
        assertNotEquals(hash1, other)
    }

    @Test
    fun defaultAdminCredentials_meetLoginValidationRules() {
        assertTrue(AuraPlateDatabase.DEFAULT_ADMIN_EMAIL.contains("@"))
        assertTrue(AuraPlateDatabase.DEFAULT_ADMIN_PASSWORD.length >= 8)
    }

    @Test
    fun userEntity_defaultsToUnlockedRegularUser() {
        val user = UserEntity(
            email = "test@auraplate.vn",
            fullName = "Test User",
            passwordHash = "hash"
        )
        assertEquals(UserEntity.ROLE_USER, user.role)
        assertFalse(user.isLocked)
    }

    @Test
    fun normalizeSearch_stripsVietnameseDiacritics() {
        assertEquals("quan tri vien", AuraPlateDatabase.normalizeSearch("Quản trị viên"))
        assertEquals("pho bo tai", AuraPlateDatabase.normalizeSearch("Phở bò tái"))
        assertEquals("dap xe", AuraPlateDatabase.normalizeSearch("Đạp xe"))
    }
}
