package com.vibewallet.api.internal

internal class InvalidRequestFieldException(
    val fieldName: String,
    override val message: String,
) : RuntimeException(message)
