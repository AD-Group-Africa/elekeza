package com.elekeza.backend.auth.dto

data class RegisterRequest(
    val email: String,
    val password: String,
    val name: String,
    val gender: String? = null,
    val phone: String? = null,
    val termsAccepted: Boolean = false,
    /** "GUARDIAN" for a parent, once the Family plan is switched on. Anything else is a learner. */
    val accountType: String? = null
)
