package com.inkwell.notes.editor

/**
 * Block-level Markdown (plus the bits of HTML that READMEs use) -> editor blocks.
 * Handles headings, lists (nested, numbered, tasks), quotes, ``` fences, tables, dividers,
 * images, links, <div>/<details>/<summary>/<br> noise and shields.io badge lines.
 */
object MdImport {
    class Parsed(val blocks: List<Block>, /** Source line each block started at. */ val lines: List<Int>)

    private val FENCE = Regex("^\\s{0,3}(`{3,}|~{3,})\\s*([A-Za-z0-9_+#.-]*)\\s*$")
    private val HR = Regex("^\\s{0,3}([-*_])(\\s*\\1){2,}\\s*$")
    private val HEADING = Regex("^\\s{0,3}(#{1,6})\\s+(.*?)(?:\\s+#+)?\\s*$")
    private val LIST = Regex("^(\\s*)([-*+]|\\d{1,3}[.)])\\s+(.*)$")
    private val TASK = Regex("^\\[([ xX])\\]\\s+(.*)$")
    private val QUOTE = Regex("^\\s{0,3}>\\s?(.*)$")
    private val TABLE_SEP = Regex("^\\s*\\|?\\s*:?-+:?\\s*(\\|\\s*:?-+:?\\s*)*\\|?\\s*$")
    private val IMG_TOKEN = Regex("\\[?!\\[([^\\]]*)\\]\\(([^)\\s]*)[^)]*\\)(?:\\]\\(([^)\\s]*)[^)]*\\))?")
    private val HTML_IMG = Regex("<img\\b[^>]*>", RegexOption.IGNORE_CASE)
    private val ATTR = Regex("(\\w+)\\s*=\\s*\"([^\"]*)\"")
    private val CODE_OR_TAG = Regex("`[^`\\n]*`|<[^>]*>")
    private val BADGE_URL = Regex("shields\\.io|badgen\\.net|badge|travis-ci|codecov", RegexOption.IGNORE_CASE)
    private val RASTER = Regex("\\.(png|jpe?g|gif|webp|bmp)(\\?.*)?$", RegexOption.IGNORE_CASE)

