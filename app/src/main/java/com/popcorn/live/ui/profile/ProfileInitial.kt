package com.popcorn.live.ui.profile

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.Region
import android.graphics.RegionIterator
import android.graphics.Shader
import android.graphics.Typeface
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.keyframes
import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntSize
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.createBitmap
import androidx.core.graphics.withSave
import com.popcorn.live.R
import com.popcorn.live.ui.theme.PopcornMotion
import com.popcorn.live.user.ProfileTheme
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

@Composable
internal fun ProfileInitial(
    letter: Char,
    theme: ProfileTheme,
    modifier: Modifier = Modifier,
    badge: Boolean = true,
) {
    val context = LocalContext.current
    val font = remember(context, theme) {
        when (theme) {
            ProfileTheme.ART_DECO, ProfileTheme.WESTERN -> Typeface.create(Typeface.SERIF, Typeface.BOLD)
            else -> ResourcesCompat.getFont(context, R.font.geist_bold)
        }
    }
    val surface = if (badge) modifier else {
        val motion = rememberCoroutineScope().coroutineContext[MotionDurationScale]
        val entry = remember(letter, theme) { Animatable(if (motion?.scaleFactor == 0f) 1f else 0f) }
        LaunchedEffect(entry) {
            entry.animateTo(1f, keyframes {
                durationMillis = 365
                0f at 0 using PopcornMotion.Easing
                1.16f at 220 using PopcornMotion.Easing
            })
        }
        modifier.graphicsLayer {
            transformOrigin = TransformOrigin(.55f, .85f)
            alpha = entry.value.coerceAtMost(1f)
            scaleX = .78f + .22f * entry.value
            scaleY = scaleX
            rotationZ = -8f * (1f - entry.value)
            translationY = size.height * .084f * (1f - entry.value)
        }
    }
    // Rasterize once per glyph and size. The projector only animates the resulting layer.
    Spacer(surface.drawWithCache {
        val side = size.minDimension.toInt().coerceAtLeast(1)
        val pixels = side.coerceAtMost(640)
        val bitmap = createBitmap(pixels, pixels)
        val canvas = Canvas(bitmap)
        canvas.scale(pixels / 480f, pixels / 480f)
        if (badge) {
            canvas.drawMedallion(theme)
            canvas.scale(.88f, .88f, 240f, 240f)
        }
        canvas.drawLetter(letter.uppercaseChar(), theme, font)
        val art = bitmap.asImageBitmap()
        onDrawBehind { drawImage(art, dstSize = IntSize(side, side)) }
    })
}

private fun palette(vararg rgb: Int) = IntArray(rgb.size) { Color.BLACK or rgb[it] }

private fun gradient(top: Float, bottom: Float, colors: IntArray) =
    LinearGradient(0f, top, 0f, bottom, colors, null, Shader.TileMode.CLAMP)

