package com.inkwell.notes.editor

/** All editing operations. Pure functions: Doc in, Doc out (easy to test, easy to undo). */
object Ops {
    private val MD_START = Regex("^(#{1,3}|[-*+]\\s\\[[ xX]?\\]|[-*+]|\\d{1,3}\\.|\\[[ xX]?\\]|>)\\s")

    fun load(html: String): Doc = Doc.of(HtmlImport.parse(html))
    fun save(doc: Doc): String = HtmlExport.toHtml(doc.blocks)

    private fun withBlock(doc: Doc, id: Long, nb: Block): List<Block> = doc.blocks.map { if (it.id == id) nb else it }

    fun setSelection(doc: Doc, id: Long, start: Int, end: Int): Doc {
        val len = doc.text(id)?.text?.length ?: 0
        val s = Sel(id, start.coerceIn(0, len), end.coerceIn(0, len))
        return if (s == doc.sel) doc else doc.copy(sel = s, pending = null)
    }

    // ── typing ──
    private data class Diff(val p: Int, val d: Int, val ins: String)

    private fun diff(old: String, new: String, caret: Int): Diff {
        var p = 0
        val maxP = minOf(old.length, new.length)
        while (p < maxP && old[p] == new[p]) p++
        var s = 0
        while (s < old.length - p && s < new.length - p && old[old.length - 1 - s] == new[new.length - 1 - s]) s++
        var d = old.length - p - s
        var ins = new.substring(p, new.length - s)
        // Repeated characters make the diff ambiguous. The caret tells us where the typing really happened.
        if (d == 0 && ins.isNotEmpty()) {
            val cp = caret - ins.length
            if (cp in 0..old.length && old.substring(0, cp) + new.substring(cp, caret) + old.substring(cp) == new) {
                p = cp
                ins = new.substring(cp, caret)
            }
        } else if (ins.isEmpty() && d > 0) {
            if (caret in 0..old.length - d && old.substring(0, caret) + old.substring(caret + d) == new) p = caret
        }
        return Diff(p, d, ins)
    }

    fun applyEdit(doc: Doc, id: Long, newText: String, caret: Int, markdown: Boolean = true): Doc {
        val i = doc.indexOf(id)
        if (i < 0) return doc
        val b = doc.blocks[i] as? TextBlock ?: return doc
        val c = caret.coerceIn(0, newText.length)
        if (newText == b.text) return setSelection(doc, id, c, c)
        if (b.kind == Kind.Code) return editCode(doc, b, newText, c)
        if (newText.indexOf('\n') >= 0) return multiLine(doc, b, newText, c, markdown)
        return simpleEdit(doc, b, newText, c, markdown)
    }

    private fun styleForInsert(doc: Doc, b: TextBlock, p: Int): Pair<Int, String?> {
        val old = b.marks
        if (doc.pending != null && doc.sel.id == b.id) {
            val bits = doc.pending
            val link = if (bits and Fmt.LINK != 0) (Marks.linkAt(old, p - 1) ?: Marks.linkAt(old, p)) else null
            return bits to link
        }
        if (b.text.isEmpty()) return 0 to null
        var f = Marks.fmtAt(old, if (p > 0) p - 1 else 0)
        var link: String? = null
        if (f and Fmt.LINK != 0) {
            val before = Marks.linkAt(old, p - 1)
            val inside = p > 0 && p < b.text.length && before != null && before == Marks.linkAt(old, p)
            if (inside) link = before else f = f and Fmt.LINK.inv()
        }
        return f to link
    }

    private fun simpleEdit(doc: Doc, b: TextBlock, newText: String, c: Int, markdown: Boolean): Doc {
        val (p, d, ins) = diff(b.text, newText, c)
        var marks = Marks.mapEdit(b.marks, p, d, ins.length)
        marks = if (ins.isNotEmpty()) {
            val (bits, link) = styleForInsert(doc, b, p)
            Marks.overrideRange(marks, p, p + ins.length, bits, link, newText.length)
        } else Marks.normalize(marks, newText.length)
        var nb = b.copy(text = newText, marks = marks)
        var sel = Sel(b.id, c, c)
        var pend: Int? = null
        if (markdown && ins == " " && b.kind == Kind.Paragraph) {
            val m = MD_START.find(newText)
            val marker = m?.groupValues?.get(1)
            if (marker != null && p == marker.length) {
                val kind = kindForMarker(marker)
                val rest = newText.substring(p + 1)
                nb = nb.copy(kind = kind, text = rest, checked = marker.any { it == 'x' || it == 'X' }, marks = Marks.slice(marks, p + 1, newText.length))
                sel = Sel(b.id, 0, 0)
            }
        } else if (markdown && b.kind != Kind.Code && d == 0 && ins.length == 1 && c == p + 1 && ins[0] in "*_~`=") {
            // Inline shortcuts: **bold**, *italic*, _italic_, ~~strike~~, ==highlight==, `code`
            inlineMarkdown(nb, c)?.let { (converted, caret) ->
                nb = converted
                sel = Sel(b.id, caret, caret)
                pend = 0 // text typed right after the shortcut is plain, like on the web
            }
        } else if (markdown && ins.length > 2 && b.kind != Kind.Code) {
            // Pasted (or suggestion-committed) text: convert Markdown that is already complete in this line.
            val (conv, removed) = mdLine(nb)
            if (conv != nb) {
                nb = conv
                val nc = if (c >= newText.length) conv.text.length else (c - removed).coerceIn(0, conv.text.length)
                sel = Sel(b.id, nc, nc)
            }
        }
        return Doc(withBlock(doc, b.id, nb), sel, pend)
    }

    private val INLINE_MD = listOf("**" to Fmt.BOLD, "~~" to Fmt.STRIKE, "==" to Fmt.MARK, "*" to Fmt.ITALIC, "_" to Fmt.ITALIC, "`" to Fmt.CODE)

