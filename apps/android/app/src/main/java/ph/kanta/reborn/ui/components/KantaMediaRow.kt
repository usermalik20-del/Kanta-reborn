package ph.kanta.reborn.ui.components

import android.content.Context
import android.graphics.Typeface
import android.text.TextUtils
import android.util.AttributeSet
import android.view.Gravity
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.graphics.toColorInt
import ph.kanta.reborn.R
import ph.kanta.reborn.ui.KantaTheme

/** Song result row with bundled cover art, metadata and a visible reservation action. */
class KantaMediaRow
    @JvmOverloads
    constructor(
        context: Context,
        attrs: AttributeSet? = null,
    ) : LinearLayout(context, attrs) {
        private val density = context.resources.displayMetrics.density

        init {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, (7 * density).toInt(), 0, (7 * density).toInt())
            minimumHeight = (76 * density).toInt()
        }

        fun bind(
            artworkColor: String?,
            title: String,
            artist: String,
            onSing: Runnable?,
        ) {
            bind(0, artworkColor, title, artist, onSing)
        }

        fun bind(
            artworkResource: Int,
            title: String,
            artist: String,
            onSing: Runnable?,
        ) {
            bind(artworkResource, null, title, artist, onSing)
        }

        private fun bind(
            artworkResource: Int,
            artworkColor: String?,
            title: String,
            artist: String,
            onSing: Runnable?,
        ) {
            removeAllViews()
            val artwork =
                ImageView(context).apply {
                    scaleType = ImageView.ScaleType.CENTER_CROP
                    background =
                        KantaTheme.backgroundDrawable(
                            if (artworkColor == null) KantaTheme.SURFACE_ELEVATED else safeColor(artworkColor),
                            10,
                            KantaTheme.BORDER,
                            1,
                            density,
                        )
                    clipToOutline = true
                    if (artworkResource != 0) setImageResource(artworkResource)
                }
            addView(artwork, LayoutParams((64 * density).toInt(), (64 * density).toInt()))

            val metadata =
                LinearLayout(context).apply {
                    orientation = VERTICAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding((10 * density).toInt(), 0, (6 * density).toInt(), 0)
                }
            val titleView =
                TextView(context).apply {
                    text = title
                    textSize = 15f
                    typeface = Typeface.create(null as Typeface?, Typeface.BOLD)
                    setTextColor(KantaTheme.TEXT_PRIMARY)
                    isSingleLine = true
                    ellipsize = TextUtils.TruncateAt.END
                }
            metadata.addView(titleView)
            val artistView =
                TextView(context).apply {
                    text = artist
                    textSize = 13f
                    typeface = null
                    setTextColor(KantaTheme.TEXT_SECONDARY)
                    isSingleLine = true
                    ellipsize = TextUtils.TruncateAt.END
                }
            metadata.addView(artistView)
            addView(metadata, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))

            val sing =
                Button(context).apply {
                    text = context.getString(R.string.label_sing)
                    isAllCaps = false
                    textSize = 13f
                    typeface = Typeface.create(null as Typeface?, Typeface.BOLD)
                    setTextColor(KantaTheme.PRIMARY_CYAN)
                    background =
                        KantaTheme.backgroundDrawable(
                            KantaTheme.SURFACE,
                            11,
                            KantaTheme.PRIMARY_BLUE,
                            1,
                            density,
                        )
                    minimumWidth = (58 * density).toInt()
                    minimumHeight = (42 * density).toInt()
                    setOnClickListener { onSing?.run() }
                }
            addView(sing)
        }

        private fun safeColor(hex: String): Int =
            try {
                hex.toColorInt()
            } catch (_: Exception) {
                KantaTheme.BORDER
            }
    }
