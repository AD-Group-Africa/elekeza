package com.elekeza.backend.auth.dto

data class ChangePasswordRequest(
    val currentPassword: String,
    val newPassword: String
)
