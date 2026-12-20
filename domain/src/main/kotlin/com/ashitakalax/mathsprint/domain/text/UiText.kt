package com.ashitakalax.mathsprint.domain.text

/**
 * Text that the domain layer produces for people to read: hints, explanations, solver steps.
 *
 * The domain has no Android resources, so it names a [TextKey] and the arguments to format into
 * it. The app maps each key to a string resource, which keeps every word of copy in
 * `strings.xml`. An argument is either a literal (a number or an expression such as `7 × 8`) or
 * another piece of text, such as the name of an object to count.
 */
data class UiText(val key: TextKey, val args: List<UiArg> = emptyList()) {
    companion object {
        /** Builds text from loose arguments: [UiText] and [TextKey] nest, anything else is a literal. */
        fun of(key: TextKey, vararg args: Any): UiText = UiText(key, args.map(::toArg))

        private fun toArg(value: Any): UiArg = when (value) {
            is UiText -> UiArg.Nested(value)
            is TextKey -> UiArg.Nested(UiText(value))
            else -> UiArg.Literal(value.toString())
        }
    }
}

sealed interface UiArg {
    data class Literal(val value: String) : UiArg
    data class Nested(val text: UiText) : UiArg
}

/** A readable form for tests and logs: the key followed by its arguments. */
fun UiText.debugString(): String =
    if (args.isEmpty()) key.name
    else key.name + args.joinToString(prefix = "(", postfix = ")") { arg ->
        when (arg) {
            is UiArg.Literal -> arg.value
            is UiArg.Nested -> arg.text.debugString()
        }
    }