    /** The closing marker was just typed, ending at [c]. Returns the block with markers removed + format applied. */
    private fun inlineMarkdown(b: TextBlock, c: Int): Pair<TextBlock, Int>? {
        val t = b.text
        for ((delim, fmt) in INLINE_MD) {
            val n = delim.length
            if (c < n * 2 + 1 || t.substring(c - n, c) != delim) continue
            val open = t.lastIndexOf(delim, c - n - 1)
            if (open < 0) continue
            val content = t.substring(open + n, c - n)
            if (content.isEmpty() || content.first().isWhitespace() || content.last().isWhitespace()) continue
            if (n == 1) {
                val ch = delim[0]
                if (content.indexOf(ch) >= 0) continue
                if (ch == '*' && ((open > 0 && t[open - 1] == '*') || (c - 2 >= 0 && t[c - 2] == '*'))) continue
                if (ch == '_' && open > 0 && t[open - 1].isLetterOrDigit()) continue
            } else if (content.startsWith(delim[0])) continue
            var marks = Marks.mapEdit(b.marks, c - n, n, 0)
            marks = Marks.mapEdit(marks, open, n, 0)
            val newText = t.substring(0, open) + content + t.substring(c)
            val end = open + content.length
            marks = Marks.setFmt(marks, open, end, fmt, true, null, newText.length)
            return b.copy(text = newText, marks = marks) to end
        }
        return null
    }

    // ── Markdown in pasted text ──
    private fun kindForMarker(marker: String): Kind = when {
        marker.startsWith("#") -> when (marker.length) { 1 -> Kind.H1; 2 -> Kind.H2; else -> Kind.H3 }
        marker == ">" -> Kind.Quote
        marker.contains('[') -> Kind.Check
        marker[0].isDigit() -> Kind.Numbered
        else -> Kind.Bullet
    }

    private val INLINE_RE = listOf(
        Triple(Regex("`[^`\\n]+`"), 1, Fmt.CODE),
        Triple(Regex("\\*\\*(?=\\S)[^\\n]+?(?<=\\S)\\*\\*"), 2, Fmt.BOLD),
        Triple(Regex("~~(?=\\S)[^\\n]+?(?<=\\S)~~"), 2, Fmt.STRIKE),
        Triple(Regex("==(?=\\S)[^\\n]+?(?<=\\S)=="), 2, Fmt.MARK),
        Triple(Regex("(?<![*\\w])\\*(?=[^\\s*])[^*\\n]+?(?<=[^\\s*])\\*(?!\\*)"), 1, Fmt.ITALIC),
        Triple(Regex("(?<![A-Za-z0-9_])_(?=\\S)[^_\\n]+?(?<=\\S)_(?![A-Za-z0-9_])"), 1, Fmt.ITALIC),
    )

    private val DIVIDER_RE = Regex("(-{3,}|\\*{3,}|_{3,})")

    private val LINK_RE = Regex("\\[([^\\[\\]\\n]+)\\]\\(([^)\\s]+)(?:\\s+\"[^\"]*\")?\\)")
    private val CODE_SPAN = Regex("`[^`\\n]+`")

    /** [label](url) -> label with a link mark (not inside `code`). */
    private fun linksAll(b: TextBlock): TextBlock {
        var cur = b
        while (true) {
            val t = cur.text
            if (t.indexOf("](") < 0) break
            val code = CODE_SPAN.findAll(t).map { it.range }.toList()
            val m = LINK_RE.findAll(t).firstOrNull { r -> code.none { it.first <= r.range.last && it.last >= r.range.first } } ?: break
            val open = m.range.first
            val close = m.range.last + 1
            val label = m.groupValues[1]
            val url = m.groupValues[2]
            val tailAt = open + 1 + label.length
            var marks = Marks.mapEdit(cur.marks, tailAt, close - tailAt, 0)
            marks = Marks.mapEdit(marks, open, 1, 0)
            val newText = t.substring(0, open) + label + t.substring(close)
            marks = Marks.setFmt(marks, open, open + label.length, Fmt.LINK, true, url, newText.length)
            cur = cur.copy(text = newText, marks = marks)
        }
        return cur
    }

    /** Converts every complete inline marker pair in the block (markers inside `code` are left alone). */
    internal fun inlineAll(b: TextBlock): TextBlock {
        var cur = linksAll(b)
        for ((re, n, fmt) in INLINE_RE) {
            while (true) {
                val t = cur.text
                val code = cur.marks.filter { it.fmt and Fmt.CODE != 0 }
                val m = re.findAll(t).firstOrNull { r -> code.none { it.start < r.range.last + 1 && it.end > r.range.first } } ?: break
                val open = m.range.first
                val close = m.range.last + 1
                var marks = Marks.mapEdit(cur.marks, close - n, n, 0)
                marks = Marks.mapEdit(marks, open, n, 0)
                val newText = t.substring(0, open) + t.substring(open + n, close - n) + t.substring(close)
                marks = Marks.setFmt(marks, open, close - 2 * n, fmt, true, null, newText.length)
                cur = cur.copy(text = newText, marks = marks)
            }
        }
        return cur
    }

    /** One whole line of Markdown: block marker at the start (# - 1. > [ ]) plus inline markers. Returns block + chars removed from the start. */
    private fun mdLine(b: TextBlock): Pair<TextBlock, Int> {
        if (b.kind == Kind.Code) return b to 0
        var nb = b
        var removed = 0
        val lead = b.text.takeWhile { it == ' ' }.length
        val m = if (lead <= 12) MD_START.find(b.text.substring(lead)) else null
        if (m != null) {
            val marker = m.groupValues[1]
            val cut = lead + m.value.length
            val kind = kindForMarker(marker)
            nb = b.copy(
                kind = kind,
                indent = if (kind.isList) (lead / 2).coerceIn(0, 6) else 0,
                checked = marker.contains('[') && marker.any { it == 'x' || it == 'X' },
                text = b.text.substring(cut),
                marks = Marks.slice(b.marks, cut, b.text.length),
            )
            removed = cut
        }
        return inlineAll(nb) to removed
    }

