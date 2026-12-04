package com.localkey.ime.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.localkey.ime.R
import com.localkey.ime.layout.EmojiCatalog
import com.localkey.ime.layout.EmojiSection

/**
 * 120 Hz RecyclerView emoji picker with 8 categories (Recent + 7 Unicode groups)
 * and trigger for live offline emoji keyword search.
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

    init {
        orientation = VERTICAL
        setBackgroundColor(palette.background)

        val tabBar = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(2), dp(2), dp(2), dp(4))
        }

        tabBar.addView(
            textTab("ABC", active = false, onClick = onBackToAbc),
            LayoutParams(dp(46), dp(34)).apply { setMargins(dp(2), 0, dp(2), 0) }
        )

        tabBar.addView(
            iconTab(R.drawable.ic_search, onClick = onOpenSearch),
            LayoutParams(dp(36), dp(34)).apply { setMargins(dp(2), 0, dp(2), 0) }
        )

        val recentSection = EmojiSection(
            id = RECENT_ID,
            tabIcon = "🕒",
            title = "Recent",
            items = recentEmojis.map { com.localkey.ime.layout.EmojiEntry(it, "recent") }
        )
        val sections = listOf(recentSection) + EmojiCatalog.categories

        sections.forEach { section ->
            val selected = section.id == activeCategoryId
            tabBar.addView(
                textTab(section.tabIcon, active = selected) { onSelectCategory(section.id) },
                LayoutParams(0, dp(34), 1f).apply { setMargins(dp(1), 0, dp(1), 0) }
            )
        }

        tabBar.addView(
            iconTab(R.drawable.ic_backspace, onClick = onBackspace),
            LayoutParams(dp(42), dp(34)).apply { setMargins(dp(2), 0, dp(2), 0) }
        )
        addView(tabBar)

        val currentSection = sections.firstOrNull { it.id == activeCategoryId } ?: sections[1]
        val recycler = RecyclerView(context).apply {
            layoutManager = GridLayoutManager(context, 8)
            adapter = EmojiGridAdapter(currentSection.items.map { it.glyph }) { emoji ->
                performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                onEmojiClick(emoji)
            }
            setHasFixedSize(true)
            overScrollMode = OVER_SCROLL_IF_CONTENT_SCROLLS
        }
        addView(recycler, LayoutParams(LayoutParams.MATCH_PARENT, dp(196)))
    }

    private fun textTab(label: String, active: Boolean, onClick: () -> Unit): TextView =
        TextView(context).apply {
            text = label
            setTextColor(palette.textColor)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, if (label == "ABC") 12f else 16f)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                setColor(if (active) palette.accentBg else palette.modKeyBg)
                cornerRadius = dp(8).toFloat()
            }
            setOnClickListener {
                performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                onClick()
            }
        }

    private fun iconTab(resId: Int, onClick: () -> Unit): ImageView =
        ImageView(context).apply {
            setImageResource(resId)
            setColorFilter(palette.textColor)
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            setPadding(dp(8), dp(7), dp(8), dp(7))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                setColor(palette.modKeyBg)
                cornerRadius = dp(8).toFloat()
            }
            setOnClickListener {
                performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                onClick()
            }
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
            adapter = EmojiHorizontalAdapter(results) { emoji ->
                performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                onEmojiClick(emoji)
            }
        }
    }

    private class EmojiGridAdapter(
        private val items: List<String>,
        private val onClick: (String) -> Unit
    ) : RecyclerView.Adapter<EmojiGridAdapter.Holder>() {

        class Holder(val tv: TextView) : RecyclerView.ViewHolder(tv)

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
            val tv = TextView(parent.context).apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 24f)
                gravity = Gravity.CENTER
                val pad = TypedValue.applyDimension(
                    TypedValue.COMPLEX_UNIT_DIP, 6f, parent.resources.displayMetrics
                ).toInt()
                setPadding(0, pad, 0, pad)
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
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

    private class EmojiHorizontalAdapter(
        private val items: List<String>,
        private val onClick: (String) -> Unit
    ) : RecyclerView.Adapter<EmojiHorizontalAdapter.Holder>() {

        class Holder(val tv: TextView) : RecyclerView.ViewHolder(tv)

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
            val tv = TextView(parent.context).apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 24f)
                gravity = Gravity.CENTER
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
