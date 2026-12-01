package com.inkwell.notes.editor

/** Blocks -> HTML in the same shape the web editor uses, so the web app can open it. */
object HtmlExport {
    fun toHtml(blocks: List<Block>): String {
        val trimmed = blocks.toMutableList()
        // A trailing empty paragraph is only there so you can keep typing after an image / table / divider.
        while (trimmed.isNotEmpty()) {
            val last = trimmed.last()
            if (last is TextBlock && last.kind == Kind.Paragraph && last.text.isEmpty()) trimmed.removeAt(trimmed.size - 1) else break
        }
        if (trimmed.isEmpty()) return ""
        val sb = StringBuilder()
        var i = 0
        while (i < trimmed.size) {
            val b = trimmed[i]
            if (b is TextBlock && b.kind.isList) {
                var j = i
                while (j < trimmed.size && (trimmed[j] as? TextBlock)?.kind?.isList == true) j++
                writeLists(sb, trimmed.subList(i, j).map { it as TextBlock })
                i = j
                continue
            }
            if (b is TextBlock && b.kind == Kind.Quote) {
                var j = i
                while (j < trimmed.size && (trimmed[j] as? TextBlock)?.kind == Kind.Quote) j++
                val run = trimmed.subList(i, j).map { it as TextBlock }
                if (run.size == 1) {
                    sb.append("<blockquote").append(alignAttr(run[0].align)).append('>').append(inline(run[0])).append("</blockquote>")
                } else {
                    sb.append("<blockquote>")
                    for (q in run) sb.append("<p").append(alignAttr(q.align)).append('>').append(inlineOrBr(q)).append("</p>")
                    sb.append("</blockquote>")
                }
                i = j
                continue
            }
            when (b) {
                is TextBlock -> when (b.kind) {
                    Kind.Paragraph -> sb.append("<p").append(alignAttr(b.align)).append('>').append(inlineOrBr(b)).append("</p>")
                    Kind.H1 -> heading(sb, "h1", b)
                    Kind.H2 -> heading(sb, "h2", b)
                    Kind.H3 -> heading(sb, "h3", b)
                    Kind.Code -> {
                        val cls = if (b.lang.isNotBlank()) " class=\"language-${Html.escapeAttr(b.lang)}\"" else ""
                        sb.append("<pre><code").append(cls).append('>').append(Html.escapeText(b.text)).append("</code></pre>")
                    }
                    else -> {}
                }
                is DividerBlock -> sb.append("<hr>")
                is ImageBlock -> {
                    val media = if (b.badge) "badge" else if (b.drawing) "drawing" else "image"
                    val fig = if (b.badge) "badge-figure" else if (b.drawing) "drawing-figure" else "photo-figure"
                    sb.append("<figure class=\"editor-figure ").append(fig).append("\" contenteditable=\"false\" data-media=\"").append(media)
                        .append("\"").append(if (b.href.isNotEmpty()) " data-href=\"" + Html.escapeAttr(b.href) + "\"" else "").append(" style=\"width:").append(b.width).append("px\"><img src=\"").append(Html.escapeAttr(b.src))
                        .append("\" alt=\"").append(Html.escapeAttr(b.alt)).append("\" class=\"editor-inline-image\" loading=\"lazy\"></figure>")
                }
                is TableBlock -> writeTable(sb, b)
                is RawBlock -> sb.append(b.html)
            }
            i++
        }
        return sb.toString()
    }

    private fun heading(sb: StringBuilder, tag: String, b: TextBlock) {
        sb.append('<').append(tag).append(alignAttr(b.align)).append('>').append(inlineOrBr(b)).append("</").append(tag).append('>')
    }

    private fun alignAttr(a: Align): String = when (a) {
        Align.Left -> ""
        Align.Center -> " style=\"text-align:center\""
        Align.Right -> " style=\"text-align:right\""
        Align.Justify -> " style=\"text-align:justify\""
    }

    private fun inlineOrBr(b: TextBlock): String = if (b.text.isEmpty()) "<br>" else inline(b)

    private class OpenList(val tag: String, val cls: String, var liOpen: Boolean)