private fun Canvas.drawMedallion(theme: ProfileTheme) = withSave {
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    val colors = when (theme) {
        ProfileTheme.PREMIERE -> palette(0x400410, 0x8c0a20, 0x200009)
        ProfileTheme.NEON -> palette(0x0a1034, 0x16032a, 0x081328)
        ProfileTheme.ART_DECO -> palette(0x03342c, 0x095944, 0x001617)
        ProfileTheme.COSMOS -> palette(0x031535, 0x08182f, 0x0068b6)
        ProfileTheme.WESTERN -> palette(0x91360e, 0xda4c1e, 0xffb645)
        ProfileTheme.GIVRE -> palette(0x401170, 0x6d36a1, 0xe48ec6)
    }
    paint.shader = gradient(0f, 480f, colors)
    drawCircle(240f, 240f, 239f, paint)
    paint.shader = null
    clipPath(Path().apply { addCircle(240f, 240f, 239f, Path.Direction.CW) })
    when (theme) {
        ProfileTheme.PREMIERE -> {
            paint.shader = LinearGradient(0f, 0f, 40f, 7f, 0xcc190002.toInt(), 0x1aff5265, Shader.TileMode.MIRROR)
            drawPaint(paint)
        }
        ProfileTheme.ART_DECO -> {
            paint.color = 0x208cfad1
            paint.strokeWidth = 4f
            for (i in -9..9) drawLine(240f, 510f, 240f + 640f * sin(i * .18f), 510f - 640f * cos(i * .18f), paint)
        }
        ProfileTheme.WESTERN -> {
            paint.color = 0xffffea97.toInt()
            drawCircle(372f, 321f, 79f, paint)
            val hills = palette(0xc56030, 0x973c20, 0x642314)
            hills.forEachIndexed { i, color ->
                paint.color = color
                val ridge = Path().apply {
                    moveTo(0f, 480f)
                    for (x in 0..490 step 9) {
                        lineTo(x.toFloat(), 365f + i * 39 + cos(x * .024f + i) * 24 + sin(x * .046f) * 8)
                    }
                    lineTo(490f, 480f)
                }
                drawPath(ridge, paint)
            }
        }
        ProfileTheme.NEON, ProfileTheme.COSMOS, ProfileTheme.GIVRE -> {
            val random = Random(12)
            repeat(if (theme == ProfileTheme.NEON) 30 else 88) { i ->
                val x = random.nextFloat() * 480f
                val y = random.nextFloat() * 480f
                if (theme == ProfileTheme.NEON) {
                    val color = if (i % 2 == 0) 0x78f82265 else 0x884b9dff.toInt()
                    paint.shader = RadialGradient(x, y, 25f, color, 0, Shader.TileMode.CLAMP)
                    drawCircle(x, y, 25f, paint)
                } else {
                    paint.color = 0x80fbfdff.toInt()
                    drawCircle(x, y, 1f + (i % 3) * .62f, paint)
                }
            }
            if (theme == ProfileTheme.COSMOS) {
                paint.color = 0xffecfcff.toInt()
                drawCircle(240f, 905f, 495f, paint)
                paint.color = 0xff275698.toInt()
                drawCircle(240f, 915f, 495f, paint)
                paint.color = 0xff14315f.toInt()
                drawCircle(240f, 930f, 495f, paint)
            }
        }
    }
    paint.shader = null
    paint.color = 0x42ffffff
    paint.style = Paint.Style.STROKE
    paint.strokeWidth = 3f
    drawCircle(240f, 240f, 237f, paint)
}

