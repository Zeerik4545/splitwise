package com.example.splitwise.data

object SplitwiseRepositoryProvider {
    val instance: SplitwiseRepository by lazy {
        try {
            FirestoreSplitwiseRepository()
        } catch (e: Exception) {
            DefaultSplitwiseRepository()
        }
    }
}
