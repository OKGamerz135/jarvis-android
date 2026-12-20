package dev.jarvis.assistant.ui.theme

import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import dev.jarvis.assistant.R

/**
 * T-14. The app's typeface is Inter (Regular, Medium, SemiBold), bundled in res/font so it never depends on the phone's font.
 * Inter is licensed under the SIL Open Font License 1.1 (copyright The Inter Project Authors, github.com/rsms/inter). The full
 * licence text is res/raw/inter_license.txt and is shown on the Help screen. Code blocks keep the monospace family.
 */
object JarvisFonts {
    const val NAME = "Inter"
    const val LICENSE_NAME = "SIL Open Font License 1.1"
    const val COPYRIGHT = "Copyright (c) 2016 The Inter Project Authors (https://github.com/rsms/inter)"

    val family: FontFamily = FontFamily(
        Font(R.font.inter_regular, FontWeight.Normal),
        Font(R.font.inter_medium, FontWeight.Medium),
        Font(R.font.inter_semibold, FontWeight.SemiBold),
    )
}
