package com.example.watchface

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.net.Uri
import androidx.core.content.res.ResourcesCompat
import com.example.R
import com.example.protocol.ZhApricotTransport
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin

enum class WatchFaceMode(val label: String) {
    DIGITAL("Digital"),
    ANALOG("Analog Hands"),
    HYBRID("Hybrid")
}

enum class AnalogDialShape(val id: String, val label: String) {
    RECTANGULAR("rect", "Rectangular"),
    SQUIRCLE("squircle", "Tonneau"),
    CIRCULAR("circle", "Circular")
}

enum class WatchFontStyle(val id: String, val label: String, val fontRes: Int) {
    SPACE_GROTESK("space_grotesk", "Space Tech", R.font.space_grotesk),
    BEBAS_NEUE("bebas_neue", "Bebas Sport", R.font.bebas_neue),
    ORBITRON("orbitron", "Orbitron Cyber", R.font.orbitron),
    PLAYFAIR("playfair", "Playfair Luxury", R.font.playfair_display),
    OSWALD("oswald", "Oswald Tall", R.font.oswald),
    JETBRAINS_MONO("jetbrains_mono", "Mono Chrono", R.font.jetbrains_mono)
}

enum class DigitalLookStyle(val id: String, val label: String) {
    SOLID_INLINE("inline", "Bold Solid"),
    OUTLINE_HOLLOW("outline", "Hollow Outline"),
    NEON_GLOW("neon", "Neon Glow"),
    GLASS_PILL("glass", "Frosted Pill")
}

enum class AnalogHandStyle(val id: String, val label: String) {
    BATON("baton", "Baton"),
    DAUPHINE("dauphine", "Dauphine"),
    SWORD("sword", "Sword Lume"),
    CHRONO_NEEDLE("needle", "Chrono Slim"),
    SKELETON("skeleton", "Skeleton")
}

enum class DialIndexStyle(val id: String, val label: String) {
    MINIMAL_TICKS("ticks", "Precision Ticks"),
    ARABIC_NUMERALS("arabic", "Arabic 12·3·6·9"),
    ARABIC_ALL("arabic_all", "Full 1–12"),
    ROMAN_LUXURY("roman", "Roman XII·III"),
    DIVE_BEZEL("dive", "Dive Bezel"),
    STEALTH_DOTS("stealth", "Stealth Dots")
}

/**
 * Independent movable layers on the 410x502 OSW-810 canvas.
 */
enum class EditableElement(val id: String, val label: String) {
    PHOTO("photo", "Photo"),
    HOURS("hours", "Hours"),
    MINUTES("minutes", "Minutes"),
    DATE("date", "Date"),
    METRICS("metrics", "Steps/Bat"),
    CUSTOM_TEXT("custom_text", "Custom Text"),
    ANALOG_DIAL("analog_dial", "Dial Center")
}

data class ElementTransform(
    val x: Float,              // normalized 0.02..0.98 (center anchor on 410px width)
    val y: Float,              // normalized 0.02..0.98 (center anchor on 502px height)
    val sizePx: Float,         // font size in watch pixels
    val rotationDeg: Float = 0f // rotation in degrees (-45..+45)
)

enum class DialLayoutPreset(
    val id: String,
    val label: String,
    val dialId: String,
    val hours: ElementTransform,
    val minutes: ElementTransform,
    val date: ElementTransform,
    val metrics: ElementTransform,
    val showColon: Boolean
) {
    TOP_RIGHT(
        id = "top_right",
        label = "Top-Right",
        dialId = ZhApricotTransport.DIAL_ID_TOP_RIGHT,
        hours = ElementTransform(0.56f, 0.19f, 92f),
        minutes = ElementTransform(0.84f, 0.19f, 92f),
        date = ElementTransform(0.71f, 0.29f, 22f),
        metrics = ElementTransform(0.70f, 0.35f, 18f),
        showColon = true
    ),
    BOTTOM_LEFT(
        id = "bottom_left",
        label = "Bottom-Left",
        dialId = ZhApricotTransport.DIAL_ID_BOTTOM_LEFT,
        hours = ElementTransform(0.20f, 0.86f, 92f),
        minutes = ElementTransform(0.48f, 0.86f, 92f),
        date = ElementTransform(0.32f, 0.74f, 22f),
        metrics = ElementTransform(0.34f, 0.68f, 18f),
        showColon = true
    ),
    STACKED_EDITORIAL(
        id = "stacked_editorial",
        label = "Stacked Big",
        dialId = ZhApricotTransport.DIAL_ID_TOP_RIGHT,
        hours = ElementTransform(0.50f, 0.36f, 134f),
        minutes = ElementTransform(0.50f, 0.60f, 134f),
        date = ElementTransform(0.50f, 0.18f, 24f),
        metrics = ElementTransform(0.50f, 0.78f, 20f),
        showColon = false
    ),
    SPLIT_DIAGONAL(
        id = "split_diagonal",
        label = "Diagonal Art",
        dialId = ZhApricotTransport.DIAL_ID_TOP_RIGHT,
        hours = ElementTransform(0.28f, 0.28f, 126f),
        minutes = ElementTransform(0.72f, 0.72f, 126f),
        date = ElementTransform(0.72f, 0.22f, 22f),
        metrics = ElementTransform(0.28f, 0.84f, 19f),
        showColon = false
    ),
    BOTTOM_CENTER(
        id = "bottom_center",
        label = "Bottom-Center",
        dialId = ZhApricotTransport.DIAL_ID_BOTTOM_LEFT,
        hours = ElementTransform(0.36f, 0.82f, 94f),
        minutes = ElementTransform(0.64f, 0.82f, 94f),
        date = ElementTransform(0.50f, 0.70f, 22f),
        metrics = ElementTransform(0.50f, 0.92f, 18f),
        showColon = true
    )
}

enum class BackgroundSourceType {
    BUNDLED_WALLPAPER,
    USER_PHOTO,
    STUDIO_GRADIENT
}

data class BundledWallpaper(
    val id: String,
    val name: String,
    val drawableRes: Int
)

data class GradientPreset(
    val id: String,
    val name: String,
    val topColor: Int,
    val bottomColor: Int,
    val accentColor: Int
)