    private fun convertBlockMd(doc: Doc, id: Long): Doc {
        val b = doc.text(id) ?: return doc
        val (nb, removed) = mdLine(b)
        if (nb == b) return doc
        var sel = doc.sel
        if (sel.id == id) {
            fun map(x: Int) = if (x >= b.text.length) nb.text.length else (x - removed).coerceIn(0, nb.text.length)
            sel = Sel(id, map(sel.start), map(sel.end))
        }
        return Doc(withBlock(doc, id, nb), sel, null)
    }

    private fun dividerLines(doc: Doc, ids: List<Long>): Doc {
        var blocks = doc.blocks
        for (id in ids) {
            val t = blocks.firstOrNull { it.id == id } as? TextBlock ?: continue
            if (id != doc.sel.id && t.kind == Kind.Paragraph && DIVIDER_RE.matches(t.text.trim())) {
                blocks = blocks.map { if (it.id == id) DividerBlock() else it }
            }
        }
        return if (blocks === doc.blocks) doc else doc.copy(blocks = blocks)
    }

    private fun multiLine(doc: Doc, b: TextBlock, newText: String, c: Int, markdown: Boolean): Doc {
        val (p, d, ins) = diff(b.text, newText, c)
        if (markdown && ins.length > 2 && ins.isNotBlank()) return pasteMarkdown(doc, b, p, d, ins)
        val parts = ins.split('\n')
        val first = b.text.substring(0, p) + parts[0] + b.text.substring(p + d)
        var cur = applyEdit(doc, b.id, first, p + parts[0].length, markdown)
        var curId = b.id
        val ids = arrayListOf(b.id)
        for (j in 1 until parts.size) {
            cur = split(cur, curId, cur.sel.end, markdown)
            curId = cur.sel.id
            ids.add(curId)
            if (parts[j].isNotEmpty()) {
                val t = cur.text(curId) ?: break
                cur = applyEdit(cur, curId, parts[j] + t.text, parts[j].length, markdown)
            }
        }
        if (markdown) {
            for (id in ids) cur = convertBlockMd(cur, id)
            cur = dividerLines(cur, ids)
        }
        return cur
    }

    /** Pasted multi-line text with Markdown on: parsed as a whole document (tables, fences, lists, links ...). */
    private fun pasteMarkdown(doc: Doc, b: TextBlock, p: Int, d: Int, ins: String): Doc {
        val parsed = MdImport.parse(ins, keepBlank = false).blocks
        if (parsed.isEmpty()) return doc
        val left = b.text.substring(0, p)
        val right = b.text.substring(p + d)
        val head = if (left.isNotEmpty()) b.copy(text = left, marks = Marks.slice(b.marks, 0, p)) else null
        val tail = if (right.isNotEmpty()) TextBlock(kind = Kind.Paragraph, text = right, marks = Marks.slice(b.marks, p + d, b.text.length)) else null
        val blocks = ArrayList<Block>()
        val i = doc.indexOf(b.id)
        blocks.addAll(doc.blocks.subList(0, i))
        head?.let { blocks.add(it) }
        blocks.addAll(parsed)
        val lastParsed = parsed.last()
        val sel: Sel
        if (lastParsed is TextBlock) {
            sel = Sel(lastParsed.id, lastParsed.text.length, lastParsed.text.length)
            tail?.let { blocks.add(it) }
        } else {
            val target = tail ?: TextBlock()
            blocks.add(target)
            sel = Sel(target.id, 0, 0)
        }
        blocks.addAll(doc.blocks.subList(i + 1, doc.blocks.size))
        return Doc(blocks, sel, null)
    }

    private fun editCode(doc: Doc, b: TextBlock, newText: String, c: Int): Doc {
        if (newText.endsWith("\n\n") && c == newText.length && newText.length > b.text.length) {
            val trimmed = b.copy(text = newText.dropLast(2))
            val para = TextBlock()
            val i = doc.indexOf(b.id)
            val blocks = doc.blocks.toMutableList()
            blocks[i] = trimmed
            blocks.add(i + 1, para)
            return Doc(blocks, Sel(para.id, 0, 0), null)
        }
        return Doc(withBlock(doc, b.id, b.copy(text = newText, marks = emptyList())), Sel(b.id, c, c), null)
    }

    // ── Enter ──
    /** [markdown] off: a line that only says ``` or --- stays ordinary text (no code block / divider). */
    fun split(doc: Doc, id: Long, at: Int, markdown: Boolean = true): Doc {
        val i = doc.indexOf(id)
        if (i < 0) return doc
        val b = doc.blocks[i] as? TextBlock ?: return doc
        val blocks = doc.blocks.toMutableList()

        if (markdown && b.kind == Kind.Paragraph) {
            val t = b.text.trim()
            if (Regex("^`{3}[A-Za-z0-9_+#-]*$").matches(t)) {
                blocks[i] = b.copy(kind = Kind.Code, text = "", marks = emptyList(), lang = t.removePrefix("```"))
                return Doc(blocks, Sel(b.id, 0, 0), null)
            }
            if (t == "---" || t == "***" || t == "___") {
                val para = TextBlock()
                blocks[i] = DividerBlock()
                blocks.add(i + 1, para)
                return Doc(blocks, Sel(para.id, 0, 0), null)
            }
        }
        if (b.text.isEmpty() && (b.kind.isList || b.kind == Kind.Quote)) {
            blocks[i] = if (b.indent > 0 && b.kind.isList) b.copy(indent = b.indent - 1) else b.copy(kind = Kind.Paragraph, checked = false, indent = 0)
            return Doc(blocks, Sel(b.id, 0, 0), null)
        }
        val a = at.coerceIn(0, b.text.length)
        if (a == 0 && b.text.isNotEmpty()) {
            val above = TextBlock(Ids.next(), if (b.kind.isList) b.kind else Kind.Paragraph, "", emptyList(), b.indent, false, b.align)
            blocks.add(i, above)
            return Doc(blocks, Sel(b.id, 0, 0), null)
        }
        val left = b.copy(text = b.text.substring(0, a), marks = Marks.slice(b.marks, 0, a))
        val rightKind = if (b.kind.isHeading) Kind.Paragraph else b.kind
        val right = TextBlock(
            Ids.next(), rightKind, b.text.substring(a), Marks.slice(b.marks, a, b.text.length),
            b.indent, false, b.align,
        )
        blocks[i] = left
        blocks.add(i + 1, right)
        return Doc(blocks, Sel(right.id, 0, 0), null)
    }

