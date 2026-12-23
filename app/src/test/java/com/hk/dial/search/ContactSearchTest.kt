package com.hk.dial.search

import com.hk.dial.data.contacts.Contact
import com.hk.dial.util.LibPhoneNumberInterpreter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ContactSearchTest {
    private fun contact(id: Long, name: String, vararg numbers: String) = Contact(
        id = id,
        lookupKey = null,
        name = name,
        numbers = numbers.toList(),
        photoUri = null,
        starred = false,
    )

    @Test
    fun `letters never match a number`() {
        // 5646 is "john" on the dialpad, but the query has letters, so the number must not match.
        val alice = contact(1, "Alice", "+1 555 5646")
        assertTrue(ContactSearch.search(listOf(alice), "john").isEmpty())
    }

    @Test
    fun `5646 finds John first`() {
        val alice = contact(1, "Alice", "+1 555 5646") // number substring only
        val john = contact(2, "John", "+1 555 1234") // T9 name prefix
        val results = ContactSearch.search(listOf(alice, john), "5646", interpreter = LibPhoneNumberInterpreter)
        assertEquals("John", results.first().contact.name)
    }

    @Test
    fun `late alphabet contact survives 200+ matches`() {
        // 220 weak (number substring) matches ahead of Zoe in the input list.
        val bulk = (1..220).map { contact(it.toLong(), "Aardvark $it", "+1 555 0963 $it") }
        val zoe = contact(999, "Zoe", "+91 96311 00000") // number prefix after +91 is ignored
        val results = ContactSearch.search(bulk + zoe, "963", limit = 20, countryIso = "IN", interpreter = LibPhoneNumberInterpreter)
        assertEquals("Zoe", results.first().contact.name)
        assertTrue(results.any { it.contact.name == "Zoe" })
    }

    @Test
    fun `leading zero query finds plus 91 number`() {
        val ravi = contact(1, "Ravi", "+91 98765 43210")
        val results = ContactSearch.search(listOf(ravi), "0987", countryIso = "IN", interpreter = LibPhoneNumberInterpreter)
        assertEquals(1, results.size)
        assertEquals("+91 98765 43210", results.first().number)
    }

    @Test
    fun `accents are stripped before matching`() {
        val jose = contact(1, "José", "123")
        assertTrue(ContactSearch.search(listOf(jose), "jose").isNotEmpty())
    }

    @Test
    fun `one result per contact`() {
        val john = contact(1, "John", "111", "222")
        assertEquals(1, ContactSearch.search(listOf(john), "5646", interpreter = LibPhoneNumberInterpreter).size)
    }

    @Test
    fun `initials match`() {
        val johnDoe = contact(1, "John Doe", "123")
        assertTrue(ContactSearch.search(listOf(johnDoe), "jd").isNotEmpty())
    }

    @Test
    fun `mid word name matches are dropped`() {
        val johnny = contact(1, "Johnny", "123")
        assertTrue(ContactSearch.search(listOf(johnny), "ohn").isEmpty())
    }
}
