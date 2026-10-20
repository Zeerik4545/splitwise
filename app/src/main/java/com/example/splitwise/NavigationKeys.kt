package com.example.splitwise

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

@Serializable data object Main : NavKey

// Auth flow (own back stack, shown only while signed out).
@Serializable data object SignIn : NavKey

@Serializable data object CreateAccount : NavKey

@Serializable data class ForgotPassword(val email: String = "") : NavKey
