package com.inkwell.notes.editor

import java.util.concurrent.atomic.AtomicLong

/** Inline formatting bits. Each Mark carries exactly one bit. */
object Fmt {
    const val BOLD = 1
    const val ITALIC = 2
    const val UNDERLINE = 4
    const val STRIKE = 8
    const val MARK = 16
    const val CODE = 32
    const val SUP = 64
    const val SUB = 128
    const val LINK = 256

    /** Canonical nesting order used when writing HTML (outermost first). */
    val ALL = listOf(LINK, BOLD, ITALIC, UNDERLINE, STRIKE, MARK, CODE, SUP, SUB)
}

object Ids {
    private val counter = AtomicLong(1)
    fun next(): Long = counter.getAndIncrement()
}

/** [start, end) range of one inline format inside a block's text. */
data class Mark(val start: Int, val end: Int, val fmt: Int, val link: String? = null)

enum class Kind { Paragraph, H1, H2, H3, Bullet, Numbered, Check, Quote, Code }

val Kind.isList: Boolean get() = this == Kind.Bullet || this == Kind.Numbered || this == Kind.Check
val Kind.isHeading: Boolean get() = this == Kind.H1 || this == Kind.H2 || this == Kind.H3

enum class Align { Left, Center, Right, Justify }

sealed class Block {
    abstract val id: Long
}

/** Paragraph, heading, list item, quote line or code block. Code blocks may contain '\n'. */
data class TextBlock(
    override val id: Long = Ids.next(),
    val kind: Kind = Kind.Paragraph,
    val text: String = "",
    val marks: List<Mark> = emptyList(),
    val indent: Int = 0,
    val checked: Boolean = false,
    val align: Align = Align.Left,
    val lang: String = "",
) : Block()

data class DividerBlock(override val id: Long = Ids.next()) : Block()

data class ImageBlock(
    override val id: Long = Ids.next(),
    val src: String,
    val alt: String = "image",
    val width: Int = 180,
    val drawing: Boolean = false,
    /** Small status badge (shields.io ...): shown at its natural size, side by side with other badges. */
    val badge: Boolean = false,
    /** Where tapping the picture goes (badge inside a Markdown link). */
    val href: String = "",
) : Block()

data class TableBlock(
    override val id: Long = Ids.next(),
    val rows: List<List<String>>,
    val header: Boolean = true,
) : Block()

/** Any HTML block the editor does not understand. Kept verbatim so nothing is lost. */
data class RawBlock(override val id: Long = Ids.next(), val html: String) : Block()

data class Sel(val id: Long, val start: Int, val end: Int) {
    val collapsed: Boolean get() = start == end
    val lo: Int get() = minOf(start, end)
    val hi: Int get() = maxOf(start, end)
}

/** The whole editable document. Immutable: every edit returns a new Doc. */
data class Doc(
    val blocks: List<Block>,
    val sel: Sel,
    /** Format toggled with the toolbar while the caret is collapsed (applies to the next typed text). */
    val pending: Int? = null,
) {
    fun indexOf(id: Long): Int = blocks.indexOfFirst { it.id == id }
    fun text(id: Long): TextBlock? = blocks.firstOrNull { it.id == id } as? TextBlock
    val current: TextBlock? get() = text(sel.id)

    companion object {
        fun of(blocks: List<Block>): Doc {
            var list = blocks
            if (list.none { it is TextBlock }) list = list + TextBlock()
            val first = list.first { it is TextBlock }
            return Doc(list, Sel(first.id, 0, 0))
        }
    }
}
