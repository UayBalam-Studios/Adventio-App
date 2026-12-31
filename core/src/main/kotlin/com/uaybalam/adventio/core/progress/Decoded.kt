package com.uaybalam.adventio.core.progress

sealed interface Decoded<out T> {
    data class Ok<T>(val value: T) : Decoded<T>

    data class Corrupt(val reason: String) : Decoded<Nothing>
}
