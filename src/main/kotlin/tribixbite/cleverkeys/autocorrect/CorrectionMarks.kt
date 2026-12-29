package tribixbite.cleverkeys.autocorrect

/**
 * The punctuation marks that complete a typed word the way space does ("Correct Before
 * Punctuation", `autocorrect_on_punctuation`): `teh,` becomes `the,` with the word [SpaceCommitResolver]
 * would commit at a space.
 *
 * `.` and `:` also stand inside tokens that are not prose (`github.com`, `i.e.`, `host:8080`), and
 * at the mark nothing tells those from the end of a sentence. The word is corrected at once all
 * the same, because the next key may be the app's own Send button, which the keyboard never sees;
 * when the next character shows the token goes on ([continuesToken]), the caller puts the typed
 * word back.
 *
 * Not here: `'`, `’` and `-` join words, and `(`, `/`, `@`, `_` and the like start or continue a
 * token rather than end a word.
 */
object CorrectionMarks {

    /** Marks after which the word is finished whatever comes next. */
    private const val FINAL = ",;!?)\"”»…،؛؟।॥"

    /** Marks that may turn out to be inside a longer token. */
    private const val TENTATIVE = ".:"

    /** Typing [c] straight after a word completes it, so the word may be corrected. */
    fun completesWord(c: Char): Boolean = c in FINAL || c in TENTATIVE

    /** A word completed by [mark] may still be the first part of an address, a name or an abbreviation. */
    fun isTentative(mark: Char): Boolean = mark in TENTATIVE

    /** [next], typed straight after a [isTentative] mark, continues the token: it was not the end of a word. */
    fun continuesToken(next: Char): Boolean = next.isLetterOrDigit() || next in "/\\@#&=%~_-"
}
