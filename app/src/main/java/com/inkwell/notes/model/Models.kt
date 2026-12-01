package com.inkwell.notes.model

/** Mirrors the web app's note object (iw_notes). `content` is HTML, same as the web editor. */
data class Note(
    val id: String,
    val title: String,
    val content: String = "",
    val tags: List<String> = emptyList(),
    val notebookId: String? = null,
    val pinned: Boolean = false,
    val pinOrder: Int? = null,
    val wordCount: Int = 0,
    val createdAt: Long,
    val updatedAt: Long,
    val markdown: String = "",
    val favorite: Boolean = false,
    /** When to remind the user about this note (epoch millis), or null. */
    val reminderAt: Long? = null,
    /** Any other keys the web app saved on this note. Kept as-is so Drive backups round-trip safely. */
    val extraJson: String = "",
)

/** Mirrors iw_notebooks. `color` is a hex string like "#c9a96e", `icon` is an icon key. */
data class Notebook(
    val id: String,
    val name: String,
    val color: String,
    val icon: String = "book",
    val createdAt: Long = 0L,
    val extraJson: String = "",
)

/** How notes are laid out on the Home, Notebook and Tags pages: big cards, compact rows, or a 2-column grid. */
enum class ViewMode(val label: String) { Cards("Cards"), Compact("List"), Grid("Grid") }

/** Same keys as the web sort bar: modified, created, title, tags. */
enum class SortOrder(val label: String) {
    Modified("Modified"), Created("Created"), Title("Title"), Tags("Tags")
}

enum class ThemeMode(val label: String) { Light("Light"), Dark("Dark"), GitHub("GitHub") }

/** Notebook list sort, same keys as the web app: name, count, created. */
enum class NotebookSort(val label: String) { Name("Name"), Notes("Notes"), Created("Created") }

/** Search filter modes, same as the web search page: all, title, content, tags. */
enum class SearchMode(val label: String) { All("All"), Title("Title"), Content("Content"), Tags("Tags") }

data class UserProfile(val name: String, val email: String, val picture: String? = null)

/** Editor body text size, same 3 steps as the web app (13 / 15 / 17). */
enum class FontSize(val label: String, val sp: Float) { Small("Small", 13f), Medium("Medium", 15f), Large("Large", 17f) }
