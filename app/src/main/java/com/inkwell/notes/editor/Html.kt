package com.inkwell.notes.editor

/** Tiny tolerant HTML tree: just enough to read what the web editor saves. */
class HNode(val tag: String?, val attrs: Map<String, String> = emptyMap(), val text: String? = null) {
    val children = ArrayList<HNode>()
    val isText: Boolean get() = text != null
    fun hasClass(c: String): Boolean = (attrs["class"] ?: "").split(' ', '\t', '\n').contains(c)

    fun outerHtml(): String {
        if (text != null) return Html.escapeText(text)
        val sb = StringBuilder("<").append(tag)
        for ((k, v) in attrs) sb.append(' ').append(k).append("=\"").append(Html.escapeAttr(v)).append('"')
        if (tag in Html.VOID) return sb.append('>').toString()
        sb.append('>')
        for (c in children) sb.append(c.outerHtml())
        return sb.append("</").append(tag).append('>').toString()
    }
}

object Html {
    val VOID = setOf("br", "hr", "img", "input", "meta", "link", "area", "base", "col", "embed", "source", "track", "wbr")
    private val RAW_TEXT = setOf("script", "style")

    fun escapeText(s: String): String = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
    fun escapeAttr(s: String): String = escapeText(s).replace("\"", "&quot;")

    private val NAMED = mapOf(
        "amp" to "&", "lt" to "<", "gt" to ">", "quot" to "\"", "apos" to "'", "nbsp" to "\u00A0",
        "copy" to "\u00A9", "reg" to "\u00AE", "hellip" to "\u2026", "mdash" to "\u2014", "ndash" to "\u2013",
        "lsquo" to "\u2018", "rsquo" to "\u2019", "ldquo" to "\u201C", "rdquo" to "\u201D", "bull" to "\u2022",
        "middot" to "\u00B7", "trade" to "\u2122", "euro" to "\u20AC",
    )

    /** Decodes entities. &nbsp; becomes U+00A0 so callers can tell it from collapsible whitespace. */
    fun decode(s: String): String {
        if (!s.contains('&')) return s
        val sb = StringBuilder()
        var i = 0
        while (i < s.length) {
            val c = s[i]
            if (c == '&') {
                val semi = s.indexOf(';', i + 1)
                if (semi in (i + 2)..(i + 10)) {
                    val name = s.substring(i + 1, semi)
                    val rep: String? = when {
                        name.startsWith("#x") || name.startsWith("#X") -> name.substring(2).toIntOrNull(16)?.let { String(Character.toChars(it)) }
                        name.startsWith("#") -> name.substring(1).toIntOrNull()?.let { String(Character.toChars(it)) }
                        else -> NAMED[name]
                    }
                    if (rep != null) {
                        sb.append(rep)
                        i = semi + 1
                        continue
                    }
                }
            }
            sb.append(c)
            i++
        }
        return sb.toString()
    }

    fun parse(html: String): List<HNode> {
        val root = HNode("#root")
        val stack = ArrayList<HNode>()
        stack.add(root)
        var i = 0
        val n = html.length
        val textBuf = StringBuilder()
        fun flushText() {
            if (textBuf.isNotEmpty()) {
                stack.last().children.add(HNode(null, text = textBuf.toString()))
                textBuf.setLength(0)
            }
        }
        while (i < n) {
            val c = html[i]
            if (c != '<') {
                val next = html.indexOf('<', i).let { if (it < 0) n else it }
                textBuf.append(html, i, next)
                i = next
                continue
            }
            if (html.startsWith("<!--", i)) {
                val end = html.indexOf("-->", i + 4)
                i = if (end < 0) n else end + 3
                continue
            }
            if (i + 1 < n && html[i + 1] == '!') {
                val end = html.indexOf('>', i)
                i = if (end < 0) n else end + 1
                continue
            }
            if (i + 1 < n && html[i + 1] == '/') {
                val end = html.indexOf('>', i)
                if (end < 0) { i = n; continue }
                val name = html.substring(i + 2, end).trim().lowercase()
                flushText()
                var idx = stack.size - 1
                while (idx > 0 && stack[idx].tag != name) idx--
                if (idx > 0) while (stack.size > idx) stack.removeAt(stack.size - 1)
                i = end + 1
                continue
            }
            // start tag
            var j = i + 1
            if (j >= n || !(html[j].isLetter())) {
                textBuf.append('<')
                i++
                continue
            }
            while (j < n && !html[j].isWhitespace() && html[j] != '>' && html[j] != '/') j++
            val name = html.substring(i + 1, j).lowercase()
            val attrs = LinkedHashMap<String, String>()
            var selfClose = false
            while (j < n && html[j] != '>') {
                if (html[j].isWhitespace()) { j++; continue }
                if (html[j] == '/') { selfClose = true; j++; continue }
                var k = j
                while (k < n && !html[k].isWhitespace() && html[k] != '=' && html[k] != '>' && html[k] != '/') k++
                val an = html.substring(j, k).lowercase()
                j = k
                while (j < n && html[j].isWhitespace()) j++
                var av = ""
                if (j < n && html[j] == '=') {
                    j++
                    while (j < n && html[j].isWhitespace()) j++
                    if (j < n && (html[j] == '"' || html[j] == '\'')) {
                        val q = html[j]
                        val e = html.indexOf(q, j + 1).let { if (it < 0) n else it }
                        av = html.substring(j + 1, e)
                        j = minOf(n, e + 1)
                    } else {
                        var e = j
                        while (e < n && !html[e].isWhitespace() && html[e] != '>') e++
                        av = html.substring(j, e)
                        j = e
                    }
                }
                if (an.isNotEmpty()) attrs[an] = decode(av)
            }
            i = if (j < n) j + 1 else n
            flushText()
            val node = HNode(name, attrs)
            stack.last().children.add(node)
            if (name in RAW_TEXT) {
                val close = html.indexOf("</$name", i, ignoreCase = true)
                val end = if (close < 0) n else close
                if (end > i) node.children.add(HNode(null, text = html.substring(i, end)))
                val gt = if (close < 0) n else html.indexOf('>', close).let { if (it < 0) n else it + 1 }
                i = gt
                continue
            }
            if (name !in VOID && !selfClose) stack.add(node)
        }
        flushText()
        return root.children
    }
}