    // ── Backspace at the very start of a block ──
    fun backspaceAtStart(doc: Doc, id: Long): Doc {
        val i = doc.indexOf(id)
        if (i < 0) return doc
        val b = doc.blocks[i] as? TextBlock ?: return doc
        val blocks = doc.blocks.toMutableList()
        if (b.kind != Kind.Paragraph) {
            blocks[i] = if (b.kind.isList && b.indent > 0) b.copy(indent = b.indent - 1) else b.copy(kind = Kind.Paragraph, checked = false, indent = 0)
            return Doc(blocks, Sel(b.id, 0, 0), null)
        }
        if (i == 0) return doc.copy(sel = Sel(b.id, 0, 0), pending = null)
        val prev = blocks[i - 1]
        if (prev is TextBlock) {
            val joinAt = prev.text.length
            blocks[i - 1] = prev.copy(
                text = prev.text + b.text,
                marks = Marks.normalize(prev.marks + Marks.shift(if (prev.kind == Kind.Code) emptyList() else b.marks, joinAt), prev.text.length + b.text.length),
            )
            blocks.removeAt(i)
            return Doc(blocks, Sel(prev.id, joinAt, joinAt), null)
        }
        blocks.removeAt(i - 1)
        return Doc(blocks, Sel(b.id, 0, 0), null)
    }

    // ── block formatting ──
    fun toggleKind(doc: Doc, kind: Kind): Doc {
        val b = doc.current ?: return doc
        val target = if (b.kind == kind) Kind.Paragraph else kind
        var nb = b.copy(kind = target)
        nb = if (target.isList) nb.copy(checked = if (target == Kind.Check) b.checked else false)
        else nb.copy(indent = 0, checked = false)
        if (target == Kind.Code) nb = nb.copy(marks = emptyList())
        return doc.copy(blocks = withBlock(doc, b.id, nb), pending = null)
    }

    fun setAlign(doc: Doc, align: Align): Doc {
        val b = doc.current ?: return doc
        if (b.kind.isList || b.kind == Kind.Code) return doc
        return doc.copy(blocks = withBlock(doc, b.id, b.copy(align = if (b.align == align) Align.Left else align)))
    }

    fun indent(doc: Doc, delta: Int): Doc {
        val b = doc.current ?: return doc
        if (!b.kind.isList) return doc
        val i = doc.indexOf(b.id)
        val prevIndent = (doc.blocks.getOrNull(i - 1) as? TextBlock)?.takeIf { it.kind.isList }?.indent ?: -1
        val n = (b.indent + delta).coerceIn(0, minOf(5, prevIndent + 1).coerceAtLeast(0))
        return if (n == b.indent) doc else doc.copy(blocks = withBlock(doc, b.id, b.copy(indent = n)))
    }

    fun toggleCheck(doc: Doc, id: Long): Doc {
        val b = doc.text(id) ?: return doc
        if (b.kind != Kind.Check) return doc
        return doc.copy(blocks = withBlock(doc, id, b.copy(checked = !b.checked)))
    }

    // ── inline formatting ──
    /** Format bits that are on at the caret / across the selection (for toolbar highlighting). */
    fun activeFmt(doc: Doc): Int {
        val b = doc.current ?: return 0
        val s = doc.sel
        if (!s.collapsed) {
            var bits = 0
            for (f in Fmt.ALL) if (Marks.coversAll(b.marks, s.lo, s.hi, f)) bits = bits or f
            return bits
        }
        doc.pending?.let { return it }
        if (b.text.isEmpty() || s.lo == 0) return 0
        return Marks.fmtAt(b.marks, s.lo - 1) and Fmt.LINK.inv()
    }

    fun toggleFmt(doc: Doc, bit: Int): Doc {
        val b = doc.current ?: return doc
        if (b.kind == Kind.Code) return doc
        val s = doc.sel
        val exclusive = when (bit) { Fmt.SUP -> Fmt.SUB; Fmt.SUB -> Fmt.SUP; else -> 0 }
        if (s.collapsed) {
            var cur = activeFmt(doc) xor bit
            if (exclusive != 0 && cur and bit != 0) cur = cur and exclusive.inv()
            return doc.copy(pending = cur)
        }
        val on = !Marks.coversAll(b.marks, s.lo, s.hi, bit)
        var marks = Marks.setFmt(b.marks, s.lo, s.hi, bit, on, null, b.text.length)
        if (on && exclusive != 0) marks = Marks.setFmt(marks, s.lo, s.hi, exclusive, false, null, b.text.length)
        return doc.copy(blocks = withBlock(doc, b.id, b.copy(marks = marks)))
    }

    fun linkAtSelection(doc: Doc): String? {
        val b = doc.current ?: return null
        val s = doc.sel
        return Marks.linkAt(b.marks, if (s.collapsed) maxOf(0, s.lo - 1) else s.lo)
    }

    /** Sets, changes or (blank url) removes a link on the selection; with a collapsed caret it inserts the url as link text. */
    fun setLink(doc: Doc, url: String): Doc {
        val b = doc.current ?: return doc
        if (b.kind == Kind.Code) return doc
        val s = doc.sel
        val clean = url.trim()
        if (s.collapsed) {
            val existing = b.marks.firstOrNull { it.fmt == Fmt.LINK && s.lo > it.start && s.lo <= it.end }
            if (existing != null) {
                val marks = Marks.setFmt(b.marks, existing.start, existing.end, Fmt.LINK, clean.isNotEmpty(), clean, b.text.length)
                return doc.copy(blocks = withBlock(doc, b.id, b.copy(marks = marks)))
            }
            if (clean.isEmpty()) return doc
            val text = b.text.substring(0, s.lo) + clean + b.text.substring(s.lo)
            val marks = Marks.mapEdit(b.marks, s.lo, 0, clean.length)
            val withLink = Marks.setFmt(marks, s.lo, s.lo + clean.length, Fmt.LINK, true, clean, text.length)
            val nb = b.copy(text = text, marks = withLink)
            return Doc(withBlock(doc, b.id, nb), Sel(b.id, s.lo + clean.length, s.lo + clean.length), null)
        }
        var from = s.lo
        var to = s.hi
        if (clean.isEmpty()) {
            // Removing a link removes the whole link, not just the selected part of it.
            for (m in b.marks) if (m.fmt == Fmt.LINK && m.start < s.hi && m.end > s.lo) { from = minOf(from, m.start); to = maxOf(to, m.end) }
        }
        val marks = Marks.setFmt(b.marks, from, to, Fmt.LINK, clean.isNotEmpty(), clean.ifEmpty { null }, b.text.length)
        return doc.copy(blocks = withBlock(doc, b.id, b.copy(marks = marks)))
    }

