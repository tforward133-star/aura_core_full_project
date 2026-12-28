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

        return when {
            input.contains("hello", true) ->
                "Hello. AuraOS online ($stage)."

            input.contains("status", true) ->
                "State: $stage | Memory: ${memory.size}"

            input.contains("last", true) ->
                "Last input: $input"

            input.contains("memory", true) ->
                memory.joinToString(", ")

            input.contains("scan", true) ->
                "Scan complete. No issues found ($stage mode, ${memory.size} memory nodes)."

            input.contains("boost", true) ->
                "Boost applied. AuraOS is running at full power ($stage mode)."

            input.contains("secure", true) ->
                "Security check passed. AuraOS is locked down ($stage mode)."

            else ->
                "Processed: $input | state: $stage"
        }
    }
}
