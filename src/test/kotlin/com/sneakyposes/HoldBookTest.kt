package com.sneakyposes

import com.sneakyposes.util.HoldBook
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.util.UUID

class HoldBookTest {

    private val book = HoldBook()
    private val who = UUID.randomUUID()

    @Test
    fun `held until every plugin has released them`() {
        book.hold(who, "A")
        book.hold(who, "A")
        book.hold(who, "B")
        book.release(who, "A")
        assertTrue(book.held(who))
        book.release(who, "B")
        assertFalse(book.held(who))
    }

    @Test
    fun `a pose that ends or a plugin that stops lets go`() {
        book.hold(who, "A")
        book.ended(who)
        assertFalse(book.held(who))
        book.hold(who, "A")
        book.disabled("A")
        assertFalse(book.held(who))
    }
}