    fun clearFormat(doc: Doc): Doc {
        val b = doc.current ?: return doc
        val s = doc.sel
        val (from, to) = if (s.collapsed) 0 to b.text.length else s.lo to s.hi
        var marks = b.marks
        for (f in Fmt.ALL) marks = Marks.subtract(marks, from, to, f)
        return doc.copy(blocks = withBlock(doc, b.id, b.copy(marks = Marks.normalize(marks, b.text.length))), pending = 0)
    }

    /** Replaces the selection with [text] (date/time, pasted snippets ...). */
    fun insertText(doc: Doc, text: String, markdown: Boolean = false): Doc {
        val b = doc.current ?: return doc
        val s = doc.sel
        val nt = b.text.substring(0, s.lo) + text + b.text.substring(s.hi)
        return applyEdit(doc, b.id, nt, s.lo + text.length, markdown)
    }

    // ── blocks ──
    /** Inserts [blk] after the current block (or in place of an empty paragraph) and puts the caret in a paragraph below it. */
    fun insertBlock(doc: Doc, blk: Block): Doc {
        val i = doc.indexOf(doc.sel.id)
        val cur = doc.blocks.getOrNull(i)
        val blocks = doc.blocks.toMutableList()
        val at = if (cur is TextBlock && cur.text.isEmpty() && cur.kind == Kind.Paragraph) { blocks[i] = blk; i } else { blocks.add(i + 1, blk); i + 1 }
        val next = blocks.getOrNull(at + 1)
        val target: TextBlock = if (next is TextBlock) next else TextBlock().also { blocks.add(at + 1, it) }
        return Doc(blocks, Sel(target.id, 0, 0), null)
    }

    fun deleteBlock(doc: Doc, id: Long): Doc {
        val i = doc.indexOf(id)
        if (i < 0) return doc
        val blocks = doc.blocks.toMutableList()
        blocks.removeAt(i)
        if (blocks.none { it is TextBlock }) blocks.add(TextBlock())
        val near = blocks.getOrNull(minOf(i, blocks.size - 1)).let { if (it is TextBlock) it else blocks.last { b -> b is TextBlock } }
        val len = (near as TextBlock).text.length
        return Doc(blocks, Sel(near.id, len, len), null)
    }

    fun replaceBlock(doc: Doc, id: Long, nb: Block): Doc = doc.copy(blocks = withBlock(doc, id, nb))

    // ── tables ──
    /** A fresh table: a header row ("Column 1", "Column 2" ...) and empty body rows. */
    fun newTable(rows: Int, cols: Int): TableBlock {
        val r = rows.coerceIn(1, 30)
        val c = cols.coerceIn(1, 10)
        return TableBlock(rows = List(r) { ri -> List(c) { ci -> if (ri == 0) "Column ${ci + 1}" else "" } })
    }

    /**
     * Inserts a new table below the caret. Markdown on: a real table block you can edit cell by cell.
     * Markdown off: the same table written as plain Markdown text lines (the note is shown as text then).
     */
    fun insertTable(doc: Doc, rows: Int, cols: Int, markdown: Boolean): Doc {
        val t = newTable(rows, cols)
        return if (markdown) insertBlock(doc, t) else insertLines(doc, tableToMarkdown(t).split('\n'))
    }

    private fun insertLines(doc: Doc, lines: List<String>): Doc {
        val i = doc.indexOf(doc.sel.id)
        val cur = doc.blocks.getOrNull(i)
        val blocks = doc.blocks.toMutableList()
        val add = lines.map { TextBlock(text = it) }
        val at: Int
        if (cur is TextBlock && cur.text.isEmpty() && cur.kind == Kind.Paragraph) {
            blocks.removeAt(i)
            blocks.addAll(i, add)
            at = i
        } else {
            blocks.addAll(i + 1, add)
            at = i + 1
        }
        val after = at + add.size
        val next = blocks.getOrNull(after)
        val target: TextBlock = if (next is TextBlock) next else TextBlock().also { blocks.add(after, it) }
        return Doc(blocks, Sel(target.id, 0, 0), null)
    }

    fun tableEdit(doc: Doc, id: Long, f: (TableBlock) -> TableBlock): Doc {
        val t = doc.blocks.firstOrNull { it.id == id } as? TableBlock ?: return doc
        return doc.copy(blocks = withBlock(doc, id, f(t)))
    }

    fun tableSetCell(t: TableBlock, r: Int, c: Int, value: String): TableBlock =
        t.copy(rows = t.rows.mapIndexed { ri, row -> if (ri != r) row else row.mapIndexed { ci, s -> if (ci == c) value else s } })

    fun tableCols(t: TableBlock): Int = t.rows.maxOfOrNull { it.size }?.coerceAtLeast(1) ?: 1

    /** New empty row below row [after]. */
    fun tableAddRow(t: TableBlock, after: Int): TableBlock {
        val rows = t.rows.toMutableList()
        rows.add((after + 1).coerceIn(0, rows.size), List(tableCols(t)) { "" })
        return t.copy(rows = rows)
    }

