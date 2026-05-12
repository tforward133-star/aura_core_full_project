fun think(input: String): String {

    memory.add(input)

    val stage = when {
        memory.size < 3 -> "booting"
        memory.size < 10 -> "learning"
        else -> "active"
    }

    return when {
        input.contains("hello", true) ->
            "Hello. AuraOS is online ($stage mode)."

        input.contains("what are you", true) ->
            "I am AuraOS — a modular AI system running in $stage mode."

        input.contains("memory", true) ->
            "Memory size: ${memory.size}. System state: $stage"

        input.contains("status", true) ->
            "AuraOS status: $stage | memory nodes: ${memory.size}"

        else ->
            "Processed: $input | state: $stage"
    }
}