    private fun writeLists(sb: StringBuilder, items: List<TextBlock>) {
        val open = ArrayList<OpenList>()
        fun listOf(k: Kind) = when (k) {
            Kind.Numbered -> OpenList("ol", "", false)
            Kind.Check -> OpenList("ul", " class=\"check-list\" data-type=\"taskList\"", false)
            else -> OpenList("ul", "", false)
        }
        fun closeList() {
            val l = open.removeAt(open.size - 1)
            if (l.liOpen) sb.append("</li>")
            sb.append("</").append(l.tag).append('>')
        }
        var prevIndent = -1
        for (it in items) {
            val target = minOf(it.indent, prevIndent + 1, open.size).coerceAtLeast(0)
            while (open.size > target + 1) closeList()
            val want = listOf(it.kind)
            if (open.size == target + 1) {
                val last = open.last()
                if (last.tag != want.tag || last.cls != want.cls) {
                    closeList()
                    sb.append('<').append(want.tag).append(want.cls).append('>')
                    open.add(want)
                } else if (last.liOpen) {
                    sb.append("</li>")
                    last.liOpen = false
                }
            } else {
                sb.append('<').append(want.tag).append(want.cls).append('>')
                open.add(want)
            }
            val l = open.last()
            if (it.kind == Kind.Check) {
                val c = if (it.checked) "true" else "false"
                sb.append("<li data-checked=\"").append(c).append("\"><label data-check-label=\"true\"><span class=\"check-box\" contenteditable=\"false\" role=\"checkbox\" aria-checked=\"")
                    .append(c).append("\" data-checked=\"").append(c).append("\" tabindex=\"-1\"></span><span class=\"check-text\">")
                    .append(inlineOrBr(it)).append("</span></label>")
            } else {
                sb.append("<li>").append(inline(it))
            }
            l.liOpen = true
            prevIndent = target
        }
        while (open.isNotEmpty()) closeList()
    }

    private fun writeTable(sb: StringBuilder, t: TableBlock) {
        sb.append("<div class=\"md-table-wrap\"><table>")
        t.rows.forEachIndexed { r, row ->
            val head = t.header && r == 0
            if (head) sb.append("<thead>")
            if (r == (if (t.header) 1 else 0)) sb.append("<tbody>")
            sb.append("<tr>")
            for (cell in row) sb.append(if (head) "<th>" else "<td>").append(Html.escapeText(cell)).append(if (head) "</th>" else "</td>")
            sb.append("</tr>")
            if (head) sb.append("</thead>")
        }
        if (t.rows.size > (if (t.header) 1 else 0)) sb.append("</tbody>")
        sb.append("</table></div>")
    }

    private fun tagFor(f: Int): String = when (f) {
        Fmt.BOLD -> "strong"
        Fmt.ITALIC -> "em"
        Fmt.UNDERLINE -> "u"
        Fmt.STRIKE -> "s"
        Fmt.MARK -> "mark"
        Fmt.CODE -> "code"
        Fmt.SUP -> "sup"
        Fmt.SUB -> "sub"
        else -> "span"
    }

    private fun escapeSpaces(s: String): String {
        val e = Html.escapeText(s)
        if (!e.contains("  ")) return e
        return Regex(" {2,}").replace(e) { m -> " " + "&nbsp;".repeat(m.value.length - 1) }
    }

    fun inline(b: TextBlock): String {
        val text = b.text
        if (text.isEmpty()) return ""
        val cuts = sortedSetOf(0, text.length)
        for (m in b.marks) { cuts.add(m.start.coerceIn(0, text.length)); cuts.add(m.end.coerceIn(0, text.length)) }
        val pts = cuts.toList()
        data class Open(val fmt: Int, val link: String?)
        val stack = ArrayList<Open>()
        val sb = StringBuilder()
        fun close(n: Int) {
            repeat(n) {
                val o = stack.removeAt(stack.size - 1)
                sb.append("</").append(if (o.fmt == Fmt.LINK) "a" else tagFor(o.fmt)).append('>')
            }
        }
        for (k in 0 until pts.size - 1) {
            val a = pts[k]
            val z = pts[k + 1]
            if (z <= a) continue
            val want = ArrayList<Open>()
            for (f in Fmt.ALL) {
                val m = b.marks.firstOrNull { it.fmt == f && a >= it.start && a < it.end } ?: continue
                want.add(Open(f, if (f == Fmt.LINK) m.link else null))
            }
            var common = 0
            while (common < stack.size && common < want.size && stack[common] == want[common]) common++
            close(stack.size - common)
            for (o in want.subList(common, want.size)) {
                if (o.fmt == Fmt.LINK) sb.append("<a href=\"").append(Html.escapeAttr(o.link ?: "")).append("\" target=\"_blank\" rel=\"noreferrer\">")
                else sb.append('<').append(tagFor(o.fmt)).append('>')
                stack.add(o)
            }
            sb.append(escapeSpaces(text.substring(a, z)))
        }
        close(stack.size)
        return sb.toString()
    }
}