    /** New empty column right of column [after]. */
    fun tableAddCol(t: TableBlock, after: Int): TableBlock {
        val cols = tableCols(t)
        return t.copy(rows = t.rows.map { row ->
            val full = row + List((cols - row.size).coerceAtLeast(0)) { "" }
            full.toMutableList().also { it.add((after + 1).coerceIn(0, it.size), "") }
        })
    }

    /** Removes row [r] (the last remaining row is kept). */
    fun tableDeleteRow(t: TableBlock, r: Int): TableBlock =
        if (t.rows.size <= 1 || r !in t.rows.indices) t else t.copy(rows = t.rows.filterIndexed { i, _ -> i != r })

    /** Removes column [c] (the last remaining column is kept). */
    fun tableDeleteCol(t: TableBlock, c: Int): TableBlock =
        if (tableCols(t) <= 1) t else t.copy(rows = t.rows.map { row -> row.filterIndexed { i, _ -> i != c } })

    // ── read-only helpers ──
    /** Number shown for each numbered list item. */
    // ── whole-document operations (used by "select all" and the MD switch) ──

    private fun sameContent(a: Block, b: Block): Boolean = when {
        a is TextBlock && b is TextBlock -> a.copy(id = 0) == b.copy(id = 0)
        a is DividerBlock && b is DividerBlock -> true
        a is ImageBlock && b is ImageBlock -> a.copy(id = 0) == b.copy(id = 0)
        a is TableBlock && b is TableBlock -> a.copy(id = 0) == b.copy(id = 0)
        a is RawBlock && b is RawBlock -> a.copy(id = 0) == b.copy(id = 0)
        else -> false
    }

    /**
     * Converts Markdown that is already written in the note into real blocks: headings, lists, checkboxes, quotes,
     * code fences, tables, dividers, links, images and inline formatting. [html] also cleans README HTML (<div>, <br> ...).
     */
    fun markdownAll(doc: Doc, html: Boolean = true): Doc {
        val out = ArrayList<Block>()
        val run = ArrayList<TextBlock>()
        var newSel: Sel? = null
        fun flush() {
            if (run.isEmpty()) return
            val parsed = MdImport.parse(run.joinToString("\n") { it.text }, keepBlank = true, html = html)
            val k = run.indexOfFirst { it.id == doc.sel.id }
            if (k >= 0) {
                var pick = -1
                for (j in parsed.lines.indices) if (parsed.lines[j] <= k) pick = j
                val t = parsed.blocks.getOrNull(pick) as? TextBlock
                if (t != null) newSel = Sel(t.id, t.text.length, t.text.length)
            }
            out.addAll(parsed.blocks)
            run.clear()
        }
        for (b in doc.blocks) {
            if (b is TextBlock && b.kind == Kind.Paragraph && b.marks.isEmpty() && b.align == Align.Left) {
                run.add(b)
            } else {
                flush()
                out.add(if (b is TextBlock && b.kind == Kind.Paragraph) mdLine(b).first else b)
            }
        }
        flush()
        if (out.size == doc.blocks.size && out.indices.all { sameContent(out[it], doc.blocks[it]) }) return doc
        if (out.isEmpty() || out.last() !is TextBlock) out.add(TextBlock())
        val sel = newSel ?: if (out.any { it.id == doc.sel.id }) doc.sel else Sel(out.first { it is TextBlock }.id, 0, 0)
        return Doc(out, sel, null)
    }

    private fun editable(doc: Doc) = doc.blocks.filterIsInstance<TextBlock>().filter { it.kind != Kind.Code }

    fun toggleFmtAll(doc: Doc, bit: Int): Doc {
        val targets = editable(doc).filter { it.text.isNotEmpty() }
        if (targets.isEmpty()) return doc
        val on = !targets.all { Marks.coversAll(it.marks, 0, it.text.length, bit) }
        val exclusive = when (bit) { Fmt.SUP -> Fmt.SUB; Fmt.SUB -> Fmt.SUP; else -> 0 }
        val changed = targets.associate { b ->
            val len = b.text.length
            var marks = Marks.setFmt(b.marks, 0, len, bit, on, null, len)
            if (on && exclusive != 0) marks = Marks.setFmt(marks, 0, len, exclusive, false, null, len)
            b.id to b.copy(marks = marks)
        }
        return doc.copy(blocks = doc.blocks.map { changed[it.id] ?: it }, pending = null)
    }

    fun toggleKindAll(doc: Doc, kind: Kind): Doc {
        if (kind == Kind.Code) return doc
        val targets = editable(doc)
        if (targets.isEmpty()) return doc
        val target = if (targets.all { it.kind == kind }) Kind.Paragraph else kind
        val changed = targets.associate { b ->
            var nb = b.copy(kind = target)
            nb = if (target.isList) nb.copy(checked = if (target == Kind.Check) b.checked else false) else nb.copy(indent = 0, checked = false)
            b.id to nb
        }
        return doc.copy(blocks = doc.blocks.map { changed[it.id] ?: it }, pending = null)
    }

    fun setAlignAll(doc: Doc, align: Align): Doc {
        val targets = editable(doc).filter { !it.kind.isList }
        if (targets.isEmpty()) return doc
        val to = if (targets.all { it.align == align }) Align.Left else align
        val changed = targets.associate { it.id to it.copy(align = to) }
        return doc.copy(blocks = doc.blocks.map { changed[it.id] ?: it })
    }

    fun clearFormatAll(doc: Doc): Doc {
        val changed = editable(doc).associate { it.id to it.copy(marks = emptyList()) }
        return doc.copy(blocks = doc.blocks.map { changed[it.id] ?: it }, pending = 0)
    }

    /**
     * The whole note as text for Copy / Cut after "select all". Nothing is dropped: headings, lists, checkboxes,
     * quotes, code, dividers, tables, images and inline formatting are written as Markdown, and text that is
     * already literal Markdown (Markdown mode off) is copied exactly as typed.
     */
    fun copyText(doc: Doc): String {
        val numbers = numbering(doc.blocks)
        return doc.blocks.map { copyLine(it, numbers) }.joinToString("\n").trimEnd('\n', ' ')
    }

