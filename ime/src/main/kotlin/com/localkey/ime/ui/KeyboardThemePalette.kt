package com.localkey.ime.ui

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.graphics.drawable.StateListDrawable
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import com.localkey.storage.ime.KeyboardTheme

data class KeyboardThemePalette(
    val theme: KeyboardTheme,
    val background: Int,
    val topBarBg: Int,
    val surfaceCardBg: Int,
    val keyBg: Int,
    val keyPressedBg: Int,
    val keyLipColor: Int,
    val modKeyBg: Int,
    val modKeyPressedBg: Int,
    val accentBg: Int,
    val accentPressedBg: Int,
    val accentOnColor: Int,
    val accentContainerBg: Int,
    val accentHighlight: Int,
    val textColor: Int,
    val mutedTextColor: Int,
    val dividerColor: Int,
    val popupBg: Int,
    val drawKeyBoxes: Boolean,
    val successColor: Int = 0xFF6EE7B7.toInt(),
    val dangerColor: Int = 0xFFF87171.toInt(),
    val whiteBgContrast: Boolean = false
) {
    val isGlassTheme: Boolean
        get() = theme == KeyboardTheme.LIQUID_GLASS

    fun keyDrawable(
        isModifier: Boolean,
        isAccent: Boolean,
        radiusPx: Float,
        lipPx: Int,
        pillCorners: Boolean = false,
        isCardSurface: Boolean = false
    ): Drawable {
        if (isGlassTheme) {
            val softRadius = maxOf(radiusPx, lipPx * 15f)
            return LiquidGlassKeyDrawable(
                cornerRadiusPx = softRadius,
                isModifier = isModifier,
                isAccent = isAccent,
                isCardSurface = isCardSurface,
                pillCorners = pillCorners,
                accentColor = accentBg,
                strokeWidthPx = maxOf(lipPx * 1.35f, 2.2f),
                whiteBgContrast = whiteBgContrast
            )
        }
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
        if (isGlassTheme) {
            return GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                setColor(fill)
                setStroke(maxOf(lipPx, 1), Color.argb(66, 224, 238, 255))
                cornerRadius = radiusPx
            }
        }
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
        fun forTheme(
            theme: KeyboardTheme,
            context: Context? = null,
            whiteBgContrast: Boolean = false
        ): KeyboardThemePalette = when (theme) {
            KeyboardTheme.DYNAMIC_MATERIAL_YOU -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && context != null) {
                    buildDynamicMaterialYou(context)
                } else {
                    obsidianGraphite(KeyboardTheme.DYNAMIC_MATERIAL_YOU)
                }
            }
            KeyboardTheme.LIQUID_GLASS -> if (whiteBgContrast) {
                KeyboardThemePalette(
                    theme = theme,
                    background = 0x20101014,
                    topBarBg = 0x00000000,
                    surfaceCardBg = 0x7A14161E,
                    keyBg = 0x5814161E,
                    keyPressedBg = 0x82222633.toInt(),
                    keyLipColor = 0x66EAEAEF,
                    modKeyBg = 0x7212141C,
                    modKeyPressedBg = 0x90242834.toInt(),
                    accentBg = 0xFF90C2FF.toInt(),
                    accentPressedBg = 0xFFB8D9FF.toInt(),
                    accentOnColor = 0xFF081B36.toInt(),
                    accentContainerBg = 0x7E244876,
                    accentHighlight = 0xFFFFFFFF.toInt(),
                    textColor = 0xFFFCFDFF.toInt(),
                    mutedTextColor = 0xFFE6E8EC.toInt(),
                    dividerColor = 0x66EAEAEF,
                    popupBg = 0xCC14161E.toInt(),
                    drawKeyBoxes = true,
                    whiteBgContrast = true
                )
            } else {
                KeyboardThemePalette(
                    theme = theme,
                    background = 0x20101014,
                    topBarBg = 0x00000000,
                    surfaceCardBg = 0x4A141418,
                    keyBg = 0x22FFFFFF,
                    keyPressedBg = 0x62FFFFFF,
                    keyLipColor = 0x4CEAEAEF,
                    modKeyBg = 0x3616161A,
                    modKeyPressedBg = 0x56282830,
                    accentBg = 0xFF90C2FF.toInt(),
                    accentPressedBg = 0xFFB8D9FF.toInt(),
                    accentOnColor = 0xFF081B36.toInt(),
                    accentContainerBg = 0x4E284D7E,
                    accentHighlight = 0xFFFFFFFF.toInt(),
                    textColor = 0xFFFCFDFF.toInt(),
                    mutedTextColor = 0xFFE6E8EC.toInt(),
                    dividerColor = 0x4CEAEAEF,
                    popupBg = 0x8A141418.toInt(),
                    drawKeyBoxes = true,
                    whiteBgContrast = false
                )
            }
            KeyboardTheme.MATERIAL_OBSIDIAN -> obsidianGraphite(KeyboardTheme.MATERIAL_OBSIDIAN)
            KeyboardTheme.AMOLED_BLACK -> KeyboardThemePalette(
                theme = theme,
                background = Color.parseColor("#000000"),
                topBarBg = Color.parseColor("#07080B"),
                surfaceCardBg = Color.parseColor("#111318"),
                keyBg = Color.parseColor("#1A1D24"),
                keyPressedBg = Color.parseColor("#2B303B"),
                keyLipColor = Color.parseColor("#07080A"),
                modKeyBg = Color.parseColor("#111318"),
                modKeyPressedBg = Color.parseColor("#21252F"),
                accentBg = Color.parseColor("#A8C7FA"),
                accentPressedBg = Color.parseColor("#C2D8FC"),
                accentOnColor = Color.parseColor("#091B36"),
                accentContainerBg = Color.parseColor("#1B2536"),
                accentHighlight = Color.parseColor("#A8C7FA"),
                textColor = Color.parseColor("#F5F7FA"),
                mutedTextColor = Color.parseColor("#8D95A5"),
                dividerColor = Color.parseColor("#20242E"),
                popupBg = Color.parseColor("#252A36"),
                drawKeyBoxes = true
            )
            KeyboardTheme.MINIMAL_BORDERLESS -> KeyboardThemePalette(
                theme = theme,
                background = Color.parseColor("#0E1014"),
                topBarBg = Color.parseColor("#13151B"),
                surfaceCardBg = Color.parseColor("#191C24"),
                keyBg = Color.TRANSPARENT,
                keyPressedBg = Color.parseColor("#262B36"),
                keyLipColor = Color.TRANSPARENT,
                modKeyBg = Color.parseColor("#1B1E26"),
                modKeyPressedBg = Color.parseColor("#2A2F3B"),
                accentBg = Color.parseColor("#A8C7FA"),
                accentPressedBg = Color.parseColor("#C2D8FC"),
                accentOnColor = Color.parseColor("#091B36"),
                accentContainerBg = Color.parseColor("#222C3D"),
                accentHighlight = Color.parseColor("#A8C7FA"),
                textColor = Color.parseColor("#F2F4F8"),
                mutedTextColor = Color.parseColor("#8E96A4"),
                dividerColor = Color.parseColor("#242934"),
                popupBg = Color.parseColor("#2B303C"),
                drawKeyBoxes = false
            )
        }

        private fun obsidianGraphite(theme: KeyboardTheme): KeyboardThemePalette = KeyboardThemePalette(
            theme = theme,
            background = 0xFF121317.toInt(),
            topBarBg = 0xFF16181D.toInt(),
            surfaceCardBg = 0xFF1C1F26.toInt(),
            keyBg = 0xFF282B33.toInt(),
            keyPressedBg = 0xFF393E49.toInt(),
            keyLipColor = 0xFF0B0C0F.toInt(),
            modKeyBg = 0xFF1D2027.toInt(),
            modKeyPressedBg = 0xFF2C303A.toInt(),
            accentBg = 0xFFA8C7FA.toInt(),
            accentPressedBg = 0xFFC2D8FC.toInt(),
            accentOnColor = 0xFF0A1D3B.toInt(),
            accentContainerBg = 0xFF242E3F.toInt(),
            accentHighlight = 0xFFA8C7FA.toInt(),
            textColor = 0xFFF1F3F6.toInt(),
            mutedTextColor = 0xFF939AA8.toInt(),
            dividerColor = 0xFF272B35.toInt(),
            popupBg = 0xFF323744.toInt(),
            drawKeyBoxes = true
        )

        private fun buildDynamicMaterialYou(context: Context): KeyboardThemePalette {
            return runCatching {
                val n1_900 = ContextCompat.getColor(context, android.R.color.system_neutral1_900)
                val n1_800 = ContextCompat.getColor(context, android.R.color.system_neutral1_800)
                val n2_900 = ContextCompat.getColor(context, android.R.color.system_neutral2_900)
                val n2_800 = ContextCompat.getColor(context, android.R.color.system_neutral2_800)
                val n1_100 = ContextCompat.getColor(context, android.R.color.system_neutral1_100)
                val n2_300 = ContextCompat.getColor(context, android.R.color.system_neutral2_300)
                val a1_200 = ContextCompat.getColor(context, android.R.color.system_accent1_200)
                val a1_100 = ContextCompat.getColor(context, android.R.color.system_accent1_100)
                val a1_800 = ContextCompat.getColor(context, android.R.color.system_accent1_800)
                val a1_900 = ContextCompat.getColor(context, android.R.color.system_accent1_900)

                val bg = ColorUtils.blendARGB(n1_900, Color.BLACK, 0.35f)
                val topBg = ColorUtils.blendARGB(n1_900, n2_900, 0.5f)
                val cardBg = ColorUtils.blendARGB(n2_900, n1_800, 0.38f)
                val keySurface = ColorUtils.blendARGB(n1_800, n2_800, 0.3f)
                val keyPressed = ColorUtils.blendARGB(keySurface, Color.WHITE, 0.14f)
                val modSurface = ColorUtils.blendARGB(n2_900, n2_800, 0.45f)
                val modPressed = ColorUtils.blendARGB(modSurface, Color.WHITE, 0.12f)
                val accentContainer = ColorUtils.blendARGB(cardBg, a1_800, 0.55f)
                val divider = ColorUtils.blendARGB(n2_800, Color.WHITE, 0.08f)

                KeyboardThemePalette(
                    theme = KeyboardTheme.DYNAMIC_MATERIAL_YOU,
                    background = bg,
                    topBarBg = topBg,
                    surfaceCardBg = cardBg,
                    keyBg = keySurface,
                    keyPressedBg = keyPressed,
                    keyLipColor = ColorUtils.blendARGB(bg, Color.BLACK, 0.45f),
                    modKeyBg = modSurface,
                    modKeyPressedBg = modPressed,
                    accentBg = a1_200,
                    accentPressedBg = a1_100,
                    accentOnColor = ColorUtils.blendARGB(a1_900, Color.BLACK, 0.35f),
                    accentContainerBg = accentContainer,
                    accentHighlight = a1_200,
                    textColor = n1_100,
                    mutedTextColor = n2_300,
                    dividerColor = divider,
                    popupBg = ColorUtils.blendARGB(keySurface, Color.WHITE, 0.09f),
                    drawKeyBoxes = true
                )
            }.getOrElse {
                obsidianGraphite(KeyboardTheme.DYNAMIC_MATERIAL_YOU)
            }
        }
    }
}
