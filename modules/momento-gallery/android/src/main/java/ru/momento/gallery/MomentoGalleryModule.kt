package ru.momento.gallery

import android.content.ContentValues
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import expo.modules.kotlin.modules.Module
import expo.modules.kotlin.modules.ModuleDefinition
import java.io.File

class MomentoGalleryModule : Module() {
  override fun definition() = ModuleDefinition {
    Name("MomentoGallery")

    AsyncFunction("saveVideo") { sourceUri: String ->
      check(Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q)
      val context = checkNotNull(appContext.reactContext)
      val uri = Uri.parse(sourceUri)
      require(uri.scheme == "file")
      val source = File(checkNotNull(uri.path)).canonicalFile
      val exportRoot = File(context.cacheDir, "momento-exports").canonicalPath + File.separator
      require(source.path.startsWith(exportRoot) && source.isFile && source.extension == "mp4")

      val values = ContentValues().apply {
        put(MediaStore.Video.Media.DISPLAY_NAME, source.name)
        put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
        put(MediaStore.Video.Media.RELATIVE_PATH, Environment.DIRECTORY_MOVIES + "/MOMENTO")
        put(MediaStore.Video.Media.IS_PENDING, 1)
      }
      val resolver = context.contentResolver
      val collection = MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
      val destination = checkNotNull(resolver.insert(collection, values))
      try {
        checkNotNull(resolver.openOutputStream(destination)).use { output ->
          source.inputStream().use { input -> input.copyTo(output) }
        }
        val published = ContentValues().apply { put(MediaStore.Video.Media.IS_PENDING, 0) }
        check(resolver.update(destination, published, null, null) == 1)
      } catch (error: Exception) {
        runCatching { resolver.delete(destination, null, null) }
        throw error
      }
    }
  }
}
