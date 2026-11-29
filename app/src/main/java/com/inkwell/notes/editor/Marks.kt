package com.inkwell.notes.editor

/** Pure helpers for the inline formatting ranges of one block. */
object Marks {
    fun normalize(marks: List<Mark>, len: Int): List<Mark> {
        val sorted = marks
            .map { it.copy(start = it.start.coerceIn(0, len), end = it.end.coerceIn(0, len)) }
            .filter { it.end > it.start }
            .sortedWith(compareBy({ it.fmt }, { it.link ?: "" }, { it.start }))
        val out = ArrayList<Mark>()
        var cur: Mark? = null
        for (m in sorted) {
            val c = cur
            if (c != null && c.fmt == m.fmt && c.link == m.link && m.start <= c.end) {
                cur = c.copy(end = maxOf(c.end, m.end))
            } else {
                if (c != null) out.add(c)
                cur = m
            }
        }
        if (cur != null) out.add(cur)
        return out.sortedWith(compareBy({ it.start }, { it.fmt }))
    }

    /** All format bits covering the character at [i]. */
    fun fmtAt(marks: List<Mark>, i: Int): Int {
        var bits = 0
        for (m in marks) if (i >= m.start && i < m.end) bits = bits or m.fmt
        return bits
    }

    fun linkAt(marks: List<Mark>, i: Int): String? =
        marks.firstOrNull { it.fmt == Fmt.LINK && i >= it.start && i < it.end }?.link

    /** True if every character in [start, end) has [bit]. */
    fun coversAll(marks: List<Mark>, start: Int, end: Int, bit: Int): Boolean {
        if (end <= start) return false
        for (i in start until end) if (fmtAt(marks, i) and bit == 0) return false
        return true
    }

    /** Removes [bit] from [start, end) (splitting marks when needed). */
    fun subtract(marks: List<Mark>, start: Int, end: Int, bit: Int): List<Mark> {
        val out = ArrayList<Mark>()
        for (m in marks) {
            if (m.fmt != bit || m.end <= start || m.start >= end) {
                out.add(m)
                continue
            }
            if (m.start < start) out.add(m.copy(end = start))
            if (m.end > end) out.add(m.copy(start = end))
        }
        return out
    }

    fun setFmt(marks: List<Mark>, start: Int, end: Int, bit: Int, on: Boolean, link: String?, len: Int): List<Mark> {
        var out = subtract(marks, start, end, bit)
        if (on && end > start) out = out + Mark(start, end, bit, link)
        return normalize(out, len)
    }

    /** Position mapping for "replace old[p, p+d) with k new characters". */
    fun mapEdit(marks: List<Mark>, p: Int, d: Int, k: Int): List<Mark> {
        fun map(x: Int): Int = when {
            x <= p -> x
            x >= p + d -> x + (k - d)
            else -> p
        }
        return marks.map { it.copy(start = map(it.start), end = map(it.end)) }.filter { it.end > it.start }
    }

    /** Makes the range [start, end) carry exactly [bits] (used for freshly typed text). */
    fun overrideRange(marks: List<Mark>, start: Int, end: Int, bits: Int, link: String?, len: Int): List<Mark> {
        var out = marks
        for (b in Fmt.ALL) out = subtract(out, start, end, b)
        for (b in Fmt.ALL) if (bits and b != 0) out = out + Mark(start, end, b, if (b == Fmt.LINK) link else null)
        return normalize(out, len)
    }

    fun slice(marks: List<Mark>, from: Int, to: Int): List<Mark> =
        normalize(
            marks.filter { it.end > from && it.start < to }
                .map { Mark(maxOf(it.start, from) - from, minOf(it.end, to) - from, it.fmt, it.link) },
            to - from,
        )

    fun shift(marks: List<Mark>, by: Int): List<Mark> = marks.map { it.copy(start = it.start + by, end = it.end + by) }
}
