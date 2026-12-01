package com.inkwell.notes.editor

/** HTML (as saved by the web editor) -> blocks. */
object HtmlImport {
    private sealed class Tok {
        class Text(val s: String, val fmt: Int, val link: String?) : Tok()
        object Break : Tok()
        class Img(val block: ImageBlock) : Tok()
    }

    private val INLINE = setOf(
        "a", "span", "strong", "b", "em", "i", "u", "s", "del", "strike", "mark", "code", "kbd", "sup", "sub",
        "font", "small", "big", "label", "abbr", "cite", "q", "br", "time", "ins", "var", "samp",
    )
    private val SKIP = setOf("script", "style", "button", "input", "textarea", "select", "iframe", "object", "embed", "meta", "link", "form")

    fun parse(html: String): List<Block> {
        val out = ArrayList<Block>()
        blockify(Html.parse(html), out, Align.Left, quote = false)
        return out
    }

    // ── block level ──
    private fun blockify(nodes: List<HNode>, out: MutableList<Block>, align: Align, quote: Boolean) {
        val pending = ArrayList<Tok>()
        fun flush() {
            if (pending.isEmpty()) return
            val hasContent = pending.any { (it is Tok.Text && it.s.any { ch -> !(ch == ' ' || ch == '\n' || ch == '\t' || ch == '\r') }) || it is Tok.Break || it is Tok.Img }
            if (hasContent) emitLines(pending, out, if (quote) Kind.Quote else Kind.Paragraph, align, 0, false, forceOne = false)
            pending.clear()
        }
        for (n in nodes) {
            if (n.isText || (n.tag in INLINE && n.tag !in SKIP) || n.tag == "img") {
                collect(n, 0, null, pending, inPre = false)
                continue
            }
            val tag = n.tag ?: continue
            if (tag in SKIP) continue
            flush()
            when (tag) {
                "p", "h1", "h2", "h3", "h4", "h5", "h6" -> {
                    val kind = when (tag) {
                        "h1" -> Kind.H1
                        "h2" -> Kind.H2
                        "h3", "h4", "h5", "h6" -> Kind.H3
                        else -> if (quote) Kind.Quote else Kind.Paragraph
                    }
                    val toks = ArrayList<Tok>()
                    for (c in n.children) collect(c, 0, null, toks, inPre = false)
                    emitLines(toks, out, kind, alignOf(n, align), 0, false, forceOne = true)
                }
                "div", "section", "article", "main", "header", "footer", "nav", "aside", "center", "figcaption" -> {
                    if (n.hasClass("md-table-wrap") || n.hasClass("code-scroll")) {
                        blockify(n.children, out, align, quote)
                    } else {
                        blockify(n.children, out, if (tag == "center") Align.Center else alignOf(n, align), quote)
                    }
                }
                "ul", "ol" -> processList(n, out, 0)
                "blockquote" -> blockify(n.children, out, alignOf(n, align), quote = true)
                "pre" -> out.add(codeBlock(n))
                "hr" -> out.add(DividerBlock())
                "table" -> out.add(tableBlock(n))
                "figure" -> findImage(n)?.let { out.add(imageBlock(it, n)) }
                "details", "summary" -> out.add(RawBlock(html = n.outerHtml()))
                else -> blockify(n.children, out, align, quote)
            }
        }
        flush()
    }

    private fun processList(list: HNode, out: MutableList<Block>, indent: Int) {
        val isOl = list.tag == "ol"
        val checkList = list.hasClass("check-list") || list.attrs["data-type"] == "taskList"
        for (child in list.children) {
            when (child.tag) {
                "li" -> {
                    val box = findByClass(child, "check-box")
                    val isCheck = checkList || child.attrs.containsKey("data-checked") || box != null
                    val checked = child.attrs["data-checked"] == "true" || box?.attrs?.get("data-checked") == "true" ||
                        box?.attrs?.get("aria-checked") == "true"
                    val toks = ArrayList<Tok>()
                    val nested = ArrayList<HNode>()
                    for (c in child.children) {
                        if (c.tag == "ul" || c.tag == "ol") nested.add(c) else collect(c, 0, null, toks, inPre = false)
                    }
                    val kind = if (isCheck) Kind.Check else if (isOl) Kind.Numbered else Kind.Bullet
                    emitLines(toks, out, kind, Align.Left, indent, checked, forceOne = true)
                    for (nl in nested) processList(nl, out, indent + 1)
                }
                "ul", "ol" -> processList(child, out, indent + 1)
                else -> {}
            }
        }
    }

