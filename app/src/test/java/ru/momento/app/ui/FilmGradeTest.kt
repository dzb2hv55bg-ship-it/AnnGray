package ru.momento.app.ui

import org.junit.Assert.*
import org.junit.Test

class FilmGradeTest {
    @Test fun normalizedShaderAndPreviewAgree() {
        for (preset in MomentoFilter.entries) {
            val p = preset.previewMatrix()
            val m = preset.glMatrix()
            for (r in 0..255 step 17) for (g in 0..255 step 17) for (b in 0..255 step 17) {
                val input = intArrayOf(r,g,b)
                for (i in 0..2) {
                    var screen = p[i*5+4]
                    var export = m[12+i]
                    for (j in 0..2) {
                        screen += input[j] * p[i*5+j]
                        export += input[j] / 255f * m[j*4+i]
                    }
                    assertEquals(screen, export*255, .001f)
                }
            }
        }
    }

    @Test fun referenceLevels() {
        assertEquals(1f, MomentoFilter.NONE.glMatrix()[0], .0001f)
        assertEquals(.2126f, MomentoFilter.MONO.glMatrix()[1], .0001f)
        assertEquals(.1f, MomentoFilter.FADE.glMatrix()[12], .0001f)
        assertEquals(-.05f, MomentoFilter.FILM.glMatrix()[13], .0001f)
        assertEquals(7, MomentoFilter.entries.map { it.glMatrix().toList() }.distinct().size)
    }
}
