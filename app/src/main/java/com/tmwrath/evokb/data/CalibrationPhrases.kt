package com.tmwrath.evokb.data

/**
 * Pangrams used for calibration — each covers most or all alphabet letters so every
 * key gets at least one tap sample during a single pass.
 */
object CalibrationPhrases {
    val PHRASES = listOf(
        "the quick brown fox jumps over the lazy dog",
        "pack my box with five dozen liquor jugs",
        "how vexingly quick daft zebras jump",
        "the five boxing wizards jump quickly"
    )
}
