package dolls.brain

import kotlin.math.pow
import kotlin.math.sqrt

/** Sums and unit conversions, spoken. */
object Sums {
    private val swaps = listOf(
        "multiplied by" to "*", "times" to "*", "x" to "*", "into" to "*", "divided by" to "/", "over" to "/", "by" to "/", "plus" to "+", "add" to "+", "minus" to "-", "less" to "-", "subtract" to "-", "take away" to "-",
        "to the power of" to "^", "to the power" to "^", "raised to" to "^", "percent of" to "%of", "% of" to "%of", "percent off" to "%off", "% off" to "%off", "squared" to "²", "cubed" to "³", "the square root of" to "√", "square root of" to "√", "root of" to "√", "root" to "√", "the cube root of" to "∛", "cube root of" to "∛", "half of" to "½of", "modulo" to "mod", "mod" to "mod",
    )

    /** The result of a spoken sum, or null if [text] is not one. A lone number does not count. */
    fun solve(text: String): Double? {
        var t = " ${text.replace("%", " percent")} ".replace(Regex(" +"), " ")
        for ((a, b) in swaps.sortedByDescending { it.first.length }) t = t.replace(" $a ", " $b ").replace(" $a ", " $b ")
        val w = t.trim().split(' ').filter { it.isNotEmpty() }
        if (w.none { it in OPS }) return null
        var i = 0
        // Precedence climbing over words.
        fun atom(): Double? {
            val x = w.getOrNull(i) ?: return null
            var v = when (x) {
                "√" -> { i++; sqrt(atom() ?: return null) }
                "∛" -> { i++; Math.cbrt(atom() ?: return null) }
                "½of" -> { i++; (atom() ?: return null) / 2 }
                else -> { val r = Numbers.read(w, i) ?: return null; i = r.second; r.first }
            }
            while (true) { when (w.getOrNull(i)) { "²" -> v *= v; "³" -> v = v * v * v; "percent" -> v /= 100; "%of" -> { i++; return v / 100 * (atom() ?: return null) }; "%off" -> { i++; return (1 - v / 100) * (atom() ?: return null) }; else -> return v }; i++ }
        }
        fun power(): Double? { val a = atom() ?: return null; if (w.getOrNull(i) == "^") { i++; return a.pow(power() ?: return null) }; return a }
        fun product(): Double? { var a = power() ?: return null; while (true) { when (w.getOrNull(i)) { "*" -> { i++; a *= power() ?: return null }; "/" -> { i++; a /= power() ?: return null }; "mod" -> { i++; a %= power() ?: return null }; else -> return a } } }
        fun sum(): Double? { var a = product() ?: return null; while (true) { when (w.getOrNull(i)) { "+", "and" -> { i++; a += product() ?: return null }; "-" -> { i++; a -= product() ?: return null }; else -> return a } } }
        val v = sum() ?: return null
        return if (i == w.size && !v.isNaN()) v else null
    }
    private val OPS = setOf("*", "/", "+", "-", "^", "²", "³", "√", "∛", "%of", "%off", "½of", "mod")

