package com.proj.hslnav.core.data.json

internal sealed interface JsonValue {
    data class Object(val entries: Map<String, JsonValue>) : JsonValue
    data class Array(val items: List<JsonValue>) : JsonValue
    data class Str(val value: String) : JsonValue
    data class Num(val value: Double) : JsonValue
    data class Bool(val value: Boolean) : JsonValue
    data object Null : JsonValue
}

internal fun parseJson(input: String): JsonValue {
    val parser = JsonReader(input)
    val value = parser.readValue()
    parser.skipWhitespace()
    require(parser.isAtEnd()) { "Unexpected trailing content at index ${parser.position}." }
    return value
}

internal fun JsonValue.asObject(): JsonValue.Object =
    this as? JsonValue.Object ?: error("Expected JSON object.")

internal fun JsonValue.asArray(): JsonValue.Array =
    this as? JsonValue.Array ?: error("Expected JSON array.")

internal fun JsonValue.asString(): String =
    (this as? JsonValue.Str)?.value ?: error("Expected JSON string.")

internal fun JsonValue.asDouble(): Double =
    (this as? JsonValue.Num)?.value ?: error("Expected JSON number.")

internal fun JsonValue.asInt(): Int = asDouble().toInt()

private class JsonReader(private val text: String) {
    var position: Int = 0
        private set

    fun isAtEnd(): Boolean = position >= text.length

    fun skipWhitespace() {
        while (position < text.length && text[position].isWhitespace()) {
            position++
        }
    }

    fun readValue(): JsonValue {
        skipWhitespace()
        require(position < text.length) { "Unexpected end of JSON input." }
        return when (val ch = text[position]) {
            '{' -> readObject()
            '[' -> readArray()
            '"' -> JsonValue.Str(readString())
            't' -> {
                expectLiteral("true")
                JsonValue.Bool(true)
            }
            'f' -> {
                expectLiteral("false")
                JsonValue.Bool(false)
            }
            'n' -> {
                expectLiteral("null")
                JsonValue.Null
            }
            '-', in '0'..'9' -> JsonValue.Num(readNumber())
            else -> error("Unexpected character '$ch' at index $position.")
        }
    }

    private fun readObject(): JsonValue.Object {
        expectChar('{')
        skipWhitespace()
        val entries = linkedMapOf<String, JsonValue>()
        if (peekChar() == '}') {
            position++
            return JsonValue.Object(entries)
        }
        while (true) {
            skipWhitespace()
            val key = readString()
            skipWhitespace()
            expectChar(':')
            val value = readValue()
            entries[key] = value
            skipWhitespace()
            when (val next = peekChar()) {
                ',' -> position++
                '}' -> {
                    position++
                    return JsonValue.Object(entries)
                }
                else -> error("Expected ',' or '}' in object at index $position, found '$next'.")
            }
        }
    }

    private fun readArray(): JsonValue.Array {
        expectChar('[')
        skipWhitespace()
        val items = mutableListOf<JsonValue>()
        if (peekChar() == ']') {
            position++
            return JsonValue.Array(items)
        }
        while (true) {
            items += readValue()
            skipWhitespace()
            when (val next = peekChar()) {
                ',' -> position++
                ']' -> {
                    position++
                    return JsonValue.Array(items)
                }
                else -> error("Expected ',' or ']' in array at index $position, found '$next'.")
            }
        }
    }

    private fun readString(): String {
        expectChar('"')
        val builder = StringBuilder()
        while (position < text.length) {
            val ch = text[position++]
            when (ch) {
                '"' -> return builder.toString()
                '\\' -> {
                    require(position < text.length) { "Unterminated escape sequence." }
                    when (val escaped = text[position++]) {
                        '"' -> builder.append('"')
                        '\\' -> builder.append('\\')
                        '/' -> builder.append('/')
                        'b' -> builder.append('\b')
                        'f' -> builder.append('\u000C')
                        'n' -> builder.append('\n')
                        'r' -> builder.append('\r')
                        't' -> builder.append('\t')
                        'u' -> {
                            require(position + 4 <= text.length) { "Incomplete unicode escape." }
                            val hex = text.substring(position, position + 4)
                            position += 4
                            builder.append(hex.toInt(16).toChar())
                        }
                        else -> error("Invalid escape sequence '\\$escaped'.")
                    }
                }
                else -> builder.append(ch)
            }
        }
        error("Unterminated JSON string.")
    }

    private fun readNumber(): Double {
        val start = position
        if (peekChar() == '-') position++
        while (position < text.length && text[position] in '0'..'9') position++
        if (peekChar() == '.') {
            position++
            while (position < text.length && text[position] in '0'..'9') position++
        }
        if (peekChar() == 'e' || peekChar() == 'E') {
            position++
            if (peekChar() == '+' || peekChar() == '-') position++
            while (position < text.length && text[position] in '0'..'9') position++
        }
        val token = text.substring(start, position)
        return token.toDoubleOrNull() ?: error("Invalid JSON number '$token' at index $start.")
    }

    private fun expectChar(expected: Char) {
        require(position < text.length && text[position] == expected) {
            "Expected '$expected' at index $position."
        }
        position++
    }

    private fun expectLiteral(literal: String) {
        require(text.startsWith(literal, startIndex = position)) {
            "Expected '$literal' at index $position."
        }
        position += literal.length
    }

    private fun peekChar(): Char? = text.getOrNull(position)
}
