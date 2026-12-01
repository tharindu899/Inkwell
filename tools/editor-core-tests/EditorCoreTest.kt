import com.inkwell.notes.editor.*

var fails = 0
fun check(name: String, ok: Boolean, extra: String = "") { if (!ok) { fails++; println("FAIL: $name $extra") } else println("ok:   $name") }
fun eq(name: String, a: Any?, b: Any?) = check(name, a == b, "\n   got:      $a\n   expected: $b")
fun rt(h: String): String = Ops.save(Ops.load(h))

fun type(doc: Doc, s: String, markdown: Boolean = true): Doc {
    var d = doc
    for (ch in s) {
        val b = d.current!!
        val sel = d.sel
        val nt = b.text.substring(0, sel.lo) + ch + b.text.substring(sel.hi)
        d = Ops.applyEdit(d, b.id, nt, sel.lo + 1, markdown)
    }
    return d
}
fun enter(d: Doc): Doc { val b = d.current!!; val s = d.sel
    return Ops.applyEdit(d, b.id, b.text.substring(0, s.lo) + "\n" + b.text.substring(s.hi), s.lo + 1) }

fun main() {
    // ── import / export ──
    eq("simple p", rt("<p>Hello</p>"), "<p>Hello</p>")
    eq("inline marks", rt("<p>a <strong>b</strong> <em>c</em> <u>d</u> <s>e</s> <mark>f</mark> <code>g</code></p>"),
        "<p>a <strong>b</strong> <em>c</em> <u>d</u> <s>e</s> <mark>f</mark> <code>g</code></p>")
    eq("nested marks", rt("<p><strong>a <em>b</em></strong></p>"), "<p><strong>a <em>b</em></strong></p>")
    eq("link", rt("<p>go <a href=\"https://x.com\" target=\"_blank\" rel=\"noreferrer\">there</a></p>"),
        "<p>go <a href=\"https://x.com\" target=\"_blank\" rel=\"noreferrer\">there</a></p>")
    eq("headings", rt("<h1>T</h1><h2>U</h2><h3>V</h3>"), "<h1>T</h1><h2>U</h2><h3>V</h3>")
    eq("h4 -> h3", rt("<h4>x</h4>"), "<h3>x</h3>")
    eq("empty p", rt("<p>a</p><p><br></p><p>b</p>"), "<p>a</p><p><br></p><p>b</p>")
    eq("br splits", rt("<p>a<br>b</p>"), "<p>a</p><p>b</p>")
    eq("trailing br", rt("<p>a<br></p>"), "<p>a</p>")
    eq("align", rt("<p style=\"text-align:center\">x</p>"), "<p style=\"text-align:center\">x</p>")
    eq("align attr", rt("<div align=\"right\">x</div>"), "<p style=\"text-align:right\">x</p>")
    eq("entities", rt("<p>a &amp; b &lt;c&gt; &quot;q&quot;</p>"), "<p>a &amp; b &lt;c&gt; \"q\"</p>")
    eq("double space", rt("<p>a&nbsp; b</p>"), "<p>a &nbsp;b</p>")
    eq("whitespace collapse", rt("<p>a \n   b</p>"), "<p>a b</p>")
    eq("loose text", rt("hello <b>world</b>"), "<p>hello <strong>world</strong></p>")
    eq("pretty html", rt("\n  <p>one</p>\n  <p>two</p>\n"), "<p>one</p><p>two</p>")
    eq("ul", rt("<ul><li>a</li><li>b</li></ul>"), "<ul><li>a</li><li>b</li></ul>")
    eq("ol", rt("<ol><li>a</li><li>b</li></ol>"), "<ol><li>a</li><li>b</li></ol>")
    eq("nested ul", rt("<ul><li>a<ul><li>b</li><li>c<ul><li>d</li></ul></li></ul></li><li>e</li></ul>"),
        "<ul><li>a<ul><li>b</li><li>c<ul><li>d</li></ul></li></ul></li><li>e</li></ul>")
    eq("invalid nested (ul in ul)", rt("<ul><li>a</li><ul><li>b</li></ul></ul>"), "<ul><li>a<ul><li>b</li></ul></li></ul>")
    eq("mixed lists", rt("<ul><li>a</li></ul><ol><li>b</li></ol>"), "<ul><li>a</li></ul><ol><li>b</li></ol>")
    val chk = "<ul class=\"check-list\" data-type=\"taskList\"><li data-checked=\"false\"><label data-check-label=\"true\"><span class=\"check-box\" contenteditable=\"false\" role=\"checkbox\" aria-checked=\"false\" data-checked=\"false\" tabindex=\"-1\"></span><span class=\"check-text\">todo</span></label></li><li data-checked=\"true\"><label data-check-label=\"true\"><span class=\"check-box\" contenteditable=\"false\" role=\"checkbox\" aria-checked=\"true\" data-checked=\"true\" tabindex=\"-1\"></span><span class=\"check-text\">done</span></label></li></ul>"
    eq("checklist roundtrip", rt(chk), chk)
    val cb = Ops.load(chk).blocks.filterIsInstance<TextBlock>()
    eq("checklist kinds", cb.map { it.kind to it.checked }, listOf(Kind.Check to false, Kind.Check to true))
    val legacyChk = "<ul class=\"check-list\"><li><label><input type=\"checkbox\" checked> hi</label></li></ul>"
    check("legacy checklist parses as Check", Ops.load(legacyChk).blocks.filterIsInstance<TextBlock>().first().kind == Kind.Check)
    eq("quote single", rt("<blockquote>q</blockquote>"), "<blockquote>q</blockquote>")
    eq("quote multi", rt("<blockquote><p>a</p><p>b</p></blockquote>"), "<blockquote><p>a</p><p>b</p></blockquote>")
    eq("code block", rt("<pre><code class=\"language-kotlin\">fun x() {\n  1 < 2\n}</code></pre>"), "<pre><code class=\"language-kotlin\">fun x() {\n  1 &lt; 2\n}</code></pre>")
    eq("code with actions", rt("<pre><div class=\"code-actions\" contenteditable=\"false\"><button>Copy</button></div><div class=\"code-scroll\"><code>a\nb</code></div></pre>"), "<pre><code>a\nb</code></pre>")
    eq("hr", rt("<p>a</p><hr><p>b</p>"), "<p>a</p><hr><p>b</p>")
    val fig = "<figure class=\"editor-figure photo-figure\" contenteditable=\"false\" data-media=\"image\" style=\"width:180px\"><img src=\"data:image/png;base64,AAA\" alt=\"image\" class=\"editor-inline-image\" loading=\"lazy\"></figure>"
    eq("figure", rt(fig), fig)
    val dr = "<figure class=\"editor-figure drawing-figure\" contenteditable=\"false\" data-media=\"drawing\" style=\"width:190px\"><img src=\"data:image/png;base64,BBB\" alt=\"drawing\" class=\"editor-inline-image\" loading=\"lazy\"></figure>"
    eq("drawing", rt(dr), dr)
    eq("loose img", rt("<p>x</p><img src=\"https://a/b.png\"><p>y</p>"),
        "<p>x</p><figure class=\"editor-figure photo-figure\" contenteditable=\"false\" data-media=\"image\" style=\"width:180px\"><img src=\"https://a/b.png\" alt=\"image\" class=\"editor-inline-image\" loading=\"lazy\"></figure><p>y</p>")
    val tbl = "<div class=\"md-table-wrap\"><table><thead><tr><th>A</th><th>B</th></tr></thead><tbody><tr><td>1</td><td>2</td></tr></tbody></table></div>"
    eq("table", rt(tbl), tbl)
    eq("details raw", rt("<details><summary>s</summary><p>x</p></details>"), "<details><summary>s</summary><p>x</p></details>")
    eq("collapse toggle ignored", rt("<ul><li><button class=\"li-collapse-toggle\">v</button>a</li></ul>"), "<ul><li>a</li></ul>")
    eq("empty doc", rt(""), "")
    eq("blank p only", rt("<p><br></p>"), "")
    eq("trailing empty after hr", Ops.save(Ops.load("<p>a</p><hr>")), "<p>a</p><hr>")
    eq("sup sub", rt("<p>x<sup>2</sup> H<sub>2</sub>O</p>"), "<p>x<sup>2</sup> H<sub>2</sub>O</p>")
    // idempotent on a big mixed doc
    val big = "<h1>Title</h1><p>Intro <strong>bold <em>both</em></strong> end</p>$chk<ul><li>x<ul><li>y</li></ul></li></ul><blockquote>q</blockquote><pre><code>c</code></pre>$tbl$fig<p><br></p><p>last</p>"
    val once = rt(big); eq("idempotent", rt(once), once)

    // ── typing / Ops ──
    var d = Ops.load("")
    d = type(d, "Hello")
    eq("typed text", d.current!!.text, "Hello")
    d = Ops.setSelection(d, d.sel.id, 0, 5)
    d = Ops.toggleFmt(d, Fmt.BOLD)
    eq("bold selection html", Ops.save(d), "<p><strong>Hello</strong></p>")
    d = Ops.setSelection(d, d.sel.id, 5, 5)
    eq("active bold at end", Ops.activeFmt(d) and Fmt.BOLD, Fmt.BOLD)
    d = type(d, "!")
    eq("typing at end of bold extends", Ops.save(d), "<p><strong>Hello!</strong></p>")
    d = Ops.toggleFmt(d, Fmt.BOLD)   // pending off
    d = type(d, " plain")
    eq("pending off", Ops.save(d), "<p><strong>Hello!</strong> plain</p>")
    d = Ops.toggleFmt(Ops.setSelection(d, d.sel.id, 0, 0), Fmt.ITALIC)
    d = type(d, "X")
    eq("pending italic at start", Ops.save(d), "<p><em>X</em><strong>Hello!</strong> plain</p>")
    // toggle off bold on mixed selection
    d = Ops.load("<p>ab<strong>cd</strong>ef</p>")
    d = Ops.setSelection(d, d.sel.id, 0, 6)
    d = Ops.toggleFmt(d, Fmt.BOLD)
    eq("mixed -> all bold", Ops.save(d), "<p><strong>abcdef</strong></p>")
    d = Ops.toggleFmt(d, Fmt.BOLD)
    eq("all bold -> none", Ops.save(d), "<p>abcdef</p>")
    // delete inside a mark
    d = Ops.load("<p>a<strong>bcd</strong>e</p>")
    val id0 = d.sel.id
    d = Ops.applyEdit(d, id0, "abde", 2)
    eq("delete inside mark", Ops.save(d), "<p>a<strong>bd</strong>e</p>")
    d = Ops.applyEdit(d, id0, "ae", 1)
    eq("delete whole mark", Ops.save(d), "<p>ae</p>")
    // insertion in the middle of a bold run inherits bold
    d = Ops.load("<p><strong>abcd</strong></p>")
    d = Ops.applyEdit(d, d.sel.id, "abXcd", 3)
    eq("insert middle bold", Ops.save(d), "<p><strong>abXcd</strong></p>")
    // repeated chars ambiguity
    d = Ops.load("<p>a<strong>a</strong>a</p>")
    d = Ops.applyEdit(d, d.sel.id, "aaaa", 4)
    eq("repeated char at end", Ops.save(d), "<p>a<strong>a</strong>aa</p>")

    // markdown shortcuts
    d = type(Ops.load(""), "# Title")
    eq("md h1", d.current!!.kind to d.current!!.text, Kind.H1 to "Title")
    d = type(Ops.load(""), "## Sub")
    eq("md h2", d.current!!.kind, Kind.H2)
    d = type(Ops.load(""), "- item")
    eq("md bullet", d.current!!.kind to d.current!!.text, Kind.Bullet to "item")
    d = type(Ops.load(""), "1. one")
    eq("md numbered", d.current!!.kind, Kind.Numbered)
    d = type(Ops.load(""), "[] todo")
    eq("md check", d.current!!.kind, Kind.Check)
    d = type(Ops.load(""), "> q")
    eq("md quote", d.current!!.kind, Kind.Quote)
    d = type(Ops.load(""), "# x", markdown = false)
    eq("md off", d.current!!.kind, Kind.Paragraph)

    // Enter / lists
    d = type(Ops.load(""), "- a")
    d = enter(d); d = type(d, "b")
    eq("enter continues list", Ops.save(d), "<ul><li>a</li><li>b</li></ul>")
    d = enter(d)           // new empty item
    d = enter(d)           // exit list
    eq("double enter exits list", d.blocks.map { (it as TextBlock).kind }, listOf(Kind.Bullet, Kind.Bullet, Kind.Paragraph))
    d = type(d, "after")
    eq("after list", Ops.save(d), "<ul><li>a</li><li>b</li></ul><p>after</p>")
    // heading Enter -> paragraph
    d = type(Ops.load(""), "# Head"); d = enter(d); d = type(d, "body")
    eq("heading enter", Ops.save(d), "<h1>Head</h1><p>body</p>")
    // enter in the middle splits with marks
    d = Ops.load("<p>ab<strong>cd</strong>ef</p>")
    d = Ops.setSelection(d, d.sel.id, 3, 3)
    d = enter(d)
    eq("split with marks", Ops.save(d), "<p>ab<strong>c</strong></p><p><strong>d</strong>ef</p>")
    // enter at start of text inserts empty above
    d = Ops.load("<p>x</p>"); d = Ops.setSelection(d, d.sel.id, 0, 0); d = enter(d)
    eq("enter at start", Ops.save(d), "<p><br></p><p>x</p>")
    // ``` + enter => code, --- + enter => hr
    d = type(Ops.load(""), "```kotlin"); d = enter(d)
    eq("code via fence", d.current!!.kind to d.current!!.lang, Kind.Code to "kotlin")
    d = type(d, "a"); d = enter(d); d = type(d, "b")
    eq("code keeps newline", Ops.save(d), "<pre><code class=\"language-kotlin\">a\nb</code></pre>")
    d = enter(d); d = enter(d)
    check("two enters leave code", d.current!!.kind == Kind.Paragraph && d.blocks.size == 2)
    d = type(Ops.load(""), "---"); d = enter(d)
    eq("hr via dashes", d.blocks.map { it::class.simpleName }, listOf("DividerBlock", "TextBlock"))
    // paste multi-line
    d = Ops.load("")
    d = Ops.applyEdit(d, d.sel.id, "one\ntwo\nthree", 13)
    eq("paste multiline", Ops.save(d), "<p>one</p><p>two</p><p>three</p>")

    // backspace at start
    d = Ops.load("<h1>T</h1>")
    d = Ops.backspaceAtStart(d, d.sel.id)
    eq("backspace heading -> p", Ops.save(d), "<p>T</p>")
    d = Ops.load("<p>ab</p><p>cd</p>")
    val second = d.blocks[1].id
    d = Ops.backspaceAtStart(d, second)
    eq("backspace merges", Ops.save(d), "<p>abcd</p>")
    eq("caret at join", d.sel.start, 2)
    d = Ops.load("<p>x</p><hr><p>y</p>")
    d = Ops.backspaceAtStart(d, d.blocks[2].id)
    eq("backspace deletes hr", Ops.save(d), "<p>x</p><p>y</p>")
    d = Ops.load("<ul><li>a<ul><li>b</li></ul></li></ul>")
    d = Ops.backspaceAtStart(d, d.blocks[1].id)
    eq("backspace outdents", Ops.save(d), "<ul><li>a</li><li>b</li></ul>")

    // kinds, align, indent, check
    d = Ops.load("<p>a</p>")
    d = Ops.toggleKind(d, Kind.Bullet); eq("to bullet", Ops.save(d), "<ul><li>a</li></ul>")
    d = Ops.toggleKind(d, Kind.Bullet); eq("bullet toggles off", Ops.save(d), "<p>a</p>")
    d = Ops.toggleKind(d, Kind.H2); eq("to h2", Ops.save(d), "<h2>a</h2>")
    d = Ops.setAlign(d, Align.Center); eq("align center", Ops.save(d), "<h2 style=\"text-align:center\">a</h2>")
    d = Ops.setAlign(d, Align.Center); eq("align toggles", Ops.save(d), "<h2>a</h2>")
    d = Ops.load("<ul><li>a</li><li>b</li></ul>")
    d = Ops.setSelection(d, d.blocks[1].id, 0, 0)
    d = Ops.indent(d, 1); eq("indent", Ops.save(d), "<ul><li>a<ul><li>b</li></ul></li></ul>")
    d = Ops.setSelection(d, d.blocks[0].id, 0, 0); d = Ops.indent(d, 1)
    eq("first item can't indent", (d.blocks[0] as TextBlock).indent, 0)
    d = Ops.load(chk); d = Ops.toggleCheck(d, d.blocks[0].id)
    check("toggle check", (d.blocks[0] as TextBlock).checked && Ops.save(d).contains("aria-checked=\"true\""))
    // numbering
    d = Ops.load("<ol><li>a</li><li>b<ol><li>c</li><li>d</li></ol></li><li>e</li></ol><p>x</p><ol><li>f</li></ol>")
    eq("numbering", d.blocks.map { Ops.numbering(d.blocks)[it.id] }, listOf(1, 2, 1, 2, 3, null, 1))
    // link
    d = Ops.load("<p>click here now</p>")
    d = Ops.setSelection(d, d.sel.id, 6, 10)
    d = Ops.setLink(d, "https://a.b")
    eq("set link", Ops.save(d), "<p>click <a href=\"https://a.b\" target=\"_blank\" rel=\"noreferrer\">here</a> now</p>")
    eq("link at selection", Ops.linkAtSelection(d), "https://a.b")
    d = Ops.setSelection(d, d.sel.id, 7, 9); d = Ops.setLink(d, "")
    eq("remove link", Ops.save(d), "<p>click here now</p>")
    // typing at end of link does not extend it
    d = Ops.load("<p><a href=\"https://a.b\">ab</a></p>")
    d = Ops.applyEdit(d, d.sel.id, "abX", 3)
    eq("link not extended", Ops.save(d), "<p><a href=\"https://a.b\" target=\"_blank\" rel=\"noreferrer\">ab</a>X</p>")
    // clear format + insertText
    d = Ops.load("<p><strong>ab</strong><em>cd</em></p>"); d = Ops.clearFormat(d)
    eq("clear format", Ops.save(d), "<p>abcd</p>")
    d = Ops.load("<p>ab</p>"); d = Ops.setSelection(d, d.sel.id, 1, 1); d = Ops.insertText(d, "[T]")
    eq("insert text", Ops.save(d), "<p>a[T]b</p>")
    // insert block
    d = Ops.load("<p>a</p>"); d = Ops.setSelection(d, d.sel.id, 1, 1); d = Ops.insertBlock(d, DividerBlock())
    eq("insert hr", Ops.save(d), "<p>a</p><hr>")
    check("caret below hr", d.current != null && d.current!!.text.isEmpty())
    d = Ops.deleteBlock(d, d.blocks[1].id)
    eq("delete block", Ops.save(d), "<p>a</p>")
    eq("contenteditable divs", rt("<div>a</div><div><br></div><div>b</div>"), "<p>a</p><p><br></p><p>b</p>")
    eq("div with br lines", rt("first<div>second</div><div>third<br></div>"), "<p>first</p><p>second</p><p>third</p>")
    eq("li with p", rt("<ul><li><p>a</p></li><li><p>b</p></li></ul>"), "<ul><li>a</li><li>b</li></ul>")
    eq("span styles dropped", rt("<p><span style=\"color:red\">x</span>y</p>"), "<p>xy</p>")
    eq("b/i/strike aliases", rt("<p><b>a</b><i>b</i><strike>c</strike><del>d</del></p>"), "<p><strong>a</strong><em>b</em><s>cd</s></p>")
    eq("center tag", rt("<center>x</center>"), "<p style=\"text-align:center\">x</p>")
    eq("script dropped", rt("<p>a</p><script>alert(1)</script>"), "<p>a</p>")
    eq("unclosed p", rt("<p>a<p>b"), "<p>a</p><p>b</p>")
    println(if (fails == 0) "\nALL PASSED" else "\n$fails FAILED")

    // ── tables with Markdown off / table tool ──
    run {
        val md = "| a | b |\n| --- | --- |\n| 1 | 2 |"
        val d = Doc.of(MdImport.parse(md, keepBlank = false).blocks)
        val src = Ops.toSource(d)
        eq("table -> text lines", src.blocks.map { (it as? TextBlock)?.text }, listOf("| a | b |", "| --- | --- |", "| 1 | 2 |", ""))
        check("table back with MD on", Ops.markdownAll(src).blocks.any { it is TableBlock })
        val ins = Ops.insertTable(Doc.of(listOf(TextBlock())), 3, 2, true)
        check("insert table block", ins.blocks[0] is TableBlock && (ins.blocks[0] as TableBlock).rows.size == 3)
        val txt = Ops.insertTable(Doc.of(listOf(TextBlock())), 3, 2, false)
        check("insert table as text", txt.blocks.all { it is TextBlock } && (txt.blocks[0] as TextBlock).text.startsWith("| Column 1"))
        val t = Ops.newTable(2, 2)
        eq("add col", Ops.tableAddCol(t, 0).rows[0].size, 3)
        eq("add row", Ops.tableAddRow(t, 0).rows.size, 3)
        eq("keep last row", Ops.tableDeleteRow(Ops.newTable(1, 1), 0).rows.size, 1)
    }

    // ── selecting across lines ──
    run {
        val a = TextBlock(text = "Hello world", marks = listOf(Mark(6, 11, Fmt.BOLD)))
        val b = TextBlock(kind = Kind.Bullet, text = "second line")
        val c = TextBlock(text = "third paragraph")
        val e = TextBlock(text = "last")
        val doc = Doc(listOf(a, b, c, e), Sel(a.id, 0, 0), null)
        val r = Ops.normalizeRange(doc, c.id, 5, a.id, 6)!!
        eq("range ordered", r, Ops.BlockRange(a.id, 6, c.id, 5))
        eq("range text", Ops.rangeText(doc, r), "world\n- second line\nthird")
        val out = Ops.deleteRange(doc, r)
        eq("range delete joins lines", out.blocks.map { (it as TextBlock).text }, listOf("Hello  paragraph", "last"))
        eq("range delete caret", out.sel.start, 6)
        eq("range inside one line", (Ops.deleteRange(doc, Ops.BlockRange(a.id, 0, a.id, 6)).blocks[0] as TextBlock).text, "world")
        eq("range whole note leaves one empty line", Ops.deleteRange(doc, Ops.BlockRange(a.id, 0, e.id, 4)).blocks.size, 1)
    }
}