data class WatchFaceEditorConfig(
    val sourceType: BackgroundSourceType = BackgroundSourceType.BUNDLED_WALLPAPER,
    val bundledWallpaperId: String = "aurora_topo",
    val photoUri: Uri? = null,
    val gradientPresetId: String = "obsidian_lime",
    val faceMode: WatchFaceMode = WatchFaceMode.DIGITAL,
    val layoutPreset: DialLayoutPreset = DialLayoutPreset.TOP_RIGHT,
    val customDialId: String = ZhApricotTransport.DIAL_ID_TOP_RIGHT,
    // Artwork transform & grading
    val scale: Float = 1.0f,
    val offsetX: Float = 0f,
    val offsetY: Float = 0f,
    val brightness: Float = 0f,
    val contrast: Float = 1.0f,
    val saturation: Float = 1.0f,
    val scrimStrength: Float = 0.25f,
    val cornerRadiusPx: Float = 30f,
    // Fonts: synced by default so choosing any font updates Numbers, Analog 1-12 & Text together!
    val syncFontToAll: Boolean = true,
    val numberFontStyle: WatchFontStyle = WatchFontStyle.SPACE_GROTESK,
    val customNumberFontPath: String? = null,
    val customNumberFontName: String? = null,
    val textFontStyle: WatchFontStyle = WatchFontStyle.SPACE_GROTESK,
    val customTextFontPath: String? = null,
    val customTextFontName: String? = null,
    // Typography & styling fine controls
    val numberLetterSpacing: Float = 0.0f,
    val textLetterSpacing: Float = 0.06f,
    val elementOpacity: Float = 1.0f,
    val elementShadowStrength: Float = 0.65f,
    // Independent element positions, sizes & rotations
    val hoursElement: ElementTransform = DialLayoutPreset.TOP_RIGHT.hours,
    val minutesElement: ElementTransform = DialLayoutPreset.TOP_RIGHT.minutes,
    val dateElement: ElementTransform = DialLayoutPreset.TOP_RIGHT.date,
    val metricsElement: ElementTransform = DialLayoutPreset.TOP_RIGHT.metrics,
    val customTextElement: ElementTransform = ElementTransform(0.50f, 0.91f, 22f),
    val customTextValue: String = "",
    val bakeCustomTextIntoBg: Boolean = true,
    val showColon: Boolean = true,
    val digitalLook: DigitalLookStyle = DigitalLookStyle.SOLID_INLINE,
    val textTintArgb: Int = 0xFFF4F7FB.toInt(),
    val minutesTintArgb: Int? = null, // Optional separate accent for minutes
    val useLiveClockPreview: Boolean = false,
    val showDateRow: Boolean = true,
    val showMetricsRow: Boolean = true,
    // Rectangular / Tonneau / Circular Analog hands & dial customization
    val analogDialShape: AnalogDialShape = AnalogDialShape.RECTANGULAR,
    val analogDialWidthRatio: Float = 0.88f,     // 0.40..0.98 of 410px
    val analogDialHeightRatio: Float = 0.88f,    // 0.40..0.98 of 502px
    val analogDialCornerRadiusPx: Float = 18f,   // 0px sharp rectangle .. 180px round
    val analogNumeralSizePx: Float = 28f,        // 14..48 px
    val analogNumeralInsetPx: Float = 26f,       // 8..60 px
    val analogTickLengthScale: Float = 1.0f,     // 0.4..1.8x
    val analogHandThicknessScale: Float = 1.0f,  // 0.5..1.8x
    val handStyle: AnalogHandStyle = AnalogHandStyle.BATON,
    val dialIndexStyle: DialIndexStyle = DialIndexStyle.MINIMAL_TICKS,
    val handScale: Float = 0.92f,
    val analogCenterX: Float = 0.50f,
    val analogCenterY: Float = 0.50f,
    val secondHandColorArgb: Int = 0xFFB6F52E.toInt(),
    val showSecondHand: Boolean = true,
    val bakeDialIndicesIntoBg: Boolean = true,
    // Binary compiler compatibility settings
    val v2EncodingProfile: V2EncodingProfile = V2EncodingProfile.V2_RAW_BE_RGB565,
    val appendV2CrcTrailer: Boolean = true,
    val useAbsoluteV2Offsets: Boolean = false
)

object WatchFaceAssets {
    val bundledWallpapers: List<BundledWallpaper> = listOf(
        BundledWallpaper("aurora_topo", "Aurora Topo", R.drawable.img_wall_aurora_topo_1797431755079),
        BundledWallpaper("solar_eclipse", "Eclipse Corona", R.drawable.img_wall_solar_eclipse_1797431753219),
        BundledWallpaper("cyber_prism", "Refraction Prism", R.drawable.img_wall_cyber_prism_1797431754756)
    )

    val gradientPresets: List<GradientPreset> = listOf(
        GradientPreset("obsidian_lime", "Volt Carbon", 0xFF0A0F14.toInt(), 0xFF142407.toInt(), 0xFFB6F52E.toInt()),
        GradientPreset("deep_cyan", "Abyssal Cyan", 0xFF061321.toInt(), 0xFF0D2E42.toInt(), 0xFF38BDF8.toInt()),
        GradientPreset("ember_gold", "Horology Ember", 0xFF170B08.toInt(), 0xFF3A1A0B.toInt(), 0xFFF59E0B.toInt()),
        GradientPreset("pure_amoled", "AMOLED Pitch", 0xFF000000.toInt(), 0xFF0E1117.toInt(), 0xFFE2E8F0.toInt())
    )

    val tintSwatches: List<Pair<String, Int>> = listOf(
        "Pure Ice" to 0xFFF4F7FB.toInt(),
        "Volt Lime" to 0xFFB6F52E.toInt(),
        "Signal Cyan" to 0xFF38BDF8.toInt(),
        "Solar Gold" to 0xFFFBBF24.toInt(),
        "Coral Pulse" to 0xFFFB7185.toInt(),
        "Mint Glow" to 0xFF34D399.toInt(),
        "Soft Violet" to 0xFFA78BFA.toInt(),
        "Stealth Ash" to 0xFF94A3B8.toInt()
    )
}

/**
 * Renders the 410x502 OSW-810 background, rectangular/tonneau/circular analog watch faces,
 * and independently positioned Hours, Minutes, Date, Metrics, and Custom Text with custom TTF/OTF fonts.
 */
object WatchFaceRenderer {

