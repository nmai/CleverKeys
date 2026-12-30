package tribixbite.cleverkeys.autocorrect

import android.util.Log
import com.google.gson.JsonParser
import io.mockk.every
import io.mockk.mockkStatic
import io.mockk.unmockkAll
import org.junit.AfterClass
import org.junit.Assume.assumeTrue
import org.junit.BeforeClass
import org.junit.Test
import tribixbite.cleverkeys.Config
import tribixbite.cleverkeys.Defaults
import tribixbite.cleverkeys.ShippedTapDictionary
import tribixbite.cleverkeys.WordPredictor
import java.io.File
import java.util.Random
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicReference

/**
 * On-demand MEASUREMENT (not a regression test) for `docs/eval/2026-12-24-tap-positions.md`:
 * autocorrect that knows where each tap landed, against autocorrect that knows only which key it
 * hit. Everything runs through production `WordPredictor.autoCorrect` / `channelDecide` on the
 * shipped English dictionary.
 *
 * Not a `*Test` class, so it never runs in CI (the data is local only). Run:
 *
 * ```
 * CK_TAP_PHASE=grid|check GRADLE_GUARD_XMX=2048m scripts/gradle-guard.sh \
 *     runMockTests -PtestClass=autocorrect.TapPositionEval
 * ```
 *
 * Inputs, all public:
 * - `$CK_TSI_DIR` (default `~/.cache/cleverkeys-test/tsi`): Google Research's Tap Typing with Touch
 *   Sensing Images dataset (CC BY 4.0), 43,735 taps by 16 people with the key each one meant.
 *   https://github.com/google-research-datasets/tap-typing-with-touch-sensing-images
 * - `$CK_MISSPELL_DIR` (default `~/.cache/cleverkeys-test/misspell`): `wikipedia.dat`, `aspell.dat`
 *   (Birkbeck) and `words_alpha.txt`, the files `ChannelRankingEval` reads.
 *
 * People are split into DEV (even ids) and TEST (odd ids), words by hash; costs are chosen on DEV.
 */
class TapPositionEval {

    /** One typed word: what was hit, what was meant ([target], null = leave it alone), and the taps. */
    private class Item(val typed: String, val target: String?, val taps: WordTaps, val dev: Boolean)

    /** What the channel path saw for one input; [fixed] when it returned before ranking. */
    private class Probed(val item: Item, val fixed: String?, val probe: WordPredictor.ChannelProbe?)

    private class Outcome { var ok = 0; var left = 0; var wrong = 0; val n get() = ok + left + wrong }

    // ── The dataset's keyboard ────────────────────────────────────────────────

    private class Cell(val key: String, val cx: Float, val cy: Float, val w: Float, val h: Float)

    private val cells: List<Cell> by lazy {
        JsonParser.parseString(File(tsiDir, "keyboard_data.json").readText()).asJsonObject
            .getAsJsonObject("keys_info").entrySet().map { (k, v) ->
                val o = v.asJsonObject
                Cell(k, o["key_center_x"].asFloat, o["key_center_y"].asFloat, o["key_width"].asFloat, o["key_height"].asFloat)
            }
    }
    private val letterCells by lazy { cells.filter { it.key.length == 1 && it.key[0] in 'a'..'z' }.associateBy { it.key[0] } }

    /** The production unit: the narrower side of a letter key, in both directions. */
    private val keys by lazy {
        LetterKeys(letterCells.mapValues { (_, c) -> listOf(c.cx to c.cy) }, letterCells.values.first().let { minOf(it.w, it.h) })
    }

    /** The letter whose cell ([x], [y]) is in or nearest to, or null for space, period or no letter. */
    private fun hit(x: Float, y: Float): Char? {
        val c = cells.minByOrNull {
            val dx = maxOf(0f, kotlin.math.abs(x - it.cx) - it.w / 2)
            val dy = maxOf(0f, kotlin.math.abs(y - it.cy) - it.h / 2)
            dx * dx + dy * dy
        }!!
        return c.key.singleOrNull()?.takeIf { it in 'a'..'z' }
    }

