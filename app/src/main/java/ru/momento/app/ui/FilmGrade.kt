package ru.momento.app.ui

import kotlin.math.cos
import kotlin.math.sin

/** SDR CSS sequence from camera-presets.ts. Affine coefficient rows operate on normalized RGB. */
enum class MomentoFilter(val label: String) {
    NONE("Без фильтра"), WARM("Тёплый"), FILM("35 мм"), COOL("Холодный"), MONO("Ч/Б"), FADE("Дымка"),
    VINTAGE("Винтаж");

    private val rows by lazy {
        val identity = Array(3) { i -> FloatArray(4) { j -> if (i == j) 1f else 0f } }
        fun mix(a: Array<FloatArray>, t: Float) = Array(3) { i ->
            FloatArray(4) { j -> identity[i][j] + t * (a[i][j] - identity[i][j]) }
        }
        fun saturation(s: Float) = mix(Array(3) { floatArrayOf(.213f,.715f,.072f,0f) }, 1f-s)
        fun sepia(s: Float) = mix(arrayOf(
            floatArrayOf(.393f,.769f,.189f,0f), floatArrayOf(.349f,.686f,.168f,0f),
            floatArrayOf(.272f,.534f,.131f,0f)), s)
        fun contrast(s: Float) = Array(3) { i -> FloatArray(4) { j ->
            when (j) { i -> s; 3 -> (1f-s)/2; else -> 0f }
        } }
        fun then(first: Array<FloatArray>, second: Array<FloatArray>) = Array(3) { i ->
            FloatArray(4) { j ->
                var v = if (j == 3) second[i][3] else 0f
                for (k in 0..2) v += second[i][k] * first[k][j]
                v
            }
        }
        val c = cos(Math.toRadians(12.0)).toFloat()
        val s = sin(Math.toRadians(12.0)).toFloat()
        when (this) {
            NONE -> identity
            WARM -> then(sepia(.25f), saturation(1.15f))
            FILM -> then(sepia(.35f), contrast(1.1f))
            COOL -> then(arrayOf(
                floatArrayOf(.213f+.787f*c-.213f*s,.715f-.715f*c-.715f*s,.072f-.072f*c+.928f*s,0f),
                floatArrayOf(.213f-.213f*c+.143f*s,.715f+.285f*c+.140f*s,.072f-.072f*c-.283f*s,0f),
                floatArrayOf(.213f-.213f*c-.787f*s,.715f-.715f*c+.715f*s,.072f+.928f*c+.072f*s,0f)
            ), saturation(.85f))
            MONO -> Array(3) { floatArrayOf(.2126f,.7152f,.0722f,0f) }
            FADE -> then(contrast(.8f), saturation(.75f))
            VINTAGE -> saturation(.70f)
        }
    }

    fun previewMatrix() = FloatArray(20).also { m ->
        for (i in 0..2) {
            for (j in 0..2) m[i*5+j] = rows[i][j]
            m[i*5+4] = rows[i][3]*255
        }
        m[18] = 1f
    }

    fun glMatrix() = FloatArray(16).also { m ->
        for (i in 0..2) for (j in 0..3) m[j*4+i] = rows[i][j]
        m[15] = 1f
    }
}