    private fun decode(s: String) = s.replace("&nbsp;", " ").replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"").replace("&amp;", "&")

    /** <a href>text</a> -> [text](href); other tags dropped (tags inside `code` stay). */
    private fun inlineHtml(s: String): String {
        if (s.indexOf('<') < 0 && s.indexOf('&') < 0) return s
        var t = Regex("<a\\s+[^>]*href=\"([^\"]*)\"[^>]*>(.*?)</a>", RegexOption.IGNORE_CASE).replace(s) { "[${it.groupValues[2]}](${it.groupValues[1]})" }
        t = Regex("<br\\s*/?>", RegexOption.IGNORE_CASE).replace(t, " ")
        t = CODE_OR_TAG.replace(t) { if (it.value.startsWith("`")) it.value else "" }
        return decode(t)
    }

    /** Cell text: no formatting characters, links reduced to their label. */
    private fun plainInline(s: String): String {
        var t = inlineHtml(s)
        t = Regex("!?\\[([^\\]]*)\\]\\([^)]*\\)").replace(t) { it.groupValues[1] }
        t = t.replace("**", "").replace("~~", "").replace("==", "").replace("`", "")
        return t.trim()
    }

    private fun para(kind: Kind, raw: String, indent: Int = 0, checked: Boolean = false, html: Boolean = true): TextBlock {
        val text = if (html) inlineHtml(raw) else raw
        return Ops.inlineAll(TextBlock(kind = kind, text = text, indent = indent, checked = checked))
    }

    private fun splitRow(line: String): List<String> {
        var s = line.trim()
        if (s.startsWith("|")) s = s.substring(1)
        if (s.endsWith("|") && !s.endsWith("\\|")) s = s.dropLast(1)
        val cells = ArrayList<String>()
        val sb = StringBuilder()
        var i = 0
        while (i < s.length) {
            val ch = s[i]
            if (ch == '\\' && i + 1 < s.length && s[i + 1] == '|') { sb.append('|'); i += 2; continue }
            if (ch == '|') { cells.add(sb.toString()); sb.setLength(0) } else sb.append(ch)
            i++
        }
        cells.add(sb.toString())
        return cells.map { plainInline(it) }
    }

    private fun imageBlock(src: String, alt: String, width: Int): Block? =
        if (src.startsWith("data:image") || (src.startsWith("http") && RASTER.containsMatchIn(src))) ImageBlock(src = src, alt = alt.ifBlank { "image" }, width = width) else null

    /** [keepBlank]: every blank line becomes an empty paragraph (round trip of a note); otherwise blanks only separate paragraphs. */
    fun parse(src: String, keepBlank: Boolean, html: Boolean = true): Parsed {
        val lines = src.replace("\r\n", "\n").replace('\r', '\n').split('\n')
        val out = ArrayList<Block>()
        val at = ArrayList<Int>()
        var sawBlank = false
        fun emit(b: Block, line: Int) { out.add(b); at.add(line); sawBlank = false }
        fun emitPara(b: TextBlock, line: Int) {
            val last = out.lastOrNull()
            if (!keepBlank && sawBlank && last is TextBlock && last.kind == Kind.Paragraph && last.text.isNotEmpty() && b.kind == Kind.Paragraph) {
                out.add(TextBlock()); at.add(line)
            }
            emit(b, line)
        }
        var i = 0
        while (i < lines.size) {
            var line = lines[i]
            val trimmed = line.trim()

            // fenced code
            val f = FENCE.matchEntire(line)
            if (f != null) {
                val ch = f.groupValues[1][0]
                val len = f.groupValues[1].length
                var j = i + 1
                val body = ArrayList<String>()
                while (j < lines.size) {
                    val t = lines[j].trim()
                    if (t.length >= len && t.all { it == ch }) break
                    body.add(lines[j])
                    j++
                }
                emit(TextBlock(kind = Kind.Code, text = body.joinToString("\n"), lang = f.groupValues[2]), i)
                i = j + 1
                continue
            }

            if (trimmed.isEmpty()) {
                if (keepBlank) emit(TextBlock(), i) else sawBlank = true
                i++
                continue
            }

            if (html && trimmed.startsWith("<")) {
                if (trimmed.startsWith("<!--")) {
                    var j = i
                    while (j < lines.size && !lines[j].contains("-->")) j++
                    i = j + 1
                    continue
                }
                if (HTML_IMG.containsMatchIn(trimmed)) {
                    val rest = CODE_OR_TAG.replace(HTML_IMG.replace(trimmed, "")) { "" }.trim()
                    if (rest.isEmpty()) {
                        for (m in HTML_IMG.findAll(trimmed)) {
                            val a = ATTR.findAll(m.value).associate { it.groupValues[1].lowercase() to decode(it.groupValues[2]) }
                            val w = a["width"]?.filter { it.isDigit() }?.toIntOrNull()?.coerceIn(24, 400) ?: 260
                            val img = imageBlock(a["src"].orEmpty(), a["alt"].orEmpty(), w)
                            if (img != null) emit(img, i) else if (!a["alt"].isNullOrBlank()) emitPara(para(Kind.Paragraph, a["alt"]!!), i)
                        }
                        i++
                        continue
                    }
                }
                val stripped = inlineHtml(trimmed).trim()
                if (stripped.isEmpty()) {
                    if (Regex("^<br\\b", RegexOption.IGNORE_CASE).containsMatchIn(trimmed)) sawBlank = true
                    i++
                    continue
                }
                if (trimmed.contains("<summary", ignoreCase = true)) {
                    emitPara(para(Kind.Paragraph, stripped, html = false).let { tb -> tb.copy(marks = Marks.normalize(tb.marks + Mark(0, tb.text.length, Fmt.BOLD), tb.text.length)) }, i)
                    i++
                    continue
                }
                line = stripped
            }
            val t = line.trim()

            if (HR.matches(line)) { emit(DividerBlock(), i); i++; continue }

            val h = HEADING.matchEntire(line)
            if (h != null) {
                val kind = when (h.groupValues[1].length) { 1 -> Kind.H1; 2 -> Kind.H2; else -> Kind.H3 }
                emit(para(kind, h.groupValues[2], html = false), i)
                i++
                continue
            }

            // table
            if (line.contains('|') && i + 1 < lines.size && lines[i + 1].contains('|') && TABLE_SEP.matches(lines[i + 1])) {
                val head = splitRow(line)
                val cols = head.size
                val rows = ArrayList<List<String>>()
                rows.add(head)
                var j = i + 2
                while (j < lines.size && lines[j].isNotBlank() && lines[j].contains('|')) {
                    val r = splitRow(lines[j])
                    rows.add(List(cols) { r.getOrNull(it) ?: "" })
                    j++
                }
                val headBlank = head.all { it.isBlank() }
                emit(TableBlock(rows = if (headBlank) rows.drop(1) else rows, header = !headBlank).let { if (it.rows.isEmpty()) TextBlock() else it }, i)
                i = j
                continue
            }

            val q = QUOTE.matchEntire(line)
            if (q != null) {
                emit(para(Kind.Quote, q.groupValues[1].trimStart('>', ' '), html = false), i)
                i++
                continue
            }

            val li = LIST.matchEntire(line)
            if (li != null) {
                val lead = li.groupValues[1].replace("\t", "    ").length
                val indent = (lead / 2).coerceIn(0, 6)
                val numbered = li.groupValues[2][0].isDigit()
                var rest = li.groupValues[3]
                var kind = if (numbered) Kind.Numbered else Kind.Bullet
                var checked = false
                if (!numbered) {
                    val tk = TASK.matchEntire(rest)
                    if (tk != null) { kind = Kind.Check; checked = tk.groupValues[1] != " "; rest = tk.groupValues[2] }
                }
                emit(para(kind, rest.trim(), indent, checked, html = false), i)
                i++
                continue
            }

            // lines that are only images / badges
            if (IMG_TOKEN.containsMatchIn(t) && IMG_TOKEN.replace(t, "").isBlank()) {
                val tokens = IMG_TOKEN.findAll(t).toList()
                if (tokens.size == 1) {
                    val tk = tokens[0]
                    val img = imageBlock(tk.groupValues[2], tk.groupValues[1], 260)
                    if (img != null) { emit(img, i); i++; continue }
                }
                for (m in tokens) {
                    val alt = m.groupValues[1].trim()
                    val src = m.groupValues[2]
                    val link = m.groupValues[3]
                    if (src.startsWith("http") && BADGE_URL.containsMatchIn(src)) {
                        emit(ImageBlock(src = src, alt = alt.ifBlank { "badge" }, badge = true, href = link), i)
                    } else if (alt.isNotEmpty()) {
                        emitPara(para(Kind.Paragraph, if (link.isNotEmpty()) "[$alt]($link)" else alt, html = false), i)
                    }
                }
                i++
                continue
            }

            // inline images inside a sentence: keep the alt text
            val plainLine = Regex("!\\[([^\\]]*)\\]\\([^)]*\\)").replace(t) { it.groupValues[1] }
            emitPara(para(Kind.Paragraph, plainLine, html = html), i)
            i++
        }
        return Parsed(out, at)
    }
}