    fun loadSourceBitmap(context: Context, config: WatchFaceEditorConfig): Bitmap? {
        return when (config.sourceType) {
            BackgroundSourceType.BUNDLED_WALLPAPER -> {
                val res = WatchFaceAssets.bundledWallpapers
                    .firstOrNull { it.id == config.bundledWallpaperId }?.drawableRes
                    ?: WatchFaceAssets.bundledWallpapers.first().drawableRes
                BitmapFactory.decodeResource(context.resources, res)
            }
            BackgroundSourceType.USER_PHOTO -> {
                val uri = config.photoUri ?: return null
                runCatching {
                    context.contentResolver.openInputStream(uri)?.use { stream ->
                        BitmapFactory.decodeStream(stream)
                    }
                }.getOrNull()
            }
            BackgroundSourceType.STUDIO_GRADIENT -> null
        }
    }

    fun renderBackground410x502(
        context: Context,
        sourceBitmap: Bitmap?,
        config: WatchFaceEditorConfig
    ): Bitmap {
        val w = WatchFaceCompiler.OSW_WIDTH
        val h = WatchFaceCompiler.OSW_HEIGHT
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)

        canvas.drawColor(Color.BLACK)

        val clipPath = Path().apply {
            addRoundRect(
                RectF(0f, 0f, w.toFloat(), h.toFloat()),
                config.cornerRadiusPx,
                config.cornerRadiusPx,
                Path.Direction.CW
            )
        }
        canvas.save()
        canvas.clipPath(clipPath)

        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        paint.colorFilter = ColorMatrixColorFilter(
            buildColorMatrix(config.brightness, config.contrast, config.saturation)
        )