private fun Canvas.drawLetter(letter: Char, theme: ProfileTheme, font: Typeface?) {
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = font
        textSize = 320f
        strokeJoin = if (theme == ProfileTheme.PREMIERE) Paint.Join.ROUND else Paint.Join.BEVEL
    }
    val glyph = Path()
    paint.getTextPath(letter.toString(), 0, 1, 0f, 0f, glyph)
    val bounds = glyph.asComposePath().getBounds()
    if (bounds.isEmpty) return
    glyph.transform(Matrix().apply {
        setTranslate(-bounds.center.x, -bounds.center.y)
        postScale(minOf(323f / bounds.width, 1.39f), 305f / bounds.height)
        postTranslate(240f, 235f)
    })

    fun layer(stroke: Float, color: Int = Color.WHITE, shader: Shader? = null, depth: Float = 0f) = withSave {
        translate(depth * .53f, depth)
        paint.style = if (stroke == 0f) Paint.Style.FILL else Paint.Style.STROKE
        paint.strokeWidth = stroke
        paint.color = color
        paint.shader = shader
        drawPath(glyph, paint)
    }
    val brass = palette(0xfff3ab, 0xbe6814, 0xffd475, 0x994610, 0xffc14c, 0xfff4b5, 0xae630a, 0xffdd82)
    when (theme) {
        ProfileTheme.PREMIERE -> {
            layer(24f, 0xff5b1a07.toInt(), depth = 19f)
            layer(24f, 0xffaf4108.toInt(), depth = 12f)
            layer(28f, 0xff631900.toInt())
            layer(24f, 0xfffaf0b2.toInt())
            layer(20f, shader = gradient(82f, 388f, brass))
            layer(12f, 0xff762205.toInt())
            layer(8f, 0xfffb772e.toInt())
            val enamel = palette(0xfc5018, 0xbb1706, 0x7c0609, 0xce1d05, 0x811307)
            layer(0f, shader = gradient(82f, 388f, enamel))
            drawBulbs(glyph)
        }
        ProfileTheme.NEON -> {
            val neon = LinearGradient(
                89f, 82f, 390f, 389f,
                palette(0x47e9ff, 0x50c7ff, 0xbd64ff, 0xff218c),
                null, Shader.TileMode.CLAMP,
            )
            layer(0f, 0xff100b29.toInt())
            layer(21f, 0xff070412.toInt(), depth = 8f)
            paint.setShadowLayer(28f, 0f, 0f, 0xff9355ff.toInt())
            layer(18f, shader = neon)
            paint.setShadowLayer(11f, 0f, 0f, 0xff9355ff.toInt())
            layer(14f, shader = neon)
            paint.clearShadowLayer()
            layer(5f, 0xfffffaff.toInt())
        }
        else -> {
            val (side, face) = when (theme) {
                ProfileTheme.ART_DECO -> 0xff763700.toInt() to brass
                ProfileTheme.COSMOS -> 0xff192539.toInt() to
                    palette(0x86a2ce, 0xffffff, 0x627fa0, 0xf4fbff, 0xacc9e2, 0x4e5979, 0xe0f5ff)
                ProfileTheme.WESTERN -> 0xff601f08.toInt() to palette(0xe7a764, 0xfff5ba, 0xffda81, 0xf5ae65)
                else -> 0xff68277c.toInt() to palette(0xeacfff, 0xa995ff, 0xffffff, 0xb0def9, 0x97539d, 0xfcdeff)
            }
            layer(19f, side, depth = 16f)
            layer(19f, side, depth = 8f)
            layer(22f, face.first())
            layer(17f, shader = gradient(388f, 82f, face))
            layer(8f, 0xff301517.toInt())
            layer(5f, face[1])
            layer(0f, shader = gradient(82f, 388f, face))
            clipPath(glyph)
            if (theme == ProfileTheme.ART_DECO) {
                paint.shader = LinearGradient(0f, 0f, 5f, 0f, 0x66442800, 0x61fff1aa, Shader.TileMode.MIRROR)
                drawPaint(paint)
            } else if (theme == ProfileTheme.GIVRE) {
                val random = Random(5)
                paint.shader = null
                repeat(50) { i ->
                    val x = 80f + random.nextFloat() * 320f
                    val y = 80f + random.nextFloat() * 310f
                    paint.color = if (i % 2 == 0) 0x38ffffff else 0x2a786bf5
                    drawPath(Path().apply {
                        moveTo(x, y)
                        repeat(2) { lineTo(x + random.nextInt(-90, 90), y + random.nextInt(-90, 90)) }
                    }, paint)
                }
            }
        }
    }
}

private fun Canvas.drawBulbs(glyph: Path) {
    // Place the bulbs furthest from the edge first, then fill narrower strokes.
    val clip = Region(0, 0, 480, 480)
    val face = Region().apply { setPath(glyph, clip) }
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    val border = Path()
    val strip = Rect()
    val lamps = mutableListOf<Pair<Int, Int>>()
    for (inset in 38 downTo 16 step 4) {
        paint.strokeWidth = 2f * inset
        paint.getFillPath(glyph, border)
        val interior = Region().apply { setPath(border, clip) }
        interior.op(face, Region.Op.REVERSE_DIFFERENCE)
        val rows = RegionIterator(interior)
        while (rows.next(strip)) {
            for (y in strip.top until strip.bottom step 5) {
                for (x in strip.left until strip.right step 5) {
                    if (lamps.none { (a, b) -> (x - a) * (x - a) + (y - b) * (y - b) < 44 * 44 }) {
                        lamps += x to y
                    }
                }
            }
        }
    }
    paint.style = Paint.Style.FILL
    paint.shader = RadialGradient(
        0f, 0f, 29f, intArrayOf(0xffffffef.toInt(), 0xfffff1a2.toInt(), 0xffffaf30.toInt(), 0x00ffd44d),
        floatArrayOf(0f, .31f, .4f, 1f), Shader.TileMode.CLAMP,
    )
    lamps.forEach { (x, y) ->
        withSave {
            translate(x.toFloat(), y.toFloat())
            drawCircle(0f, 0f, 29f, paint)
        }
    }
}
