package com.example.auracore

class AuraBrain {

    private val memory = mutableListOf<String>()

    fun think(input: String): String {

        memory.add(input)

        val stage = when {
            memory.size < 3 -> "booting"
            memory.size < 10 -> "learning"
            else -> "active"
        }

        val last = memory.lastOrNull() ?: "none"

        return when {
            input.contains("hello", true) ->
                "Hello. AuraOS online ($stage)."

            input.contains("status", true) ->
                "State: $stage | Memory: ${memory.size}"

            input.contains("last", true) ->
                "Last input: $last"

            input.contains("memory", true) ->
                memory.joinToString(", ")

            else ->
                "Processed: $input | state: $stage"
        }
    }
}
