package com.localkey.ime.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.graphics.ColorUtils
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.localkey.ime.R
import com.localkey.ime.layout.EmojiCatalog
import com.localkey.ime.layout.EmojiSection

/**
 * Modern Material-3 Emoji Sheet:
 *  - Pill-shaped keyword search bar at top
 *  - Continuous "All Emojis" section with inline category headers + individual category tabs
 *  - Bottom thumb dock with ABC, monochrome vector category tabs + active underline pill, and Backspace
 */
@SuppressLint("ViewConstructor")
class EmojiSheetView(
    context: Context,
    private val palette: KeyboardThemePalette,
    private val recentEmojis: List<String>,
    private val activeCategoryId: String,
    private val onSelectCategory: (String) -> Unit,
    private val onEmojiClick: (String) -> Unit,
    private val onBackToAbc: () -> Unit,
    private val onOpenSearch: () -> Unit,
    private val onBackspace: () -> Unit
) : LinearLayout(context) {

    private sealed class GridRow {
        data class Header(val title: String) : GridRow()
        data class Emoji(val glyph: String) : GridRow()
    }

    private val uiTypeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)

    init {
        orientation = VERTICAL
        setBackgroundColor(palette.background)

        val recentSection = EmojiSection(
            id = RECENT_ID,
            tabIcon = "🕒",
            title = "Recent",
            items = recentEmojis.map { com.localkey.ime.layout.EmojiEntry(it, "recent") }
        )
        val sections = listOf(recentSection, EmojiCatalog.allSection) + EmojiCatalog.categories
        val currentSection = sections.firstOrNull { it.id == activeCategoryId } ?: EmojiCatalog.allSection

        // 1. Sleek search capsule bar
        val searchCapsule = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                setColor(palette.surfaceCardBg)
                setStroke(dp(1), ColorUtils.setAlphaComponent(palette.dividerColor, 155))
                cornerRadius = 999f
            }
            setPadding(dp(12), 0, dp(12), 0)
            setOnClickListener {
                performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                onOpenSearch()
            }
        }
        searchCapsule.addView(
            ImageView(context).apply {
                setImageResource(R.drawable.ic_search)
                setColorFilter(palette.mutedTextColor)
                scaleType = ImageView.ScaleType.CENTER_INSIDE
            },
            LayoutParams(dp(16), dp(16)).apply { setMargins(0, 0, dp(8), 0) }
        )
        searchCapsule.addView(
            TextView(context).apply {
                text = "Search ${EmojiCatalog.totalCount()} emojis..."
                setTextColor(palette.mutedTextColor)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                typeface = Typeface.create("sans-serif", Typeface.NORMAL)
            },
            LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)
        )
        addView(
            searchCapsule,
            LayoutParams(LayoutParams.MATCH_PARENT, dp(34)).apply {
                setMargins(dp(6), dp(2), dp(6), dp(5))
            }
        )

        // 2. Top label (single category title or All Emojis header)
        if (currentSection.id != EmojiCatalog.ALL_ID) {
            addView(
                TextView(context).apply {
                    text = currentSection.title.uppercase()
                    setTextColor(palette.mutedTextColor)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
                    typeface = uiTypeface
                    letterSpacing = 0.08f
                    setPadding(dp(10), 0, dp(10), dp(4))
                }
            )
        }

        // 3. Build unified grid rows (grouped section headers when All Emojis is active)
        val gridRows: List<GridRow> = if (currentSection.id == EmojiCatalog.ALL_ID) {
            buildList {
                if (recentSection.items.isNotEmpty()) {
                    add(GridRow.Header("RECENTLY USED"))
                    recentSection.items.forEach { add(GridRow.Emoji(it.glyph)) }
                }
                EmojiCatalog.categories.forEach { cat ->
                    add(GridRow.Header(cat.title.uppercase()))
                    cat.items.forEach { add(GridRow.Emoji(it.glyph)) }
                }
            }
        } else {
            currentSection.items.map { GridRow.Emoji(it.glyph) }
        }

        val gridLayoutManager = GridLayoutManager(context, 7).apply {
            spanSizeLookup = object : GridLayoutManager.SpanSizeLookup() {
                override fun getSpanSize(position: Int): Int =
                    if (gridRows.getOrNull(position) is GridRow.Header) 7 else 1
            }
        }

        val gridHeightDp = if (currentSection.id == EmojiCatalog.ALL_ID) 190 else 172
        val recycler = RecyclerView(context).apply {
            layoutManager = gridLayoutManager
            adapter = EmojiGridAdapter(
                rows = gridRows,
                headerColor = palette.mutedTextColor,
                headerTypeface = uiTypeface,
                pressedColor = palette.keyPressedBg
            ) { emoji ->
                performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                onEmojiClick(emoji)
            }
            setHasFixedSize(true)
            overScrollMode = OVER_SCROLL_IF_CONTENT_SCROLLS
            setPadding(dp(2), 0, dp(2), 0)
        }
        addView(recycler, LayoutParams(LayoutParams.MATCH_PARENT, dp(gridHeightDp)))

        // 4. Subtle top hairline above bottom dock
        addView(
            View(context).apply {
                setBackgroundColor(ColorUtils.setAlphaComponent(palette.dividerColor, 140))
            },
            LayoutParams(LayoutParams.MATCH_PARENT, dp(1)).apply {
                setMargins(dp(6), dp(2), dp(6), 0)
            }
        )

        // 5. Bottom Thumb Dock: ABC | Monochrome Vector Categories (with All) | Backspace
        val bottomDock = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(4), dp(4), dp(4), dp(2))
        }

        bottomDock.addView(
            TextView(context).apply {
                text = "ABC"
                setTextColor(palette.textColor)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                typeface = uiTypeface
                gravity = Gravity.CENTER
                background = roundedDrawable(palette.modKeyBg, 999f)
                setOnClickListener {
                    performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                    onBackToAbc()
                }
            },
            LayoutParams(dp(44), dp(34)).apply { setMargins(0, 0, dp(3), 0) }
        )

        sections.forEach { section ->
            val selected = section.id == currentSection.id
            val tabCell = FrameLayout(context).apply {
                if (selected) {
                    background = roundedDrawable(
                        ColorUtils.setAlphaComponent(palette.accentContainerBg, 175),
                        dp(9).toFloat()
                    )
                }
                setOnClickListener {
                    performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                    onSelectCategory(section.id)
                }
            }
            val iconView = ImageView(context).apply {
                setImageResource(iconForCategory(section.id))
                setColorFilter(if (selected) palette.accentHighlight else palette.mutedTextColor)
                alpha = if (selected) 1.0f else 0.8f
                scaleType = ImageView.ScaleType.CENTER_INSIDE
            }
            tabCell.addView(
                iconView,
                FrameLayout.LayoutParams(dp(18), dp(18), Gravity.CENTER)
            )
            if (selected) {
                val indicator = View(context).apply {
                    background = roundedDrawable(palette.accentHighlight, 999f)
                }
                tabCell.addView(
                    indicator,
                    FrameLayout.LayoutParams(dp(14), dp(2)).apply {
                        gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
                        bottomMargin = dp(2)
                    }
                )
            }
            bottomDock.addView(tabCell, LayoutParams(0, dp(34), 1f))
        }

        bottomDock.addView(
            ImageView(context).apply {
                setImageResource(R.drawable.ic_backspace)
                setColorFilter(palette.textColor)
                scaleType = ImageView.ScaleType.CENTER_INSIDE
                setPadding(dp(9), dp(7), dp(9), dp(7))
                background = roundedDrawable(palette.modKeyBg, 999f)
                setOnClickListener {
                    performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                    onBackspace()
                }
            },
            LayoutParams(dp(42), dp(34)).apply { setMargins(dp(3), 0, 0, 0) }
        )

        addView(bottomDock, LayoutParams(LayoutParams.MATCH_PARENT, dp(42)))
    }

    private fun iconForCategory(id: String): Int = when (id) {
        RECENT_ID -> R.drawable.ic_emoji_recent
        EmojiCatalog.ALL_ID -> R.drawable.ic_emoji_all
        "smileys" -> R.drawable.ic_emoji
        "people" -> R.drawable.ic_emoji_people
        "nature" -> R.drawable.ic_emoji_nature
        "food" -> R.drawable.ic_emoji_food
        "travel" -> R.drawable.ic_emoji_travel
        "objects" -> R.drawable.ic_emoji_objects
        "symbols" -> R.drawable.ic_emoji_symbols
        else -> R.drawable.ic_emoji
    }

    private fun roundedDrawable(color: Int, radiusPx: Float): GradientDrawable =
        GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            setColor(color)
            cornerRadius = radiusPx
        }

    private fun dp(value: Int): Int =
        TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            resources.displayMetrics
        ).toInt()

    companion object {
        const val RECENT_ID = "recent"

        fun createHorizontalSearchStrip(
            context: Context,
            palette: KeyboardThemePalette,
            results: List<String>,
            onEmojiClick: (String) -> Unit
        ): RecyclerView = RecyclerView(context).apply {
            layoutManager = LinearLayoutManager(context, LinearLayoutManager.HORIZONTAL, false)
            adapter = EmojiHorizontalAdapter(results, palette.keyPressedBg) { emoji ->
                performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                onEmojiClick(emoji)
            }
        }
    }

    private class EmojiGridAdapter(
        private val rows: List<GridRow>,
        private val headerColor: Int,
        private val headerTypeface: Typeface,
        private val pressedColor: Int,
        private val onClick: (String) -> Unit
    ) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

        class HeaderHolder(val tv: TextView) : RecyclerView.ViewHolder(tv)
        class EmojiHolder(val tv: TextView) : RecyclerView.ViewHolder(tv)

        override fun getItemViewType(position: Int): Int =
            if (rows[position] is GridRow.Header) TYPE_HEADER else TYPE_EMOJI

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
            val dm = parent.resources.displayMetrics
            if (viewType == TYPE_HEADER) {
                val tv = TextView(parent.context).apply {
                    setTextColor(headerColor)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
                    typeface = headerTypeface
                    letterSpacing = 0.08f
                    val padH = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 8f, dm).toInt()
                    val padTop = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 8f, dm).toInt()
                    val padBot = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 3f, dm).toInt()
                    setPadding(padH, padTop, padH, padBot)
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    )
                }
                return HeaderHolder(tv)
            }

            val radiusPx = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 12f, dm)
            val pad = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 6f, dm).toInt()
            val tv = TextView(parent.context).apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 26.5f)
                gravity = Gravity.CENTER
                includeFontPadding = false
                background = StateListDrawable().apply {
                    addState(
                        intArrayOf(android.R.attr.state_pressed),
                        GradientDrawable().apply {
                            shape = GradientDrawable.RECTANGLE
                            setColor(pressedColor)
                            cornerRadius = radiusPx
                        }
                    )
                    addState(
                        intArrayOf(),
                        GradientDrawable().apply {
                            shape = GradientDrawable.RECTANGLE
                            setColor(Color.TRANSPARENT)
                        }
                    )
                }
                setPadding(0, pad, 0, pad)
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
            }
            return EmojiHolder(tv)
        }

        override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
            when (val row = rows[position]) {
                is GridRow.Header -> (holder as HeaderHolder).tv.text = row.title
                is GridRow.Emoji -> {
                    val h = holder as EmojiHolder
                    h.tv.text = row.glyph
                    h.tv.setOnClickListener { onClick(row.glyph) }
                }
            }
        }

        override fun getItemCount(): Int = rows.size

        companion object {
            private const val TYPE_HEADER = 0
            private const val TYPE_EMOJI = 1
        }
    }

    private class EmojiHorizontalAdapter(
        private val items: List<String>,
        private val pressedColor: Int,
        private val onClick: (String) -> Unit
    ) : RecyclerView.Adapter<EmojiHorizontalAdapter.Holder>() {

        class Holder(val tv: TextView) : RecyclerView.ViewHolder(tv)

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
            val radiusPx = TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, 10f, parent.resources.displayMetrics
            )
            val tv = TextView(parent.context).apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 24f)
                gravity = Gravity.CENTER
                background = StateListDrawable().apply {
                    addState(
                        intArrayOf(android.R.attr.state_pressed),
                        GradientDrawable().apply {
                            shape = GradientDrawable.RECTANGLE
                            setColor(pressedColor)
                            cornerRadius = radiusPx
                        }
                    )
                    addState(
                        intArrayOf(),
                        GradientDrawable().apply {
                            shape = GradientDrawable.RECTANGLE
                            setColor(Color.TRANSPARENT)
                        }
                    )
                }
                val padH = TypedValue.applyDimension(
                    TypedValue.COMPLEX_UNIT_DIP, 10f, parent.resources.displayMetrics
                ).toInt()
                setPadding(padH, 0, padH, 0)
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
            }
            return Holder(tv)
        }

        override fun onBindViewHolder(holder: Holder, position: Int) {
            val glyph = items[position]
            holder.tv.text = glyph
            holder.tv.setOnClickListener { onClick(glyph) }
        }

        override fun getItemCount(): Int = items.size
    }
}
