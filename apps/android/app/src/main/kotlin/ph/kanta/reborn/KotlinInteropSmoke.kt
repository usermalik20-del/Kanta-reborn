package ph.kanta.reborn

import android.graphics.drawable.Drawable
import ph.kanta.reborn.ui.KantaLiquidGlass

/** Minimal Kotlin-to-Java interop seam for the Kotlin-first toolchain. */
internal object KotlinInteropSmoke {
    fun glassCard(density: Float): Drawable = KantaLiquidGlass.heroCard(density)
}