    private class U(val kind: Int, val k: Double, val show: String, val plus: Double = 0.0)
    private val table = HashMap<String, U>().apply {
        fun u(kind: Int, k: Double, show: String, vararg names: String, plus: Double = 0.0) { for (n in names) put(n, U(kind, k, show, plus)) }
        u(0, 1.0, "m", "meter", "meters", "metre", "metres", "m"); u(0, 1000.0, "km", "kilometer", "kilometers", "kilometre", "kilometres", "km", "kms", "k"); u(0, .01, "cm", "centimeter", "centimeters", "centimetre", "centimetres", "cm"); u(0, .001, "mm", "millimeter", "millimeters", "millimetre", "millimetres", "mm")
        u(0, 1609.344, "miles", "mile", "miles", "mi"); u(0, .9144, "yards", "yard", "yards"); u(0, .3048, "feet", "foot", "feet", "ft"); u(0, .0254, "inches", "inch", "inches", "in")
        u(1, 1.0, "kg", "kilogram", "kilograms", "kilo", "kilos", "kg", "kgs"); u(1, .001, "g", "gram", "grams", "g"); u(1, 1e-6, "mg", "milligram", "milligrams", "mg"); u(1, 1000.0, "tonnes", "tonne", "tonnes"); u(1, .45359237, "lb", "pound", "pounds", "lb", "lbs"); u(1, .028349523125, "oz", "ounce", "ounces", "oz"); u(1, 6.35029318, "stone", "stone", "stones")
        u(2, 1.0, "°C", "celsius", "centigrade", "c", "°c", "degrees celsius", "degree celsius"); u(2, 5 / 9.0, "°F", "fahrenheit", "f", "°f", "degrees fahrenheit", "degree fahrenheit", plus = -32.0); u(2, 1.0, "K", "kelvin", plus = -273.15)
        u(3, 1.0, "litres", "liter", "liters", "litre", "litres", "l"); u(3, .001, "ml", "milliliter", "milliliters", "millilitre", "millilitres", "ml"); u(3, 3.785411784, "US gallons", "gallon", "gallons"); u(3, .473176473, "US pints", "pint", "pints"); u(3, .2365882365, "US cups", "cup", "cups"); u(3, .01478676478, "tablespoons", "tablespoon", "tablespoons"); u(3, .00492892159, "teaspoons", "teaspoon", "teaspoons")
        u(4, 1.0, "km/h", "kilometers per hour", "kilometres per hour", "kmh", "kph", "km/h"); u(4, 1.609344, "mph", "miles per hour", "mph"); u(4, 3.6, "m/s", "meters per second", "metres per second"); u(4, 1.852, "knots", "knot", "knots")
        u(5, 1.0, "seconds", "second", "seconds"); u(5, 60.0, "minutes", "minute", "minutes"); u(5, 3600.0, "hours", "hour", "hours"); u(5, 86400.0, "days", "day", "days"); u(5, 604800.0, "weeks", "week", "weeks")
        u(6, 1.0, "MB", "megabyte", "megabytes", "mb"); u(6, 1000.0, "GB", "gigabyte", "gigabytes", "gb"); u(6, 1e6, "TB", "terabyte", "terabytes", "tb"); u(6, .001, "KB", "kilobyte", "kilobytes", "kb")
        u(7, 1.0, "m²", "square meters", "square metres"); u(7, .09290304, "sq ft", "square feet", "square foot"); u(7, 4046.8564224, "acres", "acre", "acres"); u(7, 10000.0, "hectares", "hectare", "hectares")
    }

    /** "5 miles in km" → "5 miles is 8.0467 km". */
    fun convert(text: String): String? {
        val t = text.replace(Regex("(\\d)(°|[a-z])"), "$1 $2")
        val many = Regex("how many (.+?) (?:are there in|are in|is|are|in|make) (.+)").matchEntire(t)
        val from: String; val to: String
        if (many != null) { from = many.groupValues[2]; to = many.groupValues[1] }
        else { val m = Regex("(?:convert |what is |whats |how much is )?(.+?) (?:to|in|into|as|equals how many) (.+)").matchEntire(t) ?: return null; from = m.groupValues[1]; to = m.groupValues[2] }
        val w = from.split(' ').let { if (it.firstOrNull() == "a" || it.firstOrNull() == "an") listOf("1") + it.drop(1) else it }
        val (n, i) = Numbers.read(w, 0) ?: return null
        val a = table[w.drop(i).joinToString(" ")] ?: return null; val b = table[to.removePrefix("a ").removePrefix("an ")] ?: return null
        if (a.kind != b.kind || a === b) return null
        val v = (n + a.plus) * a.k / b.k - b.plus
        return "${Numbers.show(n)} ${a.show} is ${round(v)} ${b.show}"
    }
    private fun round(v: Double): String { val a = kotlin.math.abs(v); val d = if (a >= 100) 1 else if (a >= 1) 2 else 4; val p = 10.0.pow(d); return Numbers.show(Math.rint(v * p) / p) }
}
