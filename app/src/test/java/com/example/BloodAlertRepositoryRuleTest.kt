package com.example

import com.example.base.FirestoreEmulatorTestBase
import com.example.data.model.BloodRequest
import com.example.data.model.UserProfile
import com.example.data.repository.BloodAlertRepository
import com.example.util.GeoUtils
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.UUID

class BloodAlertRepositoryRuleTest : FirestoreEmulatorTestBase() {

    @Test
    fun geoUtils_haversine30KmDistance_accuratelyCalculatesDistance() {
        // Dhaka coordinates: 23.8103, 90.4125
        // Gazipur coordinates (~25 km north): 23.9999, 90.4203
        // Chittagong coordinates (~210 km away): 22.3569, 91.7832

        val dhakaLat = 23.8103
        val dhakaLon = 90.4125

        val gazipurLat = 23.9999
        val gazipurLon = 90.4203

        val chittagongLat = 22.3569
        val chittagongLon = 91.7832

        val distToGazipur = GeoUtils.calculateDistanceKm(dhakaLat, dhakaLon, gazipurLat, gazipurLon)
        val distToChittagong = GeoUtils.calculateDistanceKm(dhakaLat, dhakaLon, chittagongLat, chittagongLon)

        // Gazipur is ~21 km away (within 30km)
        assertTrue(distToGazipur < 30.0)
        // Chittagong is > 200 km away (outside 30km)
        assertTrue(distToChittagong > 30.0)
    }

    @Test
    fun geoUtils_bloodCompatibility_matchesClinicalRules() {
        // O- can donate to all
        assertTrue(GeoUtils.isBloodCompatible("O-", "A+"))
        assertTrue(GeoUtils.isBloodCompatible("O-", "O-"))
        assertTrue(GeoUtils.isBloodCompatible("O-", "AB+"))

        // O+ can donate to O+, A+, B+, AB+
        assertTrue(GeoUtils.isBloodCompatible("O+", "O+"))
        assertTrue(GeoUtils.isBloodCompatible("O+", "A+"))
        assertFalse(GeoUtils.isBloodCompatible("O+", "O-"))
        assertFalse(GeoUtils.isBloodCompatible("O+", "A-"))

        // AB+ can only donate to AB+
        assertTrue(GeoUtils.isBloodCompatible("AB+", "AB+"))
        assertFalse(GeoUtils.isBloodCompatible("AB+", "O+"))
        assertFalse(GeoUtils.isBloodCompatible("AB+", "A+"))
    }

    @Test
    fun saveUserProfile_authenticatedUser_savesAndRetrievesProfile() = runBlocking {
        val email = "donor_" + UUID.randomUUID().toString().take(8) + "@test.com"
        val uid = signInTestUser(email)
        val repo = BloodAlertRepository(firestore)

        val profile = UserProfile(
            userId = uid,
            name = "রাকিবুল ইসলাম",
            bloodGroup = "B+",
            isAvailableDonor = true,
            latitude = 23.8103,
            longitude = 90.4125,
            hasLocation = true,
            locationName = "মিরপুর, ঢাকা"
        )

        val saveResult = withTimeout(5000L) {
            repo.saveUserProfile(profile)
        }
        assertTrue(saveResult.isSuccess)

        val retrieved = withTimeout(3000L) {
            repo.observeUserProfile(uid).first { it != null }
        }
        assertNotNull(retrieved)
        assertEquals("রাকিবুল ইসলাম", retrieved?.name)
        assertEquals("B+", retrieved?.bloodGroup)
    }

    @Test
    fun createBloodRequest_authenticatedUser_createsActiveRequest() = runBlocking {
        val email = "requester_" + UUID.randomUUID().toString().take(8) + "@test.com"
        val uid = signInTestUser(email)
        val repo = BloodAlertRepository(firestore)

        val req = BloodRequest(
            patientName = "হাসান মাহমুদ",
            bloodGroup = "O+",
            bagsCount = 2,
            reason = "সার্জারি",
            whatsappNumber = "01711223344",
            latitude = 23.8103,
            longitude = 90.4125,
            locationName = "ঢাকা মেডিকেল কলেজ"
        )

        val result = withTimeout(5000L) {
            repo.createBloodRequest(req)
        }
        assertTrue(result.isSuccess)
        val generatedId = result.getOrThrow()
        assertTrue(generatedId.isNotBlank())

        val activeList = withTimeout(3000L) {
            repo.observeActiveRequests().first { list -> list.any { it.requestId == generatedId } }
        }
        val found = activeList.first { it.requestId == generatedId }
        assertEquals("হাসান মাহমুদ", found.patientName)
        assertEquals("O+", found.bloodGroup)
        assertEquals(2L, found.bagsCount)
    }

    @Test
    fun unauthenticatedCaller_writeOperation_throwsException() = runBlocking {
        auth.signOut()
        val repo = BloodAlertRepository(firestore)

        var exceptionThrown = false
        try {
            withTimeout(3000L) {
                repo.createBloodRequest(
                    BloodRequest(
                        patientName = "Unknown",
                        bloodGroup = "A+",
                        whatsappNumber = "01700000000"
                    )
                )
            }
        } catch (e: IllegalStateException) {
            exceptionThrown = true
        }
        assertTrue(exceptionThrown)
    }
}
