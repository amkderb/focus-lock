package com.ace.focuslock

import java.util.Locale
import java.util.Random
import kotlin.math.abs

object Gate {
    data class Q(val text: String, val answer: Double)

    fun make(): Q {
        val r = Random()
        val a = 17 + r.nextInt(83)
        val b = 3 + r.nextInt(7)
        val c = 11 + r.nextInt(89)
        val ds = listOf(3, 6, 7, 9, 11, 12, 13)
        val d = ds[r.nextInt(ds.size)]
        val ans = (a * b + c).toDouble() / d
        return Q("($a × $b + $c) ÷ $d", ans)
    }

    fun fmt(v: Double): String = String.format(Locale.US, "%.5f", v)

    fun check(input: String, q: Q): Boolean {
        val clean = input.trim().replace(',', '.')
        val v = clean.toDoubleOrNull() ?: return false
        return abs(v - q.answer) < 0.000005
    }
}
