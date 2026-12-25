package ir.imana.messenger.outbox

/**
 * How a cancelled message finds its way back into the composer.
 *
 * Cancelling is an undo, so the text must come back exactly once — never twice,
 * and never on top of what the user has typed since. That is why the two texts
 * are joined instead of one replacing the other.
 */
object DraftRestore {

    fun merge(current: String, restored: String): String = when {
        restored.isBlank() -> current
        current.isBlank() -> restored
        // The composer already watches the saved draft, so the same text can be
        // handed to it twice: once by that watcher and once by the cancel itself.
        // Appending blindly showed it twice, so a trailing copy is left alone.
        current.trimEnd().endsWith(restored.trim()) -> current
        else -> current.trimEnd() + "\n" + restored
    }
}
