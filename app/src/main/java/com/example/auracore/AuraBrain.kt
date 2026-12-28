package com.example.auracore

class AuraBrain {

    private val memory = mutableListOf<String>()

    fun seed(items: List<String>) {
        memory.clear()
        memory.addAll(items.takeLast(100))
    }

    fun history(): List<String> = memory.toList()

    fun think(input: String): String {

        memory.add(input)
        if (memory.size > 100) memory.removeAt(0)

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