    private fun copyLine(b: Block, numbers: Map<Long, Int>): String = when (b) {
        is TextBlock -> blockSource(b, numbers)
        is DividerBlock -> "---"
        is ImageBlock -> if (b.badge) badgeSource(b) else if (b.src.startsWith("data:")) "![${b.alt}](image)" else "![${b.alt}](${b.src})"
        is TableBlock -> tableToMarkdown(b)
        is RawBlock -> b.html.replace(Regex("<[^>]*>"), " ").replace(Regex("[ \\t]+"), " ").trim()
    }

    // ── selection across several blocks (drag from one line into another) ──

    /** From (startId, startOff) to (endId, endOff), in document order. Offsets are positions inside the blocks' text. */
    data class BlockRange(val startId: Long, val startOff: Int, val endId: Long, val endOff: Int)

    /** Orders two points (anchor, focus) so that the range runs from the earlier to the later one; null if a block is gone. */
    fun normalizeRange(doc: Doc, aId: Long, aOff: Int, bId: Long, bOff: Int): BlockRange? {
        val ai = doc.indexOf(aId)
        val bi = doc.indexOf(bId)
        if (ai < 0 || bi < 0) return null
        return if (ai < bi || (ai == bi && aOff <= bOff)) BlockRange(aId, aOff, bId, bOff) else BlockRange(bId, bOff, aId, aOff)
    }

    /** Which part of block [id]'s text the range covers (from, to), or null when the block is outside the range. */
    fun rangeSpan(doc: Doc, r: BlockRange, id: Long): Pair<Int, Int>? {
        val si = doc.indexOf(r.startId)
        val ei = doc.indexOf(r.endId)
        val i = doc.indexOf(id)
        if (si < 0 || ei < 0 || i < si || i > ei) return null
        val len = (doc.blocks[i] as? TextBlock)?.text?.length ?: 0
        val from = if (i == si) r.startOff.coerceIn(0, len) else 0
        val to = if (i == ei) r.endOff.coerceIn(0, len) else len
        return from to maxOf(from, to)
    }

    /** True for blocks strictly between the ends of the range (images, tables ... in the middle). */
    fun inRangeMiddle(doc: Doc, r: BlockRange, id: Long): Boolean {
        val si = doc.indexOf(r.startId)
        val ei = doc.indexOf(r.endId)
        val i = doc.indexOf(id)
        return si >= 0 && ei >= 0 && i > si && i < ei
    }

    /** The selected text for Copy / Cut: the part of the first block, the whole blocks between, the part of the last block. */
    fun rangeText(doc: Doc, r: BlockRange): String {
        val si = doc.indexOf(r.startId)
        val ei = doc.indexOf(r.endId)
        if (si < 0 || ei < 0 || si > ei) return ""
        val numbers = numbering(doc.blocks)
        val out = ArrayList<String>()
        for (i in si..ei) {
            val b = doc.blocks[i]
            if (b is TextBlock) {
                val from = if (i == si) r.startOff.coerceIn(0, b.text.length) else 0
                val to = if (i == ei) r.endOff.coerceIn(0, b.text.length) else b.text.length
                val whole = from == 0 && to >= b.text.length
                // A fully selected line keeps its Markdown (# - 1. ...); a partly selected one is just the picked words.
                out.add(if (whole && si != ei) blockSource(b, numbers) else b.text.substring(from, maxOf(from, to)))
            } else {
                out.add(copyLine(b, numbers))
            }
        }
        return out.joinToString("\n")
    }

    /**
     * Removes the selected text. The part of the first block before the range and the part of the last block after it
     * join into one block (it keeps the first block's style); whole blocks in between disappear.
     */
    fun deleteRange(doc: Doc, r: BlockRange): Doc {
        val si = doc.indexOf(r.startId)
        val ei = doc.indexOf(r.endId)
        if (si < 0 || ei < 0 || si > ei) return doc
        val sb = doc.blocks[si]
        val eb = doc.blocks[ei]
        if (si == ei && sb is TextBlock) {
            val from = r.startOff.coerceIn(0, sb.text.length)
            val to = r.endOff.coerceIn(from, sb.text.length)
            if (from == to) return doc
            return applyEdit(doc, sb.id, sb.text.removeRange(from, to), from, false)
        }
        var d = doc
        var head: TextBlock? = null
        var tail: TextBlock? = null
        if (sb is TextBlock) {
            val keep = sb.text.substring(0, r.startOff.coerceIn(0, sb.text.length))
            d = applyEdit(d, sb.id, keep, keep.length, false)
            head = d.blocks.firstOrNull { it.id == sb.id } as? TextBlock
        }
        if (eb is TextBlock) {
            val keep = eb.text.substring(r.endOff.coerceIn(0, eb.text.length))
            d = applyEdit(d, eb.id, keep, 0, false)
            tail = d.blocks.firstOrNull { it.id == eb.id } as? TextBlock
        }
        val merged: TextBlock? = when {
            head != null && tail != null -> head.copy(text = head.text + tail.text, marks = head.marks + Marks.shift(tail.marks, head.text.length))
            head != null -> head
            else -> tail
        }
        val blocks = ArrayList<Block>()
        blocks.addAll(doc.blocks.subList(0, si))
        if (merged != null) blocks.add(merged)
        blocks.addAll(doc.blocks.subList(ei + 1, doc.blocks.size))
        val keepEmpty = blocks.none { it is TextBlock }
        if (keepEmpty) blocks.add(TextBlock())
        val target = (merged ?: blocks.filterIsInstance<TextBlock>().first())
        val caret = head?.text?.length ?: 0
        return Doc(blocks, Sel(target.id, caret, caret), null)
    }

    /** One text block written as its Markdown source line(s). */
    private fun blockSource(b: TextBlock, numbers: Map<Long, Int>): String {
        val body = inlineToMarkdown(b)
        val pad = "  ".repeat(if (b.kind.isList) b.indent.coerceIn(0, 7) else 0)
        return when (b.kind) {
            Kind.Paragraph -> body
            Kind.H1 -> "# $body"
            Kind.H2 -> "## $body"
            Kind.H3 -> "### $body"
            Kind.Bullet -> "$pad- $body"
            Kind.Numbered -> "$pad${numbers[b.id] ?: 1}. $body"
            Kind.Check -> "$pad- [${if (b.checked) "x" else " "}] $body"
            Kind.Quote -> "> $body"
            Kind.Code -> "```${b.lang}\n${b.text}\n```"
        }
    }

