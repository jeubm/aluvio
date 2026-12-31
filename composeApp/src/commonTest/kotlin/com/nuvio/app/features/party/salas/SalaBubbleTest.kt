package com.nuvio.app.features.party.salas

import kotlin.test.Test
import kotlin.test.assertEquals

class SalaBubbleTest {
    private fun message(id: String, from: String) = SalaChatMessage(id, from, from, "hola")

    @Test
    fun `counts what others sent after the last one seen`() {
        val chat = listOf(message("1", "ana"), message("2", "ana"), message("3", "yo"), message("4", "ana"))
        assertEquals(2, unreadChat(chat, "1", "yo"))
        assertEquals(3, unreadChat(chat, "", "yo"))
        assertEquals(0, unreadChat(chat, null, "yo"))
        assertEquals(0, unreadChat(chat, "gone", "yo"))
    }

    @Test
    fun `only new reactions float`() {
        val before = mapOf("😂" to listOf("ana"), "❤️" to listOf("ana"))
        val after = mapOf("😂" to listOf("ana", "bea"), "❤️" to emptyList(), "😮" to listOf("yo"))
        assertEquals(listOf("😂", "😮"), addedReactions(before, after))
    }
}
