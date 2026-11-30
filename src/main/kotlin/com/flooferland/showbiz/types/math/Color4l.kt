package com.flooferland.showbiz.types.math

import com.flooferland.showbiz.utils.lerp
import kotlin.math.min

/** Linear RGB color */
data class Color4l(var r: Float = 0f, var g: Float = 0f, var b: Float = 0f, var a: Float = 1f) {
    init {
        r = r.coerceIn(0f, 1f)
        g = g.coerceIn(0f, 1f)
        b = b.coerceIn(0f, 1f)
        a = a.coerceIn(0f, 1f)
    }

    val luminance: Double get() = (0.2126 * r) + (0.7152 * g) + (0.0722 * b)
    fun toSRGB() = Color4(
        ColorMath.linearToSrgb(r),
        ColorMath.linearToSrgb(g),
        ColorMath.linearToSrgb(b),
        ColorMath.linearToSrgb(a)
    )

    fun assign(other: Color4l) {
        r = other.r
        g = other.g
        b = other.b
        a = other.a
    }

    operator fun times(value: Float) = Color4l(r * value, g * value, b * value)
    operator fun div(value: Float) = min(1f, value).let { value -> Color4l(r * value, g * value, b * value) }

    operator fun timesAssign(value: Float) = assign(this * value)
    operator fun divAssign(value: Float) = assign(this / value)

    operator fun plusAssign(o: Color4l) {
        r = (r + o.r).coerceIn(0f, 1f)
        g = (g + o.g).coerceIn(0f, 1f)
        b = (b + o.b).coerceIn(0f, 1f)
    }
    operator fun timesAssign(o: Color4l) {
        r = (r * o.r).coerceIn(0f, 1f)
        g = (g * o.g).coerceIn(0f, 1f)
        b = (b * o.b).coerceIn(0f, 1f)
    }


    fun darken(value: Float): Color4l {
        val factor = value.coerceIn(0f, 1f);
        return Color4l(r - factor, g - factor, b - factor)
    }

    fun lighten(value: Float): Color4l {
        val factor = value.coerceIn(0f, 1f);
        return Color4l(r + factor, g + factor, b + factor)
    }

    fun lerp(other: Color4l, delta: Float) = Color4l(
        r = lerp(r, other.r, delta),
        g = lerp(g, other.g, delta),
        b = lerp(b, other.b, delta),
    )

    companion object {
        val ZERO get() = Color4l()

        val WHITE get() = Color4l(1f, 1f, 1f)
        val BLACK get() = Color4l(0f, 0f, 0f)

        val RED get() = Color4l(1f, 0f, 0f)
        val GREEN get() = Color4l(0f, 1f, 0f)
        val BLUE get() = Color4l(0f, 0f, 1f)
    }
}