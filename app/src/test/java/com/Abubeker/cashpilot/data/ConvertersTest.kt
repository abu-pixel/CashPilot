package com.Abubeker.cashpilot.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class ConvertersTest {
    private val converters = Converters()

    @Test
    fun transactionType_roundTripsThroughRoomConverter() {
        TransactionType.entries.forEach { type ->
            assertEquals(type.name, converters.fromTransactionType(type))
            assertEquals(type, converters.toTransactionType(type.name))
        }
    }

    @Test
    fun unknownTransactionType_isRejected() {
        assertThrows(IllegalArgumentException::class.java) {
            converters.toTransactionType("UNKNOWN")
        }
    }
}
