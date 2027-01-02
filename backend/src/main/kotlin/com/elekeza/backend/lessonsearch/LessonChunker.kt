package com.elekeza.backend.lessonsearch

import com.elekeza.backend.content.LessonContent

/** Cuts a lesson into passages short enough to compare and to show to the tutor. */
object LessonChunker {
    const val MAX_CHARS = 1_200
    const val MAX_CHUNKS = 40

    /**
     * Uses exactly the text a learner can read. The stored lesson also holds the
     * quiz with its answer key, which must never reach the index or the tutor.
     */
    fun chunks(lesson: LessonContent, rawText: String?): List<String> {
        val parts = lesson.sections.map { listOf(it.heading, it.body).filter(String::isNotBlank).joinToString("\n") } +
            lesson.keyTerms.map { (term, meaning) -> "$term: $meaning" }.joinToString("\n")
        val readable = parts.filter { it.isNotBlank() }.ifEmpty { listOfNotNull(rawText) }
        return readable.flatMap(::split).filter { it.isNotBlank() }.take(MAX_CHUNKS)
    }

    private fun split(text: String): List<String> {
        val out = mutableListOf<String>()
        val current = StringBuilder()
        for (sentence in text.trim().split(Regex("(?<=[.!?])\\s+|\\n{2,}")).flatMap { it.chunked(MAX_CHARS) }) {
            if (current.isNotEmpty() && current.length + sentence.length + 1 > MAX_CHARS) {
                out += current.toString()
                current.clear()
            }
            if (current.isNotEmpty()) current.append(' ')
            current.append(sentence)
        }
        if (current.isNotEmpty()) out += current.toString()
        return out
    }
}