    private class RawTap(val user: Int, val task: String, val trial: Int, val time: Long, val ref: String, val index: Int, val x: Float, val y: Float)

    private val rawTaps: List<RawTap> by lazy {
        File(tsiDir, "touch_data.csv").useLines { lines ->
            // The first eight columns are plain numbers and names; the quoted lists come after them.
            lines.drop(1).map { it.split(',', limit = 9) }.map { c ->
                RawTap(c[0].removePrefix("user").toInt(), c[1], c[2].toInt(), c[3].toLong(), c[4], c[5].toInt(), c[6].toFloat(), c[7].toFloat())
            }.toList()
        }
    }

    /** Built from the points in order; null when a tap hit no letter (the word would have split). */
    private fun item(points: List<Pair<Float, Float>>, target: String?, dev: Boolean): Item? {
        val typed = StringBuilder()
        val taps = ArrayList<LetterTap?>()
        for ((x, y) in points) {
            val c = hit(x, y) ?: return null
            typed.append(c)
            taps += keys.tap(c, x, y)
        }
        return Item(typed.toString(), target, WordTaps(taps), dev)
    }

    // ── Input sets ────────────────────────────────────────────────────────────

    /**
     * Every word of the copied phrases as it was FIRST typed: the earliest tap for each letter, so a
     * slip the person backspaced and retyped still counts. A letter nobody tapped is a dropped letter.
     */
    private fun realWords(type: String): List<Item> {
        val prompts = HashMap<Triple<Int, String, Int>, String>()
        File(tsiDir, "prompt_data.csv").forEachLine { line ->
            val c = line.split(',', limit = 5)
            if (c[0].startsWith("user") && c[3] == type) {
                prompts[Triple(c[0].removePrefix("user").toInt(), c[1], c[2].toInt())] = c[4].trim('"')
            }
        }
        val out = ArrayList<Item>()
        for ((k, taps) in rawTaps.groupBy { Triple(it.user, it.task, it.trial) }) {
            val prompt = prompts[k]?.lowercase() ?: continue
            val first = taps.sortedBy { it.time }.distinctBy { it.index }.associateBy { it.index }
            for (m in Regex("[a-z]+").findAll(prompt)) {
                val points = m.range.mapNotNull { first[it] }.map { it.x to it.y }
                if (points.isNotEmpty()) item(points, m.value, k.first % 2 == 0)?.let(out::add)
            }
        }
        return out
    }

    /** Each person's own misses, per key: offsets from the centre of the key they meant. */
    private val offsets: Map<Int, Map<Char, List<Pair<Float, Float>>>> by lazy {
        rawTaps.filter { it.ref.length == 1 && it.ref[0] in 'a'..'z' }.groupBy { it.user }.mapValues { (_, t) ->
            t.groupBy { it.ref[0] }.mapValues { (c, l) -> l.map { it.x - letterCells.getValue(c).cx to it.y - letterCells.getValue(c).cy } }
        }
    }

    private fun tapFor(letter: Char, user: Int, r: Random): Pair<Float, Float> {
        val mine = offsets.getValue(user)
        val pool = mine[letter]?.takeIf { it.size >= 5 } ?: mine.getValue('e')
        val (dx, dy) = pool[r.nextInt(pool.size)]
        val c = letterCells.getValue(letter)
        return c.cx + dx to c.cy + dy
    }

