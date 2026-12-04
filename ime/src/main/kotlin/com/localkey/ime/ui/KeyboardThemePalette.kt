package com.localkey.ime.ui

import android.graphics.Color
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.graphics.drawable.StateListDrawable
import com.localkey.storage.ime.KeyboardTheme

data class KeyboardThemePalette(
    val theme: KeyboardTheme,
    val background: Int,
    val topBarBg: Int,
    val keyBg: Int,
    val keyPressedBg: Int,
    val keyLipColor: Int,
    val modKeyBg: Int,
    val modKeyPressedBg: Int,
    val accentBg: Int,
    val accentPressedBg: Int,
    val textColor: Int,
    val mutedTextColor: Int,
    val dividerColor: Int,
    val popupBg: Int,
    val drawKeyBoxes: Boolean
) {
    fun keyDrawable(
        isModifier: Boolean,
        isAccent: Boolean,
        radiusPx: Float,
        lipPx: Int,
        pillCorners: Boolean = false
    ): Drawable {
        if (!drawKeyBoxes && !isModifier && !isAccent) {
            return stateDrawable(
                normal = Color.TRANSPARENT,
                pressed = keyPressedBg,
                lip = Color.TRANSPARENT,
                radiusPx = radiusPx,
                lipPx = 0
            )
        }
        val effectiveRadius = if (pillCorners) 999f else radiusPx
        val normal = when {
            isAccent -> accentBg
            isModifier -> modKeyBg
            else -> keyBg
        }
        val pressed = when {
            isAccent -> accentPressedBg
            isModifier -> modKeyPressedBg
            else -> keyPressedBg
        }
        val lip = if (drawKeyBoxes) keyLipColor else Color.TRANSPARENT
        return stateDrawable(normal, pressed, lip, effectiveRadius, if (drawKeyBoxes) lipPx else 0)
    }

    private fun stateDrawable(
        normal: Int,
        pressed: Int,
        lip: Int,
        radiusPx: Float,
        lipPx: Int
    ): StateListDrawable {
        val normalDrawable = layeredKey(normal, lip, radiusPx, lipPx)
        val pressedDrawable = layeredKey(pressed, lip, radiusPx, 0)
        return StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_pressed), pressedDrawable)
            addState(intArrayOf(), normalDrawable)
        }
    }

    private fun layeredKey(fill: Int, lip: Int, radiusPx: Float, lipPx: Int): Drawable {
        if (lipPx <= 0 || lip == Color.TRANSPARENT) {
            return GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                setColor(fill)
                cornerRadius = radiusPx
            }
        }
        val bottomLip = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            setColor(lip)
            cornerRadius = radiusPx
        }
        val topFace = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            setColor(fill)
            cornerRadius = radiusPx
        }
        return LayerDrawable(arrayOf(bottomLip, topFace)).apply {
            setLayerInset(1, 0, 0, 0, lipPx)
        }
    }

    companion object {
        fun forTheme(theme: KeyboardTheme): KeyboardThemePalette = when (theme) {
            KeyboardTheme.MATERIAL_OBSIDIAN -> KeyboardThemePalette(
                theme = theme,
                background = Color.parseColor("#12141A"),
                topBarBg = Color.parseColor("#171A22"),
                keyBg = Color.parseColor("#2A2F3B"),
                keyPressedBg = Color.parseColor("#3D4454"),
                keyLipColor = Color.parseColor("#0B0D11"),
                modKeyBg = Color.parseColor("#1E222C"),
                modKeyPressedBg = Color.parseColor("#2E3442"),
                accentBg = Color.parseColor("#3B6FF5"),
                accentPressedBg = Color.parseColor("#5483FA"),
                textColor = Color.parseColor("#F2F4F8"),
                mutedTextColor = Color.parseColor("#9BA3B4"),
                dividerColor = Color.parseColor("#2E3440"),
                popupBg = Color.parseColor("#353C4B"),
                drawKeyBoxes = true
            )
            KeyboardTheme.AMOLED_BLACK -> KeyboardThemePalette(
                theme = theme,
                background = Color.parseColor("#000000"),
                topBarBg = Color.parseColor("#08090C"),
                keyBg = Color.parseColor("#181B22"),
                keyPressedBg = Color.parseColor("#2A2F3B"),
                keyLipColor = Color.parseColor("#0A0B0E"),
                modKeyBg = Color.parseColor("#111318"),
                modKeyPressedBg = Color.parseColor("#222630"),
                accentBg = Color.parseColor("#4B7BFF"),
                accentPressedBg = Color.parseColor("#668FFF"),
                textColor = Color.parseColor("#FFFFFF"),
                mutedTextColor = Color.parseColor("#8D95A5"),
                dividerColor = Color.parseColor("#1E222B"),
                popupBg = Color.parseColor("#242934"),
                drawKeyBoxes = true
            )
            KeyboardTheme.MINIMAL_BORDERLESS -> KeyboardThemePalette(
                theme = theme,
                background = Color.parseColor("#0E1015"),
                topBarBg = Color.parseColor("#14171F"),
                keyBg = Color.TRANSPARENT,
                keyPressedBg = Color.parseColor("#262B36"),
                keyLipColor = Color.TRANSPARENT,
                modKeyBg = Color.parseColor("#1B1F28"),
                modKeyPressedBg = Color.parseColor("#2B313F"),
                accentBg = Color.parseColor("#3B6FF5"),
                accentPressedBg = Color.parseColor("#5483FA"),
                textColor = Color.parseColor("#F5F7FA"),
                mutedTextColor = Color.parseColor("#8E97A8"),
                dividerColor = Color.parseColor("#242935"),
                popupBg = Color.parseColor("#2A303D"),
                drawKeyBoxes = false
            )
        }
    }
}
