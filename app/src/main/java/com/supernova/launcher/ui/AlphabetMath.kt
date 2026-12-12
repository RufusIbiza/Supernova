package com.supernova.launcher.ui

import kotlin.math.abs
import kotlin.math.exp

// The drawer's letter column (AlphabetScrollerView), apart from the view:
// which letters it shows, where each one takes the list, which one is
// under the finger, and how far each rides out with the wave.
internal object AlphabetMath {

    const val NUMBERS = "#"

    // How many letters either side of the finger the wave reaches, and how
    // wide its swell is.
    private const val WAVE_REACH = 4f
    private const val WAVE_SPREAD = 1.6f
    // Keeps the last letter's place inside it.
    private const val END_MARGIN = 0.001f

    // "#", then the alphabet, then any letter the list has that the alphabet
    // hasn't (a name in another script): only those the list has apps
    // under, in the alphabet's order. Upside down
    // for a list sorted Z to A, so the column runs the way the list does.
    fun letters(alphabet: List<String>, sections: List<String>): List<String> {
        val letters = mutableListOf(NUMBERS)
        alphabet.filterTo(letters) { it != NUMBERS }
        sections.filterTo(letters) { it !in letters }
        // Only the letters the list has apps under.
        letters.retainAll(sections.toSet())
        val first = letters.indexOf(sections.firstOrNull())
        val last = letters.indexOf(sections.lastOrNull())
        return if (first > last) letters.asReversed().toList() else letters
    }

    // For each letter, the section it takes the list to: its own, else the
    // next one down the column the list has, else the last before it; -1
    // for every letter when the list has no sections.
    fun targets(letters: List<String>, sections: List<String>): IntArray {
        val own = IntArray(letters.size) { sections.indexOf(letters[it]) }
        return IntArray(letters.size) { index ->
            val below = (index until letters.size).firstOrNull { own[it] >= 0 }
            val above = (index downTo 0).firstOrNull { own[it] >= 0 }
            (below ?: above)?.let { own[it] } ?: -1
        }
    }

    // Where along the column (in letters, 0 at the first's top) `y` is, on
    // a column from `top` to `bottom` holding `count` letters.
    fun position(y: Float, top: Float, bottom: Float, count: Int): Float {
        if (count <= 0 || bottom <= top) return 0f
        return ((y - top) / (bottom - top) * count).coerceIn(0f, count - END_MARGIN)
    }

    // The column's top and bottom: `fraction` of the screen's height, kept
    // on the track (the list's height, less its padding) and centred on it.
    fun column(trackTop: Float, trackBottom: Float, screen: Float, fraction: Float): FloatArray {
        val track = (trackBottom - trackTop).coerceAtLeast(0f)
        val height = (screen * fraction).coerceIn(0f, track)
        val top = trackTop + (track - height) / 2f
        return floatArrayOf(top, top + height)
    }

    // How far (0 to 1) a letter `distance` letters from the finger rides
    // out of the column: all the way under it, easing off either side.
    fun wave(distance: Float): Float {
        if (abs(distance) >= WAVE_REACH) return 0f
        return exp(-(distance * distance) / (2 * WAVE_SPREAD * WAVE_SPREAD))
    }
}
