package com.elekeza.backend.ussd

import com.elekeza.backend.auth.User
import com.elekeza.backend.auth.UserRepository
import com.elekeza.backend.auth.UserRole
import com.elekeza.backend.learner.LessonProgressRepository
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.mockito.Mockito

/**
 * Unit tests for the USSD channel contract and menu.
 *
 * These run without a Spring context or an HTTP server. They prove the
 * fail-closed callback rules and the learner-progress menu; they do not prove
 * a live telecom gateway connection (none is contracted).
 */
class UssdMenuServiceTest {

    private val userRepository: UserRepository = Mockito.mock(UserRepository::class.java)
    private val progressRepository: LessonProgressRepository = Mockito.mock(LessonProgressRepository::class.java)
    private val service = UssdMenuService(userRepository, progressRepository)

    private fun user(
        id: Long = 7,
        role: UserRole = UserRole.STUDENT,
        phone: String? = "+254712345678",
        name: String = "Amina Otieno",
        active: Boolean = true
    ) = User(
        id = id,
        email = "ussd-$id@test.local",
        password = "not-used",
        name = name,
        role = role,
        phone = phone,
        active = active
    )

    private fun request(text: String, phone: String = "+254712345678") =
        UssdRequest(sessionId = "session-1", phoneNumber = phone, text = text)

    @Test
    fun `empty input returns the root menu`() {
        val reply = service.handle(request(""))
        assertTrue(reply.startsWith("CON "))
        assertTrue(reply.contains("1. My progress"))
        assertTrue(reply.contains("0. Exit"))
    }

    @Test
    fun `help and exit close the session`() {
        assertTrue(service.handle(request("2")).startsWith("END "))
        assertEquals("END Goodbye.", service.handle(request("0")))
    }

    @Test
    fun `unknown input repeats the menu instead of guessing`() {
        val reply = service.handle(request("9"))
        assertTrue(reply.startsWith("CON Invalid choice."))
    }

    @Test
    fun `a learner with completed lessons sees persisted progress`() {
        val learner = user()
        Mockito.`when`(userRepository.findByPhoneEndingWith("712345678")).thenReturn(listOf(learner))
        Mockito.`when`(progressRepository.countByUserIdAndCompleted(7L, true)).thenReturn(3L)
        Mockito.`when`(progressRepository.avgQuizScore(7L)).thenReturn(75.5)

        val reply = service.handle(request("1"))
        assertEquals("END Amina, completed lessons: 3. Average quiz score: 75%.", reply)
    }

    @Test
    fun `a new learner with no quiz scores gets no invented average`() {
        val learner = user(id = 8, name = "Juma", phone = "0712345678")
        Mockito.`when`(userRepository.findByPhoneEndingWith("712345678")).thenReturn(listOf(learner))
        Mockito.`when`(progressRepository.countByUserIdAndCompleted(8L, true)).thenReturn(0L)
        Mockito.`when`(progressRepository.avgQuizScore(8L)).thenReturn(null)

        val reply = service.handle(request("1", "0712 345 678"))
        assertEquals("END Juma, completed lessons: 0.", reply)
    }

    @Test
    fun `an unregistered phone number gets no learner data`() {
        Mockito.`when`(userRepository.findByPhoneEndingWith("700000001")).thenReturn(emptyList())
        val reply = service.handle(request("1", "+254700000001"))
        assertTrue(reply.startsWith("END No Elekeza learner account"))
    }

    @Test
    fun `a deactivated account is not exposed`() {
        val inactive = user(active = false)
        Mockito.`when`(userRepository.findByPhoneEndingWith("712345678")).thenReturn(listOf(inactive))
        val reply = service.handle(request("1"))
        assertTrue(reply.startsWith("END No Elekeza learner account"))
    }

    @Test
    fun `a shared phone number is refused rather than guessed`() {
        val first = user(id = 10)
        val second = user(id = 11)
        Mockito.`when`(userRepository.findByPhoneEndingWith("712345678")).thenReturn(listOf(first, second))
        val reply = service.handle(request("1"))
        assertTrue(reply.startsWith("END More than one account"))
    }

    @Test
    fun `non learner accounts do not get the learner menu`() {
        val teacher = user(id = 12, role = UserRole.TEACHER)
        Mockito.`when`(userRepository.findByPhoneEndingWith("712345678")).thenReturn(listOf(teacher))
        val reply = service.handle(request("1"))
        assertTrue(reply.startsWith("END This menu is for learners."))
    }

    @Test
    fun `a phone number without nine digits is refused before any lookup`() {
        val reply = service.handle(request("1", "12345"))
        assertTrue(reply.startsWith("END Ask your school to add the phone number"))
        Mockito.verifyNoInteractions(userRepository)
    }
}

class UssdControllerTest {

    private val menuService = UssdMenuService(
        Mockito.mock(UserRepository::class.java),
        Mockito.mock(LessonProgressRepository::class.java)
    )

    private fun controller(enabled: Boolean = true, secret: String = "test-ussd-secret") =
        UssdController(menuService, enabled, secret)

    private val request = UssdRequest("session-1", "+254712345678", "")

    @Test
    fun `callback is closed when the channel is disabled`() {
        val reply = controller(enabled = false).callback("test-ussd-secret", request)
        assertEquals(503, reply.statusCode.value())
    }

    @Test
    fun `callback is closed when no shared secret is configured`() {
        val reply = controller(secret = "").callback("anything", request)
        assertEquals(503, reply.statusCode.value())
    }

    @Test
    fun `a missing or wrong secret is rejected`() {
        assertEquals(401, controller().callback(null, request).statusCode.value())
        assertEquals(401, controller().callback("wrong", request).statusCode.value())
    }

    @Test
    fun `an authorised gateway gets the menu`() {
        val reply = controller().callback("test-ussd-secret", request)
        assertEquals(200, reply.statusCode.value())
        assertTrue(reply.body!!.startsWith("CON Elekeza"))
    }

    @Test
    fun `malformed requests are rejected`() {
        val tooLong = request.copy(text = "1".repeat(UssdMenuService.MAX_TEXT_LENGTH + 1))
        assertEquals(400, controller().callback("test-ussd-secret", tooLong).statusCode.value())
        assertEquals(400, controller().callback("test-ussd-secret", request.copy(sessionId = "")).statusCode.value())
        assertEquals(400, controller().callback("test-ussd-secret", request.copy(phoneNumber = " ")).statusCode.value())
    }
}
