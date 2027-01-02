package com.elekeza.backend.auth.dto

data class LoginRequest(
    val email: String,
    val password: String,
    /** Two-step code or recovery code; needed only when the account has it turned on. */
    val code: String? = null
)