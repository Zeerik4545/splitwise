package com.example.splitwise.data

import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

/** A new client-generated record id (UUID). Generate it once per draft and reuse it on retry. */
@OptIn(ExperimentalUuidApi::class)
fun newId(): String = Uuid.random().toString()
