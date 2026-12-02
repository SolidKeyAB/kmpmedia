package com.solidkey.painpoints.utils

private fun cryptoRandomUUID(): String = js("crypto.randomUUID()")

actual object OGUUIDGenerator {
    actual fun generate(): String = cryptoRandomUUID()
}