    /** Dictionary words by how often people write them, each letter tapped with one person's real misses. */
    private fun resampledWords(perUser: Int): List<Item> {
        val words = en.dictionary.entries.filter { it.key.length >= 2 && letters.matches(it.key) && it.key !in en.aliases }
            .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key }).take(20_000).map { it.key }
        val cumulative = DoubleArray(words.size)
        var sum = 0.0
        for (i in words.indices) { sum += 1.0 / (i + 2.7); cumulative[i] = sum }
        val out = ArrayList<Item>()
        for (user in offsets.keys.sorted()) {
            val r = Random(1000L + user)
            repeat(perUser) {
                val i = cumulative.binarySearch(r.nextDouble() * sum).let { if (it < 0) -it - 1 else it }.coerceAtMost(words.size - 1)
                item(words[i].map { tapFor(it, user, r) }, words[i], user % 2 == 0)?.let(out::add)
            }
        }
        return out
    }

    /** [typed] pressed on purpose: one person's real scatter, kept to taps that hit the key they meant. */
    private fun deliberate(typed: String, target: String?): Item {
        val r = Random(ChannelRankingEval.fnv(typed).toLong())
        val user = offsets.keys.sorted()[(ChannelRankingEval.fnv(typed + "u") and 0x7fffffff) % offsets.size]
        val points = typed.map { c ->
            generateSequence { tapFor(c, user, r) }.take(200).firstOrNull { hit(it.first, it.second) == c }
                ?: letterCells.getValue(c).let { it.cx to it.cy }
        }
        return item(points, target, ChannelRankingEval.isDevWord(typed))!!
    }

    private fun misspellings(): List<Item> {
        val out = LinkedHashSet<Pair<String, String>>()
        for (name in listOf("wikipedia.dat", "aspell.dat")) {
            var target = ""
            File(misspellDir, name).forEachLine { raw ->
                val line = raw.trim()
                if (line.startsWith("$")) target = line.substring(1).lowercase()
                else if (letters.matches(line.lowercase()) && letters.matches(target)) out += line.lowercase() to target
            }
        }
        return out.filter { (t, w) -> t != w && en.dictionary.containsKey(w) && !known(t) }.map { (t, w) -> deliberate(t, w) }
    }

    /** Dictionary words with one letter's key pressed twice in the same place: a lingering finger. */
    private fun doubledLetters(count: Int): List<Item> =
        en.dictionary.entries.filter { it.key.length in 3..10 && letters.matches(it.key) && it.key !in en.aliases }
            .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key }).take(20_000)
            .sortedBy { ChannelRankingEval.fnv(it.key) }.asSequence().mapNotNull { (word, _) ->
                val at = (ChannelRankingEval.fnv(word + "d") and 0x7fffffff) % word.length
                val typed = word.substring(0, at + 1) + word.substring(at)
                if (known(typed)) return@mapNotNull null
                val once = deliberate(word, word)
                Item(typed, word, WordTaps(List(typed.length) { once.taps[if (it <= at) it else it - 1] }), once.dev)
            }.take(count).toList()

    /** Real words the dictionary does not have, typed correctly: the right answer is no correction. */
    private fun unknownWords(count: Int): List<Item> =
        File(misspellDir, "words_alpha.txt").readLines().asSequence().map { it.trim() }
            .filter { it.length in 3..12 && letters.matches(it) && !known(it) }
            .sortedBy { ChannelRankingEval.fnv(it) }.take(count).map { deliberate(it, null) }.toList()

    // ── Scoring ───────────────────────────────────────────────────────────────

    private fun known(w: String) = en.dictionary.containsKey(w) || w in en.aliases

    private fun probe(item: Item, tuning: AutocorrectTuning): Probed {
        var seen: WordPredictor.ChannelProbe? = null
        val result = predictor.autoCorrect(item.typed, tuning, taps = item.taps, probe = { seen = it })
        return Probed(item, if (seen == null) result else null, seen)
    }

    private fun decide(p: Probed, cfg: Cfg): String {
        p.fixed?.let { return it }
        val pr = p.probe!!
        val costs = FloatArray(pr.candidates.size) {
            ChannelEditCost.cost(pr.lowerTypedWord, pr.candidates[it].word, cfg.weights, if (cfg.taps) p.item.taps else null)
        }
        return predictor.channelDecide(p.item.typed, pr.candidates, costs, pr.guardStem, cfg.weights, pr.frequencyFloor, pr.maxFrequency, collapse = pr.collapse)
    }

    private class Cfg(val name: String, val taps: Boolean, val weights: ChannelWeights) {
        /** What decides the candidate list; one sweep per input serves every configuration that shares it. */
        val gate get() = if (taps) weights.tapNearMiss else -1f
        val tuning get() = AutocorrectTuning.DEFAULT.copy(tapPositionsEnabled = taps, channel = weights)
    }

    private fun score(items: List<Probed>, cfg: Cfg): Outcome {
        val o = Outcome()
        for ((out, p) in items.parallelStream().map { decide(it, cfg) to it }.toList()) {
            when {
                p.item.target != null && out.equals(p.item.target, ignoreCase = true) -> o.ok++
                out.equals(p.item.typed, ignoreCase = true) -> o.left++
                else -> o.wrong++
            }
        }
        return o
    }

    private fun pct(a: Int, b: Int) = String.format("%5.1f", if (b == 0) 0.0 else 100.0 * a / b)

    @Test
    fun measure() {
        val phase = System.getenv("CK_TAP_PHASE") ?: "grid"
        assumeTrue("TSI data missing in $tsiDir", File(tsiDir, "touch_data.csv").exists())
        assumeTrue("word lists missing in $misspellDir", File(misspellDir, "words_alpha.txt").exists())
        val out = File("build/eval/tap-positions").apply { mkdirs() }.resolve("$phase.txt").printWriter()
        fun say(s: String) { println(s); out.println(s); out.flush() }

        val real = realWords("phrase")
        val resampled = resampledWords((System.getenv("CK_TAP_PER_USER") ?: "1500").toInt())
        for ((name, set) in listOf("real" to real, "resampled" to resampled)) {
            val exact = set.count { it.typed == it.target }
            val realWord = set.count { it.typed != it.target && known(it.typed) }
            say("$name: ${set.size} words, typed right ${pct(exact, set.size)}%, slipped into another word ${pct(realWord, set.size)}%, typos ${pct(set.size - exact - realWord, set.size)}%")
        }
        val sets = linkedMapOf(
            "real" to real.filter { it.typed != it.target && !known(it.typed) },
            "resampled" to resampled.filter { it.typed != it.target && !known(it.typed) },
            "spelling" to misspellings(),
            "doubled" to doubledLetters(3000),
            "unknown" to unknownWords(4000),
        )
        val test = phase == "check"
        val split = sets.mapValues { (_, s) -> s.filter { it.dev != test } }
        val probedByGate = HashMap<Float, Map<String, List<Probed>>>()
        fun probed(cfg: Cfg) = probedByGate.getOrPut(cfg.gate) {
            split.mapValues { (_, s) -> s.parallelStream().map { probe(it, cfg.tuning) }.toList() }
        }
        say("split ${if (test) "TEST" else "DEV"}: " + split.entries.joinToString { "${it.key} ${it.value.size}" })
        say(String.format("%-40s | %-19s | %-19s | %-19s | %-19s | %s", "costs", "real fix/left/wrong", "resampled", "spelling", "doubled", "unknown kept"))
        if (phase == "inspect") {
            val cfg = Cfg("taps", true, ChannelWeights())
            val old = Cfg("letters", false, ChannelWeights())
            for ((p, before) in probed(cfg).getValue("real").zip(probed(old).getValue("real"))) {
                val now = decide(p, cfg)
                if (now == p.item.target) continue
                val gated = p.probe?.candidates?.any { it.word == p.item.target }
                say("${p.item.target}\t${p.item.typed}\t$now\twas ${decide(before, old)}\t" +
                    (if (p.item.target !in en.dictionary) "target-not-a-word" else if (p.fixed != null) "early-step" else if (gated == true) "outranked" else "gated-out"))
            }
        }
        for (cfg in configs(phase)) {
            val o = probed(cfg).mapValues { (_, s) -> score(s, cfg) }
            fun three(x: Outcome) = "${pct(x.ok, x.n)} ${pct(x.left, x.n)} ${pct(x.wrong, x.n)}"
            say(String.format("%-40s | %-19s | %-19s | %-19s | %-19s | %s", cfg.name, three(o.getValue("real")), three(o.getValue("resampled")),
                three(o.getValue("spelling")), three(o.getValue("doubled")), pct(o.getValue("unknown").left, o.getValue("unknown").n)))
        }
        out.close()
    }

    private fun configs(phase: String): List<Cfg> {
        val d = ChannelWeights()
        val list = ArrayList<Cfg>()
        for (kappa in listOf(3.0f, 2.5f)) {
            list += Cfg("letters only, max $kappa", false, d.copy(maxCorrectionCost = kappa))
        }
        if (phase == "check") {
            for (kappa in listOf(3.0f, 2.5f)) list += Cfg("taps, max $kappa", true, d.copy(maxCorrectionCost = kappa))
            return list
        }
        for (near in listOf(0f, 0.25f, 0.5f, 0.75f, 1f)) for (base in listOf(0.2f, 0.4f, 0.6f)) for (dist in listOf(0.5f, 0.8f, 1.1f)) for (spell in listOf(0f, 0.3f)) {
            list += Cfg("near $near base $base dist $dist spell $spell", true,
                d.copy(tapNearMiss = near, tapBaseCost = base, tapDistanceCost = dist, tapSpellingCost = spell))
        }
        return list
    }

    companion object {
        private val home = System.getProperty("user.home")
        private val tsiDir = File(System.getenv("CK_TSI_DIR") ?: "$home/.cache/cleverkeys-test/tsi")
        private val misspellDir = File(System.getenv("CK_MISSPELL_DIR") ?: "$home/.cache/cleverkeys-test/misspell")
        private val letters = Regex("^[a-z]+$")
        private lateinit var predictor: WordPredictor
        private lateinit var en: ShippedTapDictionary.Loaded

        @JvmStatic
        @BeforeClass
        fun setUpClass() {
            mockkStatic(Log::class)
            every { Log.d(any(), any()) } returns 0
            every { Log.i(any(), any()) } returns 0
            every { Log.w(any(), any<String>()) } returns 0
            every { Log.e(any(), any()) } returns 0
            every { Log.e(any(), any(), any()) } returns 0
            KeyAdjacency.setLayoutLetters(emptyMap())
            KeyAdjacency.resetLayout()
            en = ShippedTapDictionary.withContractionAliases()
            val config = org.objenesis.ObjenesisStd().newInstance(Config::class.java).apply {
                autocorrect_enabled = true
                autocorrect_min_word_length = Defaults.AUTOCORRECT_MIN_WORD_LENGTH
                autocorrect_char_match_threshold = Defaults.AUTOCORRECT_CHAR_MATCH_THRESHOLD
                autocorrect_max_length_diff = Defaults.AUTOCORRECT_MAX_LENGTH_DIFF
                autocorrect_confidence_min_frequency = Defaults.AUTOCORRECT_MIN_FREQUENCY
                autocorrect_prefix_length = Defaults.AUTOCORRECT_PREFIX_LENGTH
                swipe_debug_detailed_logging = false
            }
            predictor = org.objenesis.ObjenesisStd().newInstance(WordPredictor::class.java)
            fun set(name: String, value: Any?) = WordPredictor::class.java.getDeclaredField(name).apply { isAccessible = true }.set(predictor, value)
            set("dictionary", AtomicReference<MutableMap<String, Int>>(en.dictionary))
            set("prefixIndex", AtomicReference<MutableMap<String, MutableSet<String>>>(en.prefixIndex))
            set("contractionAliases", en.aliases)
            set("customAndUserWords", emptySet<String>())
            set("disabledWords", mutableSetOf<String>())
            set("userWordOriginalCase", ConcurrentHashMap<String, String>())
            set("config", config)
            set("cachedMaxFreqForSize", -1)
            set("secondaryIndex", null)
            set("secondaryLanguageCode", "none")
        }

        @JvmStatic
        @AfterClass
        fun tearDownClass() = unmockkAll()
    }
}
