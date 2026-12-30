# Autocorrect that knows where you tapped

Date: 2026-12-24. Scope: tap-typing space-bar autocorrect (`WordPredictor.autoCorrect`, channel
ranking), English on the shipped `en_enhanced.bin`, QWERTY. Behaviour: `docs/specs/autocorrect-ranking.md` §4.3.
Harness: `src/test/kotlin/tribixbite/cleverkeys/autocorrect/TapPositionEval.kt`.

## 1. Question and answer

Autocorrect knew which key a tap hit and nothing about where on it. Swipe typing already works from
positions. Does the position of each tap make tap autocorrect better, without a trained model?

Yes. On real typing by eight people who were not used to choose the numbers, for words that were
mistyped into something that is not a word:

| | fixed | left as typed | changed to a wrong word |
|---|---|---|---|
| which key only (before) | 83.3 % | 2.6 % | 14.1 % |
| **with tap positions** | **94.5 %** | 0.7 % | **4.8 %** |

Spelling mistakes are fixed about as often as before (74.8 → 73.8 %), and slightly fewer of them become
a wrong word (18.1 → 17.3 %). Correct words the dictionary lacks are left alone more often (51 → 58 %).

## 2. Data

- **Real taps:** Google Research's
  [Tap Typing with Touch Sensing Images](https://github.com/google-research-datasets/tap-typing-with-touch-sensing-images)
  dataset (Lertvittayakumjorn et al., UIST 2024, CC BY 4.0): 43,735 taps by 16 people copying phrases
  on a Pixel 6 Pro with Gboard, autocorrect off, each tap labelled with the key the person meant. Not
  in this repository; the harness reads a local copy.
- **Spelling mistakes:** Birkbeck `wikipedia.dat` and `aspell.dat`. **Unknown words:** `words_alpha.txt`
  words of 3–12 letters that the dictionary lacks. Both as in `2026-10-18-channel-autocorrect-ranking.md`.

What the taps look like, relative to the centre of the key that was meant: they scatter by about 0.25
of a key sideways and 0.16 of a row vertically. On those keys (135 × 206 px) that is 34 and 33 px, so
a finger misses equally far in both directions; hence one length unit for both, the narrower side of a
key. 5.9 % of letters hit the wrong key (2.2 % for the best typist, 15.7 % for the worst).

Input sets:

| Set | What it is |
|---|---|
| real | every phrase word as first typed: the earliest tap for each letter, so slips the person then backspaced still count |
| resampled | common dictionary words, each letter tapped with one person's own recorded misses for that key |
| spelling | the misspelling pairs, each wrong letter pressed on purpose (recorded scatter, kept to taps that hit the key) |
| doubled | dictionary words with one letter pressed twice in the same place |
| unknown | the unknown words typed correctly; the right answer is no correction |

"real" and "resampled" keep the inputs that are not themselves words. Of all real words, 76.1 % were
typed right, 18.9 % became a non-word and 5.0 % became another real word. Autocorrect never changes the
last group, with or without positions.

People with even ids (and words by hash) are DEV, odd ids are TEST. Numbers were chosen on DEV; TEST
was run once, on the final choice.

## 3. Rule

For typed letter `a`, candidate letter `b` and a tap at a known place:

```
excess(b) = d²(tap, b) − d²(tap, a), at least 0        in widths of a key
cost(b)   = min(base + dist · excess(b), letter cost(a, b) + spell)
```

This is the shape Gboard describes (`min(spatial, substitution)`,
[arXiv 2209.11311](https://arxiv.org/html/2209.11311v1)). The second term matters here: without it,
`seperate` (E for A, two keys apart, pressed squarely) could not be corrected.

Pricing alone took DEV "real" from 79.3 to about 85 %. Of the misses left, 52 % never reached the
ranking and 16 % were settled by an earlier step, so positions are used there as well:

- the same-length gate allows two wrong letters and needs half to match, which rules out `rge` for
  `the`. A letter within `near` of being hit now counts as a match;
- the repeated-letter step turned `goos` into `gos`. Its word now has to survive the ranking.

## 4. Choice on DEV

90 combinations: near {0, 0.25, 0.5, 0.75, 1}, base {0.2, 0.4, 0.6}, dist {0.5, 0.8, 1.1}, spell {0, 0.3}.
Fixed / left / wrong, in %:

| | real | resampled | spelling | doubled fixed | unknown kept |
|---|---|---|---|---|---|
| which key only | 79.3 / 3.6 / 17.2 | 85.1 / 3.3 / 11.6 | 74.4 / 7.7 / 17.9 | 100.0 | 53.7 |
| near 0.5, base 0.2, dist 0.5, spell 0 (most typos fixed) | 94.7 / 0.1 / 5.1 | 98.1 / 0.1 / 1.8 | 72.3 / 7.0 / 20.7 | 97.1 | 51.2 |
| **near 0.5, base 0.2, dist 1.1, spell 0.3 (chosen)** | 93.5 / 0.6 / 6.0 | 96.8 / 0.2 / 3.0 | 73.6 / 9.4 / 17.0 | 99.0 | 59.8 |
| near 0.5, base 0.6, dist 1.1, spell 0.3 (most cautious) | 87.4 / 1.8 / 10.8 | 93.1 / 1.4 / 5.4 | 74.0 / 9.8 / 16.1 | 99.7 | 61.6 |

Among the rows that turn no more spelling mistakes and no more unknown words into something wrong
than before, the chosen one fixes the most real typos, within 0.1 point: `near` above 0.5 adds that much
and lets more words through the gate.

## 5. TEST (one run)

| | real | resampled | spelling | doubled fixed | unknown kept |
|---|---|---|---|---|---|
| which key only | 83.3 / 2.6 / 14.1 | 92.5 / 1.1 / 6.4 | 74.8 / 7.0 / 18.1 | 100.0 | 51.4 |
| which key only, κ 2.5 | 82.5 / 3.8 / 13.7 | 92.3 / 1.5 / 6.2 | 70.3 / 14.3 / 15.4 | 100.0 | 76.5 |
| **tap positions** | **94.5 / 0.7 / 4.8** | 98.5 / 0.0 / 1.4 | 73.8 / 8.9 / 17.3 | 99.3 | 58.2 |
| tap positions, κ 2.5 | 94.2 / 1.0 / 4.8 | 98.5 / 0.1 / 1.4 | 67.8 / 16.6 / 15.6 | 99.3 | 76.3 |

Inputs: real 582, resampled 2,051, spelling 1,351, doubled 1,469, unknown 1,980.

κ is "Maximum Correction Distance" (default 3.0). At 2.5 it protects many more unknown words. With
positions that costs almost no typos, since near misses are cheap, but it leaves more spelling mistakes
uncorrected.

## 6. Limits

- One phone, one keyboard size, upright, English, people asked to type fast with no key feedback. No
  recorded taps from a split keyboard, an unfolded screen or landscape.
- The DEV and TEST people used the same phrases. The split tests the choice of numbers, not new text.
- Words that became other real words (5.0 % of words, now about four fifths of what is still
  wrong after the space bar) need the sentence, not the tap.
- One person's habits (someone who always taps a little low) are not learned. The average offsets here
  are small: up to 0.14 of a key sideways and 0.12 of a row.
- Unknown words are measured on a list of rare English words, not on names or slang.