    // ── inline level ──
    private fun fmtFor(tag: String): Int = when (tag) {
        "strong", "b" -> Fmt.BOLD
        "em", "i" -> Fmt.ITALIC
        "u", "ins" -> Fmt.UNDERLINE
        "s", "del", "strike" -> Fmt.STRIKE
        "mark" -> Fmt.MARK
        "code", "kbd", "samp" -> Fmt.CODE
        "sup" -> Fmt.SUP
        "sub" -> Fmt.SUB
        else -> 0
    }

    private fun collect(n: HNode, fmt: Int, link: String?, toks: MutableList<Tok>, inPre: Boolean) {
        if (n.isText) {
            toks.add(Tok.Text(n.text ?: "", fmt, link))
            return
        }
        val tag = n.tag ?: return
        if (tag in SKIP || n.hasClass("check-box") || n.hasClass("code-actions") || n.hasClass("li-collapse-toggle")) return
        when (tag) {
            "br" -> toks.add(Tok.Break)
            "img" -> toks.add(Tok.Img(imageBlock(n, null)))
            "figure" -> findImage(n)?.let { toks.add(Tok.Img(imageBlock(it, n))) }
            "p", "div" -> {
                if (toks.isNotEmpty() && toks.last() !is Tok.Break) toks.add(Tok.Break)
                for (c in n.children) collect(c, fmt, link, toks, inPre)
                if (toks.isNotEmpty() && toks.last() !is Tok.Break) toks.add(Tok.Break)
            }
            else -> {
                val nl = if (tag == "a" && !n.attrs["href"].isNullOrBlank()) n.attrs["href"] else link
                val nf = fmt or fmtFor(tag) or (if (tag == "a" && nl != null) Fmt.LINK else 0)
                for (c in n.children) collect(c, nf, nl, toks, inPre)
            }
        }
    }

    private fun emitLines(
        toks: List<Tok>, out: MutableList<Block>, kind: Kind, align: Align,
        indent: Int, checked: Boolean, forceOne: Boolean,
    ) {
        class Line { val sb = StringBuilder(); val marks = ArrayList<Mark>() }
        val lines = ArrayList<Line>()
        var cur = Line()
        var endedWithBreak = false
        var emittedAny = false
        fun finishLine() {
            // trim collapsible whitespace at both ends, then turn NBSP into plain spaces
            var s = cur.sb.toString()
            var lead = 0
            while (lead < s.length && s[lead] == ' ') lead++
            var tail = s.length
            while (tail > lead && s[tail - 1] == ' ') tail--
            val text = s.substring(lead, tail).replace('\u00A0', ' ')
            val marks = Marks.normalize(cur.marks.map { it.copy(start = it.start - lead, end = it.end - lead) }, text.length)
            lines.add(Line().also { l -> l.sb.append(text); l.marks.addAll(marks) })
        }
        fun emitLine(l: Line) {
            out.add(TextBlock(Ids.next(), kind, l.sb.toString(), l.marks.toList(), indent, checked && !emittedAny, align))
            emittedAny = true
        }
        fun flushLines() {
            if (lines.size > 1 && lines.last().sb.isEmpty() && endedWithBreak) lines.removeAt(lines.size - 1)
            for (l in lines) emitLine(l)
            lines.clear()
        }
        for (t in toks) {
            when (t) {
                is Tok.Text -> {
                    val collapsed = t.s.replace(Regex("[ \\t\\r\\n]+"), " ")
                    val decoded = Html.decode(collapsed)
                    if (decoded.isNotEmpty()) {
                        val start = cur.sb.length
                        cur.sb.append(decoded)
                        var b = t.fmt
                        for (f in Fmt.ALL) if (b and f != 0) cur.marks.add(Mark(start, start + decoded.length, f, if (f == Fmt.LINK) t.link else null))
                    }
                    endedWithBreak = false
                }
                Tok.Break -> {
                    finishLine()
                    cur = Line()
                    endedWithBreak = true
                }
                is Tok.Img -> {
                    if (cur.sb.isNotEmpty()) { finishLine(); cur = Line() }
                    flushLines()
                    out.add(t.block)
                    endedWithBreak = false
                }
            }
        }
        val hadImage = toks.any { it is Tok.Img }
        if (cur.sb.isNotEmpty() || lines.isEmpty() && !endedWithBreak && (forceOne && !hadImage)) {
            finishLine()
        } else if (cur.sb.isEmpty() && lines.isEmpty() && endedWithBreak && toks.isNotEmpty()) {
            finishLine()
        } else if (cur.sb.isEmpty() && endedWithBreak) {
            finishLine()
        } else if (forceOne && lines.isEmpty() && !hadImage) {
            finishLine()
        }
        flushLines()
    }

