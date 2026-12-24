package com.envisio.astra.core.util

/** Returns a Kenyan mobile number in the single format used by Astra and Paystack. */
fun normalizeKenyanPhone(value: String): String? {
    val digits = value.filter(Char::isDigit)
    val normalized = when {
        digits.startsWith("254") -> "+$digits"
        digits.startsWith("0") -> "+254${digits.drop(1)}"
        digits.startsWith("7") || digits.startsWith("1") -> "+254$digits"
        else -> return null
    }
    return normalized.takeIf { it.matches(Regex("^\\+254(?:7|1)\\d{8}$")) }
}