    /**
     * Markdown switch OFF: shows the note as plain text. Every formatted block becomes an ordinary paragraph that
     * contains its Markdown symbols (# - 1. > **bold** ...). Tables become Markdown table lines. Images stay as they are.
     */
    fun toSource(doc: Doc): Doc {
        val numbers = numbering(doc.blocks)
        val out = ArrayList<Block>()
        var sel = doc.sel
        for (b in doc.blocks) {
            when {
                b is TextBlock && b.kind == Kind.Paragraph && b.marks.none { it.fmt and MD_FMT != 0 } -> out.add(b.copy(marks = emptyList()))
                b is TextBlock -> {
                    val lines = blockSource(b, numbers).split('\n')
                    var first = true
                    for (ln in lines) {
                        val p = TextBlock(if (first) b.id else Ids.next(), Kind.Paragraph, ln, emptyList(), 0, false, b.align)
                        out.add(p)
                        first = false
                    }
                }
                b is DividerBlock -> out.add(TextBlock(b.id, Kind.Paragraph, "---"))
                b is ImageBlock && b.badge -> out.add(TextBlock(b.id, Kind.Paragraph, badgeSource(b)))
                b is TableBlock -> {
                    // A table becomes its Markdown table lines, one paragraph per row (| a | b |).
                    var first = true
                    for (ln in tableToMarkdown(b).split('\n')) {
                        out.add(TextBlock(if (first) b.id else Ids.next(), Kind.Paragraph, ln))
                        first = false
                    }
                }
                else -> out.add(b)
            }
        }
        if (out.none { it is TextBlock }) out.add(TextBlock())
        if (out.none { it.id == sel.id }) sel = Sel((out.first { it is TextBlock }).id, 0, 0)
        val len = (out.first { it.id == sel.id } as? TextBlock)?.text?.length ?: 0
        return Doc(out, Sel(sel.id, minOf(sel.start, len), minOf(sel.end, len)), null)
    }

    /** A badge written as Markdown: [![alt](image)](link), or ![alt](image) when it has no link. */
    private fun badgeSource(b: ImageBlock): String =
        if (b.href.isNotEmpty()) "[![${b.alt}](${b.src})](${b.href})" else "![${b.alt}](${b.src})"

    private const val MD_FMT = Fmt.BOLD or Fmt.ITALIC or Fmt.STRIKE or Fmt.MARK or Fmt.CODE or Fmt.LINK

    private fun tableToMarkdown(t: TableBlock): String {
        if (t.rows.isEmpty()) return ""
        val cols = t.rows.maxOf { it.size }.coerceAtLeast(1)
        fun row(r: List<String>) = "| " + (0 until cols).joinToString(" | ") { (r.getOrNull(it) ?: "").replace("|", "\\|").replace("\n", " ") } + " |"
        val lines = ArrayList<String>()
        val first = if (t.header) t.rows[0] else List(cols) { "" }
        lines.add(row(first))
        lines.add("|" + " --- |".repeat(cols))
        for (r in (if (t.header) t.rows.drop(1) else t.rows)) lines.add(row(r))
        return lines.joinToString("\n")
    }

    private fun inlineToMarkdown(b: TextBlock): String {
        val t = b.text
        if (t.isEmpty() || b.marks.isEmpty() || b.kind == Kind.Code) return t
        val sb = StringBuilder()
        var i = 0
        fun bitsAt(k: Int) = Marks.fmtAt(b.marks, k) and (Fmt.BOLD or Fmt.ITALIC or Fmt.STRIKE or Fmt.MARK or Fmt.CODE or Fmt.LINK)
        while (i < t.length) {
            val bits = bitsAt(i)
            val link = if (bits and Fmt.LINK != 0) Marks.linkAt(b.marks, i) else null
            var j = i + 1
            while (j < t.length && bitsAt(j) == bits && (if (bits and Fmt.LINK != 0) Marks.linkAt(b.marks, j) else null) == link) j++
            val seg = t.substring(i, j)
            val core = seg.trim()
            if (bits == 0 || core.isEmpty()) {
                sb.append(seg)
            } else {
                val lead = seg.substring(0, seg.length - seg.trimStart().length)
                val trail = seg.substring(seg.trimEnd().length)
                var w = core
                if (bits and Fmt.CODE != 0) w = "`$w`"
                if (bits and Fmt.MARK != 0) w = "==$w=="
                if (bits and Fmt.STRIKE != 0) w = "~~$w~~"
                if (bits and Fmt.ITALIC != 0) w = "*$w*"
                if (bits and Fmt.BOLD != 0) w = "**$w**"
                if (link != null) w = "[$w]($link)"
                sb.append(lead).append(w).append(trail)
            }
            i = j
        }
        return sb.toString()
    }

    /** Replaces the whole note by [text] (typing / pasting / deleting while everything is selected). */
    fun replaceAllWith(doc: Doc, text: String, markdown: Boolean): Doc {
        val b = TextBlock()
        val base = Doc(listOf(b), Sel(b.id, 0, 0), null)
        return if (text.isEmpty()) base else applyEdit(base, b.id, text, text.length, markdown)
    }

    fun numbering(blocks: List<Block>): Map<Long, Int> {
        val out = HashMap<Long, Int>()
        val counters = IntArray(8)
        for (b in blocks) {
            if (b is TextBlock && b.kind == Kind.Numbered) {
                val lvl = b.indent.coerceIn(0, 7)
                counters[lvl]++
                for (k in lvl + 1 until 8) counters[k] = 0
                out[b.id] = counters[lvl]
            } else if (b is TextBlock && b.kind.isList) {
                val lvl = b.indent.coerceIn(0, 7)
                for (k in lvl until 8) counters[k] = 0
            } else {
                counters.fill(0)
            }
        }
        return out
    }
}
