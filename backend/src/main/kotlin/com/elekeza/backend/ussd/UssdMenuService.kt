package com.elekeza.backend.ussd

import com.elekeza.backend.auth.UserRole
import com.elekeza.backend.auth.UserRepository
import com.elekeza.backend.learner.LessonProgressRepository
import org.springframework.stereotype.Service

/** The internal USSD request contract. Provider adapters translate to this shape. */
data class UssdRequest(
    val sessionId: String,
    val phoneNumber: String,
    val text: String = "",
    val serviceCode: String? = null
)

/**
 * Stateless USSD menu.
 *
 * The text is the full cumulative input the gateway collected for the session
 * (for example "" then "1"), so no server-side session store is needed and the
 * channel works behind any gateway or load balancer. Responses follow the
 * standard `CON ` (continue) / `END ` (close) convention and stay short.
 */
@Service
class UssdMenuService(
    private val userRepository: UserRepository,
    private val lessonProgressRepository: LessonProgressRepository
) {
    companion object {
        const val MAX_TEXT_LENGTH = 128
        const val ROOT_MENU = "CON Elekeza\n1. My progress\n2. Help\n0. Exit"
        private val NON_DIGITS = Regex("[^0-9]")
    }

    fun handle(request: UssdRequest): String {
        val input = request.text.trim()
        return when (input) {
            "" -> ROOT_MENU
            "0" -> "END Goodbye."
            "1" -> progress(request.phoneNumber)
            "2" -> "END Elekeza is an inclusive learning platform. Ask your teacher or guardian for help."
            else -> "CON Invalid choice.\n1. My progress\n2. Help\n0. Exit"
        }
    }

    private fun progress(phoneNumber: String): String {
        val suffix = normalisePhone(phoneNumber)
        if (suffix.length < 9) {
            return "END Ask your school to add the phone number on your Elekeza account."
        }
        val matches = userRepository.findByPhoneEndingWith(suffix)
            .filter { it.active && normalisePhone(it.phone) == suffix }
        if (matches.isEmpty()) {
            return "END No Elekeza learner account uses this phone number. Ask your school for help."
        }
        if (matches.size > 1) {
            return "END More than one account uses this phone number. Ask your school for help."
        }
        val user = matches.first()
        if (user.role != UserRole.STUDENT) {
            return "END This menu is for learners. Ask your teacher or guardian for help."
        }
        val completed = lessonProgressRepository.countByUserIdAndCompleted(user.id, true)
        val average = lessonProgressRepository.avgQuizScore(user.id)
        val firstName = user.name.trim().substringBefore(' ').ifBlank { "Learner" }.take(30)
        val averageText = if (average == null) "" else " Average quiz score: ${average.toInt()}%."
        return "END $firstName, completed lessons: $completed.$averageText"
    }

    private fun normalisePhone(raw: String?): String =
        raw.orEmpty().replace(NON_DIGITS, "").takeLast(9)
}
