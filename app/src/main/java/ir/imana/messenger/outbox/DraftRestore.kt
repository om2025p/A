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
        else -> current.trimEnd() + "\n" + restored
    }
}