    // ── helpers ──
    private fun alignOf(n: HNode, fallback: Align): Align {
        val raw = (n.attrs["align"] ?: Regex("text-align\\s*:\\s*([a-z]+)", RegexOption.IGNORE_CASE)
            .find(n.attrs["style"] ?: "")?.groupValues?.get(1) ?: "").lowercase()
        return when (raw) {
            "center" -> Align.Center
            "right" -> Align.Right
            "justify" -> Align.Justify
            "left" -> Align.Left
            else -> fallback
        }
    }

    private fun findByClass(n: HNode, cls: String): HNode? {
        for (c in n.children) {
            if (c.hasClass(cls)) return c
            findByClass(c, cls)?.let { return it }
        }
        return null
    }

    private fun findImage(n: HNode): HNode? {
        for (c in n.children) {
            if (c.tag == "img") return c
            findImage(c)?.let { return it }
        }
        return null
    }

    private fun imageBlock(img: HNode, figure: HNode?): ImageBlock {
        val alt = img.attrs["alt"] ?: "image"
        val drawing = figure?.attrs?.get("data-media") == "drawing" || figure?.hasClass("drawing-figure") == true ||
            Regex("drawing|sketch", RegexOption.IGNORE_CASE).containsMatchIn(alt)
        fun px(s: String?): Int? = Regex("width\\s*:\\s*(\\d+)", RegexOption.IGNORE_CASE).find(s ?: "")?.groupValues?.get(1)?.toIntOrNull()
        val width = px(figure?.attrs?.get("style")) ?: px(img.attrs["style"]) ?: img.attrs["width"]?.toIntOrNull() ?: (if (drawing) 190 else 180)
        val badge = figure?.attrs?.get("data-media") == "badge"
        val href = figure?.attrs?.get("data-href").orEmpty()
        return ImageBlock(Ids.next(), img.attrs["src"] ?: "", alt, width.coerceIn(24, 900), drawing && !badge, badge, href)
    }

    private fun rawText(n: HNode, sb: StringBuilder) {
        if (n.isText) { sb.append(Html.decode(n.text ?: "").replace('\u00A0', ' ')); return }
        if (n.tag == "br") { sb.append('\n'); return }
        if (n.tag == "button" || n.hasClass("code-actions")) return
        for (c in n.children) rawText(c, sb)
    }

    private fun codeBlock(pre: HNode): TextBlock {
        val sb = StringBuilder()
        rawText(pre, sb)
        var text = sb.toString()
        if (text.startsWith("\n")) text = text.substring(1)
        text = text.trimEnd('\n')
        val codeEl = findTag(pre, "code")
        val cls = (codeEl?.attrs?.get("class") ?: pre.attrs["class"] ?: "")
        val lang = Regex("language-([A-Za-z0-9_+#-]+)").find(cls)?.groupValues?.get(1) ?: ""
        return TextBlock(Ids.next(), Kind.Code, text, emptyList(), 0, false, Align.Left, lang)
    }

    private fun findTag(n: HNode, tag: String): HNode? {
        for (c in n.children) {
            if (c.tag == tag) return c
            findTag(c, tag)?.let { return it }
        }
        return null
    }

    private fun tableBlock(table: HNode): TableBlock {
        val rows = ArrayList<List<String>>()
        var header = false
        fun walk(n: HNode) {
            for (c in n.children) {
                if (c.tag == "tr") {
                    val cells = c.children.filter { it.tag == "td" || it.tag == "th" }
                    if (rows.isEmpty() && cells.any { it.tag == "th" }) header = true
                    rows.add(cells.map { cell ->
                        val sb = StringBuilder()
                        rawText(cell, sb)
                        sb.toString().replace(Regex("\\s+"), " ").trim()
                    })
                } else if (c.tag != null) walk(c)
            }
        }
        walk(table)
        val width = rows.maxOfOrNull { it.size } ?: 1
        return TableBlock(Ids.next(), rows.map { r -> r + List(width - r.size) { "" } }, header)
    }
}
