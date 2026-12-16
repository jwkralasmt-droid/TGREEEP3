package com.jokercapital.delivery.data

object YemenPhone {
    private val valid = Regex("^(77|78|73|71|70)\\d{7}$")

    /** Returns "+967XXXXXXXXX" or null when the input is not a valid Yemeni mobile number. */
    fun normalize(input: String): String? {
        var d = input.mapNotNull { c -> Character.digit(c, 10).takeIf { it >= 0 }?.toString() }
            .joinToString("")
        if (d.startsWith("00967")) d = d.removePrefix("00967")
        else if (d.startsWith("967")) d = d.removePrefix("967")
        else if (d.startsWith("0")) d = d.removePrefix("0")
        return if (valid.matches(d)) "+967$d" else null
    }
}
