package com.example.offlinemesh

import java.util.UUID

/**
 * A single chat message.
 *
 * [id] lets every phone in the mesh recognize "I've already seen this one"
 * so the same message doesn't loop forever or show up twice.
 *
 * [ttl] (time-to-live) is how many more times this message is allowed to
 * hop from phone to phone. Each relay decrements it by one; when it hits
 * zero, phones stop forwarding it. This is what lets a message reach a
 * phone that's out of direct radio range, by hopping through others.
 */
data class ChatMessage(
    val id: String = UUID.randomUUID().toString(),
    val senderId: String,
    val senderName: String,
    val text: String,
    val timestamp: Long = System.currentTimeMillis(),
    var ttl: Int = 5
) {

    /** Encodes this message as plain bytes to send over the radio link. */
    fun toWire(): String {
        val safeName = senderName.replace("\\", "\\\\").replace("|", "\\|")
        val safeText = text.replace("\\", "\\\\").replace("|", "\\|").replace("\n", "\\n")
        return listOf(id, senderId, safeName, safeText, timestamp.toString(), ttl.toString())
            .joinToString("|")
    }

    companion object {
        fun fromWire(wire: String): ChatMessage? {
            return try {
                val parts = splitEscaped(wire)
                ChatMessage(
                    id = parts[0],
                    senderId = parts[1],
                    senderName = unescape(parts[2]),
                    text = unescape(parts[3]).replace("\\n", "\n"),
                    timestamp = parts[4].toLong(),
                    ttl = parts[5].toInt()
                )
            } catch (e: Exception) {
                null
            }
        }

        private fun unescape(s: String) = s.replace("\\|", "|").replace("\\\\", "\\")

        private fun splitEscaped(s: String): List<String> {
            val result = mutableListOf<String>()
            val current = StringBuilder()
            var i = 0
            while (i < s.length) {
                if (s[i] == '\\' && i + 1 < s.length) {
                    current.append(s[i]).append(s[i + 1])
                    i += 2
                } else if (s[i] == '|') {
                    result.add(current.toString())
                    current.clear()
                    i++
                } else {
                    current.append(s[i])
                    i++
                }
            }
            result.add(current.toString())
            return result
        }
    }
}
