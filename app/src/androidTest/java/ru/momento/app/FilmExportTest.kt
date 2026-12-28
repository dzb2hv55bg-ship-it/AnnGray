package ru.momento.app

import android.graphics.Color
import android.media.MediaMetadataRetriever
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Test
import ru.momento.app.ui.MomentoFilter
import ru.momento.app.ui.MomentoFilterExporter

class FilmExportTest {
    private fun sample(file: File): List<Int> {
        val reader = MediaMetadataRetriever()
        try {
            reader.setDataSource(file.path)
            val image = checkNotNull(reader.getFrameAtTime(500000L))
            try {
                check(image.width == 320 && image.height == 240)
                val duration = reader.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)!!.toLong()
                check(duration in 1900..2100)
                val count = reader.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_FRAME_COUNT)?.toInt()
                check(count != null && count in 47..49)
                return (0..6).map { image.getPixel(22 + 45*it, 50) }
            } finally { image.recycle() }
        } finally { reader.release() }
    }

    @Test fun syntheticBarsRetainGeometryTimingAndGrade() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val source = File.createTempFile("grade", ".mp4", context.cacheDir)
        try {
            val bytes = instrumentation.context.assets.open("grade-bars.mp4").use { it.readBytes() }
            source.writeBytes(bytes)
            val pixels = sample(source)
            for (preset in MomentoFilter.entries) {
                val output = runBlocking { MomentoFilterExporter.apply(context, source, preset) }
                try {
                    check(source.readBytes().contentEquals(bytes))
                    val actual = sample(output)
                    val matrix = preset.previewMatrix()
                    val errors = pixels.indices.flatMap { i ->
                        val color = pixels[i]
                        val rgb = intArrayOf(Color.red(color), Color.green(color), Color.blue(color))
                        (0..2).map { j ->
                            var expected = matrix[5*j+4]
                            for (k in 0..2) expected += matrix[5*j+k]*rgb[k]
                            kotlin.math.abs(expected.coerceIn(0f,255f) - ((actual[i] shr (16-8*j)) and 255))
                        }
                    }
                    println("grade=$preset meanError=${errors.average()} peak=${errors.maxOrNull()}")
                    check(errors.average() < 12 && errors.all { it < 32 }) { "$preset $errors" }
                } finally { if (output != source) output.delete() }
            }
        } finally { source.delete() }
    }

    @Test fun rotatedClipStaysPortrait() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val source = File.createTempFile("rotated", ".mp4", context.cacheDir)
        try {
            val bytes = instrumentation.context.assets.open("grade-portrait.mp4").use { it.readBytes() }
            source.writeBytes(bytes)
            val input = MediaMetadataRetriever()
            try {
                input.setDataSource(source.path)
                val rotation = input.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)
                check(rotation == "90" || rotation == "270") { "Expected quarter-turn fixture, got $rotation" }
            } finally { input.release() }
            val output = runBlocking { MomentoFilterExporter.apply(context, source, MomentoFilter.FILM) }
            val reader = MediaMetadataRetriever()
            try {
                reader.setDataSource(output.path)
                val image = checkNotNull(reader.getFrameAtTime(500000L))
                try {
                    check(image.width == 240 && image.height == 320) { "Portrait became ${image.width}x${image.height}" }
                    check(source.readBytes().contentEquals(bytes))
                } finally { image.recycle() }
            } finally {
                reader.release()
                if (source != output) output.delete()
            }
        } finally { source.delete() }
    }
}