        if (config.sourceType == BackgroundSourceType.STUDIO_GRADIENT || sourceBitmap == null) {
            val preset = WatchFaceAssets.gradientPresets
                .firstOrNull { it.id == config.gradientPresetId }
                ?: WatchFaceAssets.gradientPresets.first()
            val gradPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    0f, 0f, w.toFloat() * 0.6f, h.toFloat(),
                    intArrayOf(preset.topColor, preset.bottomColor),
                    null,
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), gradPaint)

            val framePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 1.5f
                color = (preset.accentColor and 0x00FFFFFF) or 0x26000000
            }
            canvas.drawRoundRect(RectF(26f, 26f, w - 26f, h - 26f), 42f, 42f, framePaint)
            canvas.drawRoundRect(RectF(48f, 48f, w - 48f, h - 48f), 32f, 32f, framePaint)
        } else {
            val baseScale = maxOf(w.toFloat() / sourceBitmap.width, h.toFloat() / sourceBitmap.height)
            val totalScale = baseScale * config.scale.coerceIn(0.6f, 4.0f)
            val drawW = sourceBitmap.width * totalScale
            val drawH = sourceBitmap.height * totalScale
            val left = (w - drawW) * 0.5f + config.offsetX
            val top = (h - drawH) * 0.5f + config.offsetY
            canvas.drawBitmap(sourceBitmap, null, RectF(left, top, left + drawW, top + drawH), paint)
        }

        if (config.scrimStrength > 0.01f) {
            val alpha = (config.scrimStrength.coerceIn(0f, 0.85f) * 255).toInt()
            val scrimColor = Color.argb(alpha, 0, 0, 0)
            val scrimPaint = Paint(Paint.ANTI_ALIAS_FLAG)
            scrimPaint.shader = LinearGradient(
                0f, 0f, 0f, h.toFloat(),
                intArrayOf(
                    Color.argb((alpha * 0.72f).toInt(), 0, 0, 0),
                    scrimColor,
                    Color.argb((alpha * 0.72f).toInt(), 0, 0, 0)
                ),
                floatArrayOf(0f, 0.5f, 1f),
                Shader.TileMode.CLAMP
            )
            canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), scrimPaint)
        }

        if (config.faceMode != WatchFaceMode.DIGITAL && config.bakeDialIndicesIntoBg) {
            val (r, g, b) = WatchFaceCompiler.clampTintColor(config.textTintArgb)
            val alphaInt = (config.elementOpacity.coerceIn(0.25f, 1f) * 255).toInt()
            val tintColor = Color.argb(alphaInt, r, g, b)
            val numberTypeface = resolveNumberTypeface(context, config)
            drawAnalogDialTrack(
                canvas = canvas,
                w = w.toFloat(),
                h = h.toFloat(),
                config = config,
                tintColor = tintColor,
                numberTypeface = numberTypeface
            )
        }

        // Bake custom text signature directly into 410x502 background so it displays on the watch!
        if (config.bakeCustomTextIntoBg && config.customTextValue.isNotBlank()) {
            val (r, g, b) = WatchFaceCompiler.clampTintColor(config.textTintArgb)
            val alphaInt = (config.elementOpacity.coerceIn(0.25f, 1f) * 255).toInt()
            val tintColor = Color.argb(alphaInt, r, g, b)
            val textTypeface = resolveTextTypeface(context, config)
            drawSingleTextElement(
                canvas = canvas,
                text = config.customTextValue,
                transform = config.customTextElement,
                w = w.toFloat(),
                h = h.toFloat(),
                color = tintColor,
                typeface = textTypeface,
                bold = true,
                letterSpacingEm = config.textLetterSpacing,
                shadowStrength = config.elementShadowStrength,
                drawBackdrop = config.digitalLook == DigitalLookStyle.GLASS_PILL,
                isHighlighted = false,
                guideOnly = false
            )
        }

        canvas.restore()
        return out
    }

    /**
     * Composite the full live watch face preview and scaled thumbnail.
     * Passing [activeGuideElement] (for live studio editing ONLY, pass null when compiling!) draws
     * a subtle Volt Lime selection frame around the element currently being dragged.
     */
    fun renderCompositedPreviewAndThumb(
        context: Context,
        bg410x502: Bitmap,
        config: WatchFaceEditorConfig,
        thumbW: Int = WatchFaceCompiler.DEFAULT_VFF_THUMB_W,
        thumbH: Int = WatchFaceCompiler.DEFAULT_VFF_THUMB_H,
        thumbCornerRadius: Float = WatchFaceCompiler.DEFAULT_VFF_THUMB_RADIUS,
        activeGuideElement: EditableElement? = null
    ): Pair<Bitmap, Bitmap> {
        val full = bg410x502.copy(Bitmap.Config.ARGB_8888, true)
        val canvas = Canvas(full)

        val opacity = config.elementOpacity.coerceIn(0.25f, 1f)
        val alphaInt = (opacity * 255).toInt()
        val subAlphaInt = (opacity * 220).toInt()
        val (r, g, b) = WatchFaceCompiler.clampTintColor(config.textTintArgb)
        val tintColor = Color.argb(alphaInt, r, g, b)
        val subTintColor = Color.argb(subAlphaInt, r, g, b)
        val minutesColor = config.minutesTintArgb?.let {
            val (mr, mg, mb) = WatchFaceCompiler.clampTintColor(it)
            Color.argb(alphaInt, mr, mg, mb)
        } ?: tintColor

        val numberTypeface = resolveNumberTypeface(context, config)
        val textTypeface = resolveTextTypeface(context, config)

        val cal = Calendar.getInstance()
        val hour24 = if (config.useLiveClockPreview) cal.get(Calendar.HOUR_OF_DAY) else 10
        val minute = if (config.useLiveClockPreview) cal.get(Calendar.MINUTE) else 8
        val second = if (config.useLiveClockPreview) cal.get(Calendar.SECOND) else 36
        val hourStr = String.format(Locale.US, "%02d", hour24)
        val minStr = String.format(Locale.US, "%02d", minute)
        val dateStr = if (config.useLiveClockPreview) {
            SimpleDateFormat("EEE · MMM dd", Locale.US).format(Date()).uppercase(Locale.US)
        } else {
            "WED · DEC 16"
        }

        val w = full.width.toFloat()
        val h = full.height.toFloat()

        if (config.faceMode != WatchFaceMode.DIGITAL && !config.bakeDialIndicesIntoBg) {
            drawAnalogDialTrack(canvas, w, h, config, tintColor, numberTypeface)
        }

        // Draw Digital elements (in Digital or Hybrid mode — each element moves independently!)
        if (config.faceMode == WatchFaceMode.DIGITAL || config.faceMode == WatchFaceMode.HYBRID) {
            drawSingleNumberElement(
                canvas = canvas,
                text = hourStr,
                transform = config.hoursElement,
                w = w,
                h = h,
                color = tintColor,
                look = config.digitalLook,
                typeface = numberTypeface,
                letterSpacingEm = config.numberLetterSpacing,
                shadowStrength = config.elementShadowStrength,
                isHighlighted = activeGuideElement == EditableElement.HOURS
            )
            drawSingleNumberElement(
                canvas = canvas,
                text = minStr,
                transform = config.minutesElement,
                w = w,
                h = h,
                color = minutesColor,
                look = config.digitalLook,
                typeface = numberTypeface,
                letterSpacingEm = config.numberLetterSpacing,
                shadowStrength = config.elementShadowStrength,
                isHighlighted = activeGuideElement == EditableElement.MINUTES
            )
            // Optional colon midpoint when Hours and Minutes sit roughly side-by-side
            if (config.showColon && abs(config.hoursElement.y - config.minutesElement.y) < 0.08f) {
                val midX = ((config.hoursElement.x + config.minutesElement.x) * 0.5f) * w
                val midY = ((config.hoursElement.y + config.minutesElement.y) * 0.5f) * h
                val avgSize = (config.hoursElement.sizePx + config.minutesElement.sizePx) * 0.5f
                val colonPaint = buildNumberPaint(
                    sizePx = avgSize * 0.85f,
                    color = tintColor,
                    look = config.digitalLook,
                    typeface = numberTypeface,
                    letterSpacingEm = config.numberLetterSpacing,
                    shadowStrength = config.elementShadowStrength
                )
                val baseline = midY - (colonPaint.descent() + colonPaint.ascent()) * 0.5f
                canvas.drawText(":", midX, baseline, colonPaint)
            }
        }

        // Date element (independently movable in ALL modes!)
        if (config.showDateRow) {
            drawSingleTextElement(
                canvas = canvas,
                text = dateStr,
                transform = config.dateElement,
                w = w,
                h = h,
                color = subTintColor,
                typeface = textTypeface,
                bold = true,
                letterSpacingEm = config.textLetterSpacing,
                shadowStrength = config.elementShadowStrength,
                drawBackdrop = config.digitalLook == DigitalLookStyle.GLASS_PILL || config.faceMode == WatchFaceMode.ANALOG,
                isHighlighted = activeGuideElement == EditableElement.DATE
            )
        }

        // Metrics element (independently movable in ALL modes!)
        if (config.showMetricsRow) {
            drawSingleTextElement(
                canvas = canvas,
                text = "8,420 STEPS  ·  92%",
                transform = config.metricsElement,
                w = w,
                h = h,
                color = subTintColor,
                typeface = textTypeface,
                bold = false,
                letterSpacingEm = config.textLetterSpacing,
                shadowStrength = config.elementShadowStrength,
                drawBackdrop = config.digitalLook == DigitalLookStyle.GLASS_PILL,
                isHighlighted = activeGuideElement == EditableElement.METRICS
            )
        }

        // Optional user Custom Text / Signature label (if already baked into bg410, only draw guide box when active)
        if (config.customTextValue.isNotBlank()) {
            val alreadyBaked = config.bakeCustomTextIntoBg
            if (!alreadyBaked || activeGuideElement == EditableElement.CUSTOM_TEXT) {
                drawSingleTextElement(
                    canvas = canvas,
                    text = config.customTextValue,
                    transform = config.customTextElement,
                    w = w,
                    h = h,
                    color = tintColor,
                    typeface = textTypeface,
                    bold = true,
                    letterSpacingEm = config.textLetterSpacing,
                    shadowStrength = config.elementShadowStrength,
                    drawBackdrop = config.digitalLook == DigitalLookStyle.GLASS_PILL,
                    isHighlighted = activeGuideElement == EditableElement.CUSTOM_TEXT,
                    guideOnly = alreadyBaked
                )
            }
        }

        // Draw Rectangular/Tonneau/Circular Analog Hands on top
        if (config.faceMode == WatchFaceMode.ANALOG || config.faceMode == WatchFaceMode.HYBRID) {
            drawRectangularAwareAnalogHands(
                canvas = canvas,
                w = w,
                h = h,
                config = config,
                hour24 = hour24,
                minute = minute,
                second = second,
                handColor = tintColor,
                showCenterGuide = activeGuideElement == EditableElement.ANALOG_DIAL
            )
        }

        // Build scaled thumbnail with rounded corners
        val scaled = Bitmap.createScaledBitmap(full, thumbW.coerceAtLeast(16), thumbH.coerceAtLeast(16), true)
        val thumbOut = Bitmap.createBitmap(scaled.width, scaled.height, Bitmap.Config.ARGB_8888)
        val thumbCanvas = Canvas(thumbOut)
        thumbCanvas.drawColor(Color.BLACK)
        val thumbClip = Path().apply {
            addRoundRect(
                RectF(0f, 0f, scaled.width.toFloat(), scaled.height.toFloat()),
                thumbCornerRadius,
                thumbCornerRadius,
                Path.Direction.CW
            )
        }
        thumbCanvas.clipPath(thumbClip)
        thumbCanvas.drawBitmap(scaled, 0f, 0f, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))

        return full to thumbOut
    }

    private fun buildNumberPaint(
        sizePx: Float,
        color: Int,
        look: DigitalLookStyle,
        typeface: Typeface,
        letterSpacingEm: Float = 0f,
        shadowStrength: Float = 0.65f
    ): Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color
        textSize = sizePx.coerceIn(36f, 170f)
        textAlign = Paint.Align.CENTER
        letterSpacing = letterSpacingEm.coerceIn(-0.08f, 0.25f)
        this.typeface = Typeface.create(typeface, Typeface.BOLD)
        val shadowAlpha = (shadowStrength.coerceIn(0f, 1f) * 230).toInt()
        when (look) {
            DigitalLookStyle.OUTLINE_HOLLOW -> {
                style = Paint.Style.STROKE
                strokeWidth = (sizePx * 0.042f).coerceIn(2.5f, 5.5f)
                if (shadowAlpha > 4) setShadowLayer(8f, 0f, 2f, Color.argb(shadowAlpha, 0, 0, 0))
            }
            DigitalLookStyle.NEON_GLOW -> {
                style = Paint.Style.FILL
                val glowRadius = (10f + 20f * shadowStrength.coerceIn(0f, 1f))
                if (shadowStrength > 0.02f) setShadowLayer(glowRadius, 0f, 0f, color)
            }
            else -> {
                style = Paint.Style.FILL
                if (shadowAlpha > 4) setShadowLayer(12f, 0f, 3f, Color.argb(shadowAlpha, 0, 0, 0))
            }
        }
    }

    private fun drawSingleNumberElement(
        canvas: Canvas,
        text: String,
        transform: ElementTransform,
        w: Float,
        h: Float,
        color: Int,
        look: DigitalLookStyle,
        typeface: Typeface,
        letterSpacingEm: Float,
        shadowStrength: Float,
        isHighlighted: Boolean
    ) {
        val cx = (transform.x.coerceIn(0.02f, 0.98f)) * w
        val cy = (transform.y.coerceIn(0.02f, 0.98f)) * h
        val paint = buildNumberPaint(transform.sizePx, color, look, typeface, letterSpacingEm, shadowStrength)
        val textW = paint.measureText(text)
        val textH = paint.descent() - paint.ascent()
        val localBaseline = -(paint.descent() + paint.ascent()) * 0.5f

        val localBox = RectF(
            -textW * 0.5f - 14f,
            -textH * 0.48f - 8f,
            textW * 0.5f + 14f,
            textH * 0.48f + 8f
        )

        canvas.save()
        canvas.translate(cx, cy)
        if (abs(transform.rotationDeg) > 0.25f) {
            canvas.rotate(transform.rotationDeg.coerceIn(-45f, 45f))
        }

        if (look == DigitalLookStyle.GLASS_PILL) {
            canvas.drawRoundRect(localBox, 18f, 18f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.color = Color.argb(145, 11, 14, 20)
            })
            canvas.drawRoundRect(localBox, 18f, 18f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 1.6f
                this.color = Color.argb(120, Color.red(color), Color.green(color), Color.blue(color))
            })
        }

        canvas.drawText(text, 0f, localBaseline, paint)

        if (isHighlighted) {
            drawSelectionGuide(canvas, localBox)
        }
        canvas.restore()
    }

    private fun drawSingleTextElement(
        canvas: Canvas,
        text: String,
        transform: ElementTransform,
        w: Float,
        h: Float,
        color: Int,
        typeface: Typeface,
        bold: Boolean,
        letterSpacingEm: Float,
        shadowStrength: Float,
        drawBackdrop: Boolean,
        isHighlighted: Boolean,
        guideOnly: Boolean = false
    ) {
        val cx = (transform.x.coerceIn(0.02f, 0.98f)) * w
        val cy = (transform.y.coerceIn(0.02f, 0.98f)) * h
        val shadowAlpha = (shadowStrength.coerceIn(0f, 1f) * 230).toInt()
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            textSize = transform.sizePx.coerceIn(13f, 54f)
            textAlign = Paint.Align.CENTER
            letterSpacing = letterSpacingEm.coerceIn(-0.04f, 0.30f)
            this.typeface = Typeface.create(typeface, if (bold) Typeface.BOLD else Typeface.NORMAL)
            if (shadowAlpha > 4) setShadowLayer(8f, 0f, 2f, Color.argb(shadowAlpha, 0, 0, 0))
        }
        val textW = paint.measureText(text)
        val textH = paint.descent() - paint.ascent()
        val localBaseline = -(paint.descent() + paint.ascent()) * 0.5f

        val localBox = RectF(
            -textW * 0.5f - 12f,
            -textH * 0.5f - 6f,
            textW * 0.5f + 12f,
            textH * 0.5f + 6f
        )

        canvas.save()
        canvas.translate(cx, cy)
        if (abs(transform.rotationDeg) > 0.25f) {
            canvas.rotate(transform.rotationDeg.coerceIn(-45f, 45f))
        }

        if (!guideOnly) {
            if (drawBackdrop) {
                canvas.drawRoundRect(localBox, 12f, 12f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    this.color = Color.argb(135, 10, 13, 18)
                })
            }
            canvas.drawText(text, 0f, localBaseline, paint)
        }

        if (isHighlighted) {
            drawSelectionGuide(canvas, localBox)
        }
        canvas.restore()
    }

    private fun drawSelectionGuide(canvas: Canvas, box: RectF) {
        val guidePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2.4f
            color = 0xFFB6F52E.toInt()
            pathEffect = DashPathEffect(floatArrayOf(10f, 6f), 0f)
        }
        canvas.drawRoundRect(box, 12f, 12f, guidePaint)
    }

    /**
     * Exact ray distance from center (0,0) to a rounded rectangle of half-extents (halfW, halfH)
     * and corner radius cr along unit vector (dx, dy). Supports sharp 0px corners for crisp rectangular dials!
     */
    internal fun rayDistanceToRoundedRect(
        dx: Float,
        dy: Float,
        halfW: Float,
        halfH: Float,
        cornerRadius: Float
    ): Float {
        val ax = abs(dx)
        val ay = abs(dy)
        val cr = cornerRadius.coerceIn(0f, min(halfW, halfH))

        val tx = if (ax > 1e-5f) halfW / ax else Float.MAX_VALUE
        val ty = if (ay > 1e-5f) halfH / ay else Float.MAX_VALUE
        val tBox = min(tx, ty)

        val ix = ax * tBox
        val iy = ay * tBox
        val cx = halfW - cr
        val cy = halfH - cr

        if (ix <= cx || iy <= cy || cr <= 0.5f) {
            return tBox
        }

        val b = -(ax * cx + ay * cy)
        val c = cx * cx + cy * cy - cr * cr
        val disc = (b * b - c).coerceAtLeast(0f)
        return (-b + kotlin.math.sqrt(disc)).coerceAtMost(tBox)
    }

    /**
     * Compute radial distance from dial center along [angleDeg] (0 = 12 o'clock, clockwise)
     * using the user's rectangular Width Ratio, Height Ratio, and Corner Radius sliders.
     */
    private fun dialPerimeterRadiusAtAngle(
        angleDeg: Float,
        w: Float,
        h: Float,
        config: WatchFaceEditorConfig,
        extraInset: Float = 0f
    ): Float {
        val rad = Math.toRadians(angleDeg.toDouble() - 90.0)
        val dx = cos(rad).toFloat()
        val dy = sin(rad).toFloat()
        val halfW = (w * 0.5f * config.analogDialWidthRatio.coerceIn(0.40f, 0.98f) - extraInset).coerceAtLeast(36f)
        val halfH = (h * 0.5f * config.analogDialHeightRatio.coerceIn(0.40f, 0.98f) - extraInset).coerceAtLeast(36f)
        return when (config.analogDialShape) {
            AnalogDialShape.CIRCULAR -> min(halfW, halfH)
            AnalogDialShape.RECTANGULAR, AnalogDialShape.SQUIRCLE -> {
                val cr = config.analogDialCornerRadiusPx.coerceIn(0f, min(halfW, halfH))
                rayDistanceToRoundedRect(dx, dy, halfW, halfH, cornerRadius = cr)
            }
        }
    }

    private fun drawAnalogDialTrack(
        canvas: Canvas,
        w: Float,
        h: Float,
        config: WatchFaceEditorConfig,
        tintColor: Int,
        numberTypeface: Typeface
    ) {
        val cx = w * config.analogCenterX.coerceIn(0.15f, 0.85f)
        val cy = h * config.analogCenterY.coerceIn(0.15f, 0.85f)
        val shape = config.analogDialShape
        val tickScale = config.analogTickLengthScale.coerceIn(0.4f, 1.8f)
        val numSize = config.analogNumeralSizePx.coerceIn(14f, 48f)
        val numInset = config.analogNumeralInsetPx.coerceIn(8f, 60f)
        val shadowAlpha = (config.elementShadowStrength.coerceIn(0f, 1f) * 230).toInt()
        val baseAlpha = Color.alpha(tintColor)

        val majorPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = tintColor
            strokeCap = Paint.Cap.ROUND
            strokeWidth = 5f
        }
        val minorPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb((baseAlpha * 0.48f).toInt(), Color.red(tintColor), Color.green(tintColor), Color.blue(tintColor))
            strokeCap = Paint.Cap.ROUND
            strokeWidth = 2f
        }
        val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2.4f
            color = Color.argb((baseAlpha * 0.42f).toInt(), Color.red(tintColor), Color.green(tintColor), Color.blue(tintColor))
        }
        val numPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = tintColor
            textAlign = Paint.Align.CENTER
            textSize = numSize
            this.typeface = Typeface.create(numberTypeface, Typeface.BOLD)
            if (shadowAlpha > 4) setShadowLayer(8f, 0f, 2f, Color.argb(shadowAlpha, 0, 0, 0))
        }

        // Draw outer perimeter frame matching exact Width, Height, and Corner Radius (0px = crisp sharp rectangle!)
        fun drawFrameAtExtraInset(extraInsetPx: Float, paint: Paint) {
            val hw = (w * 0.5f * config.analogDialWidthRatio.coerceIn(0.40f, 0.98f) - extraInsetPx).coerceAtLeast(36f)
            val hh = (h * 0.5f * config.analogDialHeightRatio.coerceIn(0.40f, 0.98f) - extraInsetPx).coerceAtLeast(36f)
            when (shape) {
                AnalogDialShape.CIRCULAR -> {
                    canvas.drawCircle(cx, cy, min(hw, hh), paint)
                }
                AnalogDialShape.RECTANGULAR, AnalogDialShape.SQUIRCLE -> {
                    val cr = (config.analogDialCornerRadiusPx - extraInsetPx * 0.5f).coerceIn(0f, min(hw, hh))
                    canvas.drawRoundRect(RectF(cx - hw, cy - hh, cx + hw, cy + hh), cr, cr, paint)
                }
            }
        }

        when (config.dialIndexStyle) {
            DialIndexStyle.MINIMAL_TICKS -> {
                drawFrameAtExtraInset(0f, ringPaint)
                for (i in 0 until 60) {
                    val deg = i * 6f
                    val rad = Math.toRadians(deg - 90.0)
                    val dx = cos(rad).toFloat()
                    val dy = sin(rad).toFloat()
                    val rOuter = dialPerimeterRadiusAtAngle(deg, w, h, config, 0f)
                    val isHour = i % 5 == 0
                    val isQuarter = i % 15 == 0
                    val tickLen = when {
                        isQuarter -> 22f * tickScale
                        isHour -> 15f * tickScale
                        else -> 8f * tickScale
                    }
                    val p = if (isHour) majorPaint.apply { strokeWidth = if (isQuarter) 5.5f else 3.5f } else minorPaint
                    canvas.drawLine(
                        cx + dx * (rOuter - tickLen),
                        cy + dy * (rOuter - tickLen),
                        cx + dx * rOuter,
                        cy + dy * rOuter,
                        p
                    )
                }
            }

            DialIndexStyle.ARABIC_NUMERALS, DialIndexStyle.ARABIC_ALL -> {
                drawFrameAtExtraInset(0f, ringPaint)
                val showAll = config.dialIndexStyle == DialIndexStyle.ARABIC_ALL
                for (i in 1..12) {
                    val deg = i * 30f
                    val rad = Math.toRadians(deg - 90.0)
                    val dx = cos(rad).toFloat()
                    val dy = sin(rad).toFloat()
                    val rOuter = dialPerimeterRadiusAtAngle(deg, w, h, config, 0f)
                    if (showAll || i % 3 == 0) {
                        val nr = (rOuter - numInset).coerceAtLeast(24f)
                        val x = cx + dx * nr
                        val y = cy + dy * nr
                        numPaint.textSize = if (i % 3 == 0) (numSize * 1.15f).coerceAtMost(54f) else numSize
                        val baseline = y - (numPaint.descent() + numPaint.ascent()) * 0.5f
                        canvas.drawText(i.toString(), x, baseline, numPaint)
                    } else {
                        val tickLen = 16f * tickScale
                        canvas.drawLine(
                            cx + dx * (rOuter - tickLen - 3f),
                            cy + dy * (rOuter - tickLen - 3f),
                            cx + dx * (rOuter - 3f),
                            cy + dy * (rOuter - 3f),
                            majorPaint.apply { strokeWidth = 4f }
                        )
                    }
                }
            }

            DialIndexStyle.ROMAN_LUXURY -> {
                drawFrameAtExtraInset(0f, ringPaint)
                drawFrameAtExtraInset((numInset + numSize * 0.72f).coerceIn(24f, 64f), ringPaint)
                val romans = listOf("XII", "I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X", "XI")
                for (i in 0 until 12) {
                    val deg = i * 30f
                    val rad = Math.toRadians(deg - 90.0)
                    val dx = cos(rad).toFloat()
                    val dy = sin(rad).toFloat()
                    val rOuter = dialPerimeterRadiusAtAngle(deg, w, h, config, 0f)
                    val nr = (rOuter - numInset * 0.85f).coerceAtLeast(24f)
                    val x = cx + dx * nr
                    val y = cy + dy * nr
                    numPaint.textSize = if (i % 3 == 0) (numSize * 0.92f).coerceAtLeast(14f) else (numSize * 0.74f).coerceAtLeast(12f)
                    val baseline = y - (numPaint.descent() + numPaint.ascent()) * 0.5f
                    canvas.drawText(romans[i], x, baseline, numPaint)
                }
            }

            DialIndexStyle.DIVE_BEZEL -> {
                val bezelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = 14f
                    color = Color.argb(130, 20, 26, 36)
                }
                drawFrameAtExtraInset(7f, bezelPaint)
                drawFrameAtExtraInset(0f, ringPaint)
                for (i in 0 until 12) {
                    val deg = i * 30f
                    val rad = Math.toRadians(deg - 90.0)
                    val dx = cos(rad).toFloat()
                    val dy = sin(rad).toFloat()
                    val rOuter = dialPerimeterRadiusAtAngle(deg, w, h, config, 0f)
                    val mx = cx + dx * (rOuter - numInset * 0.85f)
                    val my = cy + dy * (rOuter - numInset * 0.85f)
                    if (i == 0) {
                        val tri = Path().apply {
                            moveTo(cx, my + 12f * tickScale)
                            lineTo(cx - 11f * tickScale, my - 10f * tickScale)
                            lineTo(cx + 11f * tickScale, my - 10f * tickScale)
                            close()
                        }
                        canvas.drawPath(tri, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = config.secondHandColorArgb })
                    } else if (i % 3 == 0) {
                        canvas.save()
                        canvas.translate(mx, my)
                        canvas.rotate(deg)
                        canvas.drawRoundRect(RectF(-4f, -11f * tickScale, 4f, 11f * tickScale), 3f, 3f, majorPaint)
                        canvas.restore()
                    } else {
                        canvas.drawCircle(mx, my, 5.5f * tickScale.coerceAtMost(1.3f), majorPaint)
                    }
                }
            }

            DialIndexStyle.STEALTH_DOTS -> {
                for (i in 0 until 12) {
                    val deg = i * 30f
                    val rad = Math.toRadians(deg - 90.0)
                    val dx = cos(rad).toFloat()
                    val dy = sin(rad).toFloat()
                    val rOuter = dialPerimeterRadiusAtAngle(deg, w, h, config, 0f)
                    val mx = cx + dx * (rOuter - numInset * 0.55f)
                    val my = cy + dy * (rOuter - numInset * 0.55f)
                    canvas.drawCircle(mx, my, if (i % 3 == 0) 5f * tickScale else 2.5f * tickScale, if (i % 3 == 0) majorPaint else minorPaint)
                }
            }
        }
    }

    /**
     * Draw analog clock hands proportioned to the watch's Rectangular/Tonneau/Circular geometry
     * so hands stretch naturally toward the user-configured rectangular dial frame!
     */
    private fun drawRectangularAwareAnalogHands(
        canvas: Canvas,
        w: Float,
        h: Float,
        config: WatchFaceEditorConfig,
        hour24: Int,
        minute: Int,
        second: Int,
        handColor: Int,
        showCenterGuide: Boolean
    ) {
        val cx = w * config.analogCenterX.coerceIn(0.15f, 0.85f)
        val cy = h * config.analogCenterY.coerceIn(0.15f, 0.85f)
        val scale = config.handScale.coerceIn(0.55f, 1.08f)
        val thicknessScale = config.analogHandThicknessScale.coerceIn(0.5f, 1.8f)

        val hourDeg = ((hour24 % 12) + minute / 60f) * 30f
        val minDeg = (minute + second / 60f) * 6f
        val secDeg = second * 6f

        val hourMaxR = dialPerimeterRadiusAtAngle(hourDeg, w, h, config, 14f)
        val minMaxR = dialPerimeterRadiusAtAngle(minDeg, w, h, config, 14f)
        val secMaxR = dialPerimeterRadiusAtAngle(secDeg, w, h, config, 10f)

        val hourLen = hourMaxR * 0.56f * scale
        val minLen = minMaxR * 0.84f * scale
        val secLen = secMaxR * 0.92f * scale

        val shadowAlpha = (config.elementShadowStrength.coerceIn(0f, 1f) * 230).toInt()
        val shadowColor = Color.argb(shadowAlpha, 0, 0, 0)
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = handColor
            style = Paint.Style.FILL
            if (shadowAlpha > 4) setShadowLayer(10f, 0f, 3f, shadowColor)
        }
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = handColor
            style = Paint.Style.STROKE
            strokeWidth = 3.5f * thicknessScale
            strokeJoin = Paint.Join.ROUND
            if (shadowAlpha > 4) setShadowLayer(8f, 0f, 2f, shadowColor)
        }

        drawStyledHand(canvas, cx, cy, hourDeg, hourLen, width = 13f * thicknessScale, tail = 20f, style = config.handStyle, fillPaint, strokePaint)
        drawStyledHand(canvas, cx, cy, minDeg, minLen, width = 9f * thicknessScale, tail = 24f, style = config.handStyle, fillPaint, strokePaint)

        if (config.showSecondHand) {
            canvas.save()
            canvas.translate(cx, cy)
            canvas.rotate(secDeg)
            val secPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = config.secondHandColorArgb
                strokeWidth = 3.2f * thicknessScale.coerceAtMost(1.4f)
                strokeCap = Paint.Cap.ROUND
                if (shadowAlpha > 4) setShadowLayer(6f, 0f, 2f, shadowColor)
            }
            canvas.drawLine(0f, 28f, 0f, -secLen, secPaint)
            canvas.drawCircle(0f, -secLen * 0.72f, 5f, secPaint)
            canvas.restore()
        }

        canvas.drawCircle(cx, cy, 10f * thicknessScale.coerceIn(0.8f, 1.3f), fillPaint)
        canvas.drawCircle(
            cx,
            cy,
            4.5f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (config.showSecondHand) config.secondHandColorArgb else Color.BLACK
            }
        )

        if (showCenterGuide) {
            drawSelectionGuide(canvas, RectF(cx - 28f, cy - 28f, cx + 28f, cy + 28f))
        }
    }

    private fun drawStyledHand(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        degrees: Float,
        length: Float,
        width: Float,
        tail: Float,
        style: AnalogHandStyle,
        fillPaint: Paint,
        strokePaint: Paint
    ) {
        canvas.save()
        canvas.translate(cx, cy)
        canvas.rotate(degrees)
        val halfW = width * 0.5f

        when (style) {
            AnalogHandStyle.BATON -> {
                canvas.drawRoundRect(RectF(-halfW, -length, halfW, tail * 0.6f), halfW, halfW, fillPaint)
            }
            AnalogHandStyle.DAUPHINE -> {
                val path = Path().apply {
                    moveTo(0f, -length)
                    lineTo(halfW * 1.25f, 0f)
                    lineTo(0f, tail)
                    lineTo(-halfW * 1.25f, 0f)
                    close()
                }
                canvas.drawPath(path, fillPaint)
            }
            AnalogHandStyle.SWORD -> {
                val path = Path().apply {
                    moveTo(0f, -length)
                    lineTo(halfW * 1.3f, -length * 0.72f)
                    lineTo(halfW * 0.85f, tail * 0.5f)
                    lineTo(-halfW * 0.85f, tail * 0.5f)
                    lineTo(-halfW * 1.3f, -length * 0.72f)
                    close()
                }
                canvas.drawPath(path, fillPaint)
            }
            AnalogHandStyle.CHRONO_NEEDLE -> {
                val path = Path().apply {
                    moveTo(0f, -length)
                    lineTo(halfW * 0.55f, tail * 0.75f)
                    lineTo(-halfW * 0.55f, tail * 0.75f)
                    close()
                }
                canvas.drawPath(path, fillPaint)
            }
            AnalogHandStyle.SKELETON -> {
                val outer = Path().apply {
                    moveTo(0f, -length)
                    lineTo(halfW * 1.15f, -length * 0.18f)
                    lineTo(halfW * 0.7f, tail * 0.55f)
                    lineTo(-halfW * 0.7f, tail * 0.55f)
                    lineTo(-halfW * 1.15f, -length * 0.18f)
                    close()
                }
                canvas.drawPath(outer, strokePaint)
                val tip = Path().apply {
                    moveTo(0f, -length)
                    lineTo(halfW * 0.55f, -length * 0.74f)
                    lineTo(-halfW * 0.55f, -length * 0.74f)
                    close()
                }
                canvas.drawPath(tip, fillPaint)
            }
        }
        canvas.restore()
    }

    private fun resolveNumberTypeface(context: Context, config: WatchFaceEditorConfig): Typeface {
        config.customNumberFontPath?.let { path ->
            val file = File(path)
            if (file.exists()) {
                runCatching { Typeface.createFromFile(file) }.getOrNull()?.let { return it }
            }
        }
        return runCatching {
            ResourcesCompat.getFont(context, config.numberFontStyle.fontRes)
        }.getOrNull() ?: Typeface.DEFAULT_BOLD
    }

    private fun resolveTextTypeface(context: Context, config: WatchFaceEditorConfig): Typeface {
        config.customTextFontPath?.let { path ->
            val file = File(path)
            if (file.exists()) {
                runCatching { Typeface.createFromFile(file) }.getOrNull()?.let { return it }
            }
        }
        return runCatching {
            ResourcesCompat.getFont(context, config.textFontStyle.fontRes)
        }.getOrNull() ?: Typeface.DEFAULT_BOLD
    }

    private fun buildColorMatrix(brightness: Float, contrast: Float, saturation: Float): ColorMatrix {
        val satMatrix = ColorMatrix().apply { setSaturation(saturation.coerceIn(0f, 2f)) }
        val c = contrast.coerceIn(0.4f, 2f)
        val translate = (-0.5f * c + 0.5f + brightness.coerceIn(-0.5f, 0.5f)) * 255f
        val bcMatrix = ColorMatrix(
            floatArrayOf(
                c, 0f, 0f, 0f, translate,
                0f, c, 0f, 0f, translate,
                0f, 0f, c, 0f, translate,
                0f, 0f, 0f, 1f, 0f
            )
        )
        satMatrix.postConcat(bcMatrix)
        return satMatrix
    }
}
