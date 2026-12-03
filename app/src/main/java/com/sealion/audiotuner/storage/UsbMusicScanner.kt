package com.sealion.audiotuner.storage

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import androidx.documentfile.provider.DocumentFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

data class TrackItem(
    val id: String,
    val uri: Uri,
    val title: String,
    val artist: String,
    val folderName: String,
    val formatTag: String,
    val isLossless: Boolean,
    val sizeBytes: Long = 0L
)

data class ScanResult(
    val tracks: List<TrackItem>,
    val sourceSummary: String,
    val detectedUsbMounts: List<String>
)

/**
 * 比亚迪 DiLink 车机 U 盘 / 本地无损音乐扫描器
 * 同时支持：
 * 1. 自动扫描车机挂载的 U 盘目录（/storage/*, /mnt/media_rw/* 等）与 MediaStore
 * 2. 通过系统 SAF 文件夹授权递归扫描 U 盘目录（兼容 Android 12/13 严格分区存储）
 */
object UsbMusicScanner {

    private val SUPPORTED_EXTENSIONS = setOf(
        "flac", "wav", "mp3", "m4a", "aac", "ogg", "opus", "alac", "aiff", "aif"
    )

    private val LOSSLESS_EXTENSIONS = setOf("flac", "wav", "alac", "aiff", "aif")

    suspend fun scanAutomatic(context: Context): ScanResult = withContext(Dispatchers.IO) {
        val seenKeys = LinkedHashSet<String>()
        val results = ArrayList<TrackItem>()
        val usbMounts = detectUsbMountRoots()

        // 1. 优先直接扫描车机挂载的 U 盘目录
        for (root in usbMounts) {
            scanFileTree(root, root.name, results, seenKeys, maxDepth = 5)
        }

        // 2. 补充扫描 Android MediaStore 音频索引（包含系统已索引的 U 盘与车机内置音乐）
        scanMediaStore(context, results, seenKeys)

        val sorted = results.sortedWith(
            compareByDescending<TrackItem> { it.isLossless }
                .thenBy { it.folderName.lowercase() }
                .thenBy { it.title.lowercase() }
        )

        val summary = buildString {
            if (usbMounts.isNotEmpty()) {
                append("检测到 U 盘: ${usbMounts.joinToString { it.name }} · ")
            }
            append("共找到 ${sorted.size} 首歌曲（无损 ${sorted.count { it.isLossless }} 首）")
        }

        ScanResult(
            tracks = sorted,
            sourceSummary = summary,
            detectedUsbMounts = usbMounts.map { it.absolutePath }
        )
    }

    suspend fun scanDocumentTree(context: Context, treeUri: Uri): ScanResult = withContext(Dispatchers.IO) {
        val rootDoc = DocumentFile.fromTreeUri(context, treeUri)
        val results = ArrayList<TrackItem>()
        if (rootDoc != null && rootDoc.exists()) {
            val rootName = rootDoc.name ?: "U 盘目录"
            walkDocumentTree(rootDoc, rootName, results, depth = 0, maxDepth = 6)
        }

        val sorted = results.sortedWith(
            compareByDescending<TrackItem> { it.isLossless }
                .thenBy { it.folderName.lowercase() }
                .thenBy { it.title.lowercase() }
        )

        val label = rootDoc?.name ?: "已选文件夹"
        ScanResult(
            tracks = sorted,
            sourceSummary = "已加载「$label」· 共 ${sorted.size} 首（无损 ${sorted.count { it.isLossless }} 首）",
            detectedUsbMounts = listOf(label)
        )
    }

    private fun detectUsbMountRoots(): List<File> {
        val candidates = ArrayList<File>()
        val parentDirs = listOf(
            File("/storage"),
            File("/mnt/media_rw"),
            File("/mnt/usb_storage"),
            File("/mnt/udisk")
        )
        for (parent in parentDirs) {
            if (!parent.exists() || !parent.isDirectory) continue
            val children = parent.listFiles() ?: continue
            for (child in children) {
                val name = child.name.lowercase()
                if (name == "emulated" || name == "self" || name.startsWith(".")) continue
                if (child.isDirectory && child.canRead()) {
                    candidates.add(child)
                }
            }
        }
        return candidates.distinctBy { it.canonicalPath }
    }

    private fun scanFileTree(
        dir: File,
        folderLabel: String,
        out: MutableList<TrackItem>,
        seenKeys: MutableSet<String>,
        maxDepth: Int,
        currentDepth: Int = 0
    ) {
        if (currentDepth > maxDepth || !dir.canRead()) return
        val files = dir.listFiles() ?: return
        for (file in files) {
            if (file.name.startsWith(".")) continue
            if (file.isDirectory) {
                scanFileTree(file, file.name, out, seenKeys, maxDepth, currentDepth + 1)
            } else if (file.isFile) {
                val ext = file.extension.lowercase()
                if (ext !in SUPPORTED_EXTENSIONS) continue
                val key = "${file.name.lowercase()}_${file.length()}"
                if (!seenKeys.add(key)) continue

                val parsed = parseTitleAndArtist(file.nameWithoutExtension)
                out.add(
                    TrackItem(
                        id = file.absolutePath,
                        uri = Uri.fromFile(file),
                        title = parsed.first,
                        artist = parsed.second,
                        folderName = folderLabel,
                        formatTag = ext.uppercase(),
                        isLossless = ext in LOSSLESS_EXTENSIONS,
                        sizeBytes = file.length()
                    )
                )
            }
        }
    }

    private fun walkDocumentTree(
        dir: DocumentFile,
        folderLabel: String,
        out: MutableList<TrackItem>,
        depth: Int,
        maxDepth: Int
    ) {
        if (depth > maxDepth) return
        val children = try {
            dir.listFiles()
        } catch (_: Throwable) {
            emptyArray()
        }
        for (child in children) {
            val name = child.name ?: continue
            if (name.startsWith(".")) continue
            if (child.isDirectory) {
                walkDocumentTree(child, name, out, depth + 1, maxDepth)
            } else if (child.isFile) {
                val dot = name.lastIndexOf('.')
                if (dot <= 0) continue
                val ext = name.substring(dot + 1).lowercase()
                if (ext !in SUPPORTED_EXTENSIONS) continue

                val baseName = name.substring(0, dot)
                val parsed = parseTitleAndArtist(baseName)
                out.add(
                    TrackItem(
                        id = child.uri.toString(),
                        uri = child.uri,
                        title = parsed.first,
                        artist = parsed.second,
                        folderName = folderLabel,
                        formatTag = ext.uppercase(),
                        isLossless = ext in LOSSLESS_EXTENSIONS,
                        sizeBytes = child.length()
                    )
                )
            }
        }
    }

    private fun scanMediaStore(
        context: Context,
        out: MutableList<TrackItem>,
        seenKeys: MutableSet<String>
    ) {
        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.DISPLAY_NAME,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.SIZE,
            MediaStore.Audio.Media.BUCKET_DISPLAY_NAME
        )

        val cursor = try {
            context.contentResolver.query(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                projection,
                "${MediaStore.Audio.Media.IS_MUSIC} != 0 OR ${MediaStore.Audio.Media.SIZE} > 500000",
                null,
                "${MediaStore.Audio.Media.TITLE} ASC"
            )
        } catch (_: Throwable) {
            null
        } ?: return

        cursor.use { c ->
            val idIdx = c.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
            val nameIdx = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DISPLAY_NAME)
            val titleIdx = c.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
            val artistIdx = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
            val sizeIdx = c.getColumnIndexOrThrow(MediaStore.Audio.Media.SIZE)
            val bucketIdx = c.getColumnIndex(MediaStore.Audio.Media.BUCKET_DISPLAY_NAME)

            while (c.moveToNext()) {
                val displayName = c.getString(nameIdx) ?: continue
                val dot = displayName.lastIndexOf('.')
                if (dot <= 0) continue
                val ext = displayName.substring(dot + 1).lowercase()
                if (ext !in SUPPORTED_EXTENSIONS) continue

                val size = c.getLong(sizeIdx)
                val key = "${displayName.lowercase()}_$size"
                if (!seenKeys.add(key)) continue

                val id = c.getLong(idIdx)
                val contentUri = ContentUris.withAppendedId(
                    MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                    id
                )
                val rawTitle = c.getString(titleIdx)?.takeIf { it.isNotBlank() }
                    ?: displayName.substring(0, dot)
                val rawArtist = c.getString(artistIdx)
                    ?.takeIf { it.isNotBlank() && it != "<unknown>" }
                    ?: parseTitleAndArtist(displayName.substring(0, dot)).second
                val folder = if (bucketIdx >= 0) {
                    c.getString(bucketIdx) ?: "本地音乐"
                } else {
                    "本地音乐"
                }

                out.add(
                    TrackItem(
                        id = contentUri.toString(),
                        uri = contentUri,
                        title = rawTitle,
                        artist = rawArtist,
                        folderName = folder,
                        formatTag = ext.uppercase(),
                        isLossless = ext in LOSSLESS_EXTENSIONS,
                        sizeBytes = size
                    )
                )
            }
        }
    }

    private fun parseTitleAndArtist(fileNameWithoutExt: String): Pair<String, String> {
        val separators = listOf(" - ", " – ", "—")
        for (sep in separators) {
            val idx = fileNameWithoutExt.indexOf(sep)
            if (idx > 0 && idx + sep.length < fileNameWithoutExt.length) {
                val artist = fileNameWithoutExt.substring(0, idx).trim()
                val title = fileNameWithoutExt.substring(idx + sep.length).trim()
                if (title.isNotEmpty() && artist.isNotEmpty()) {
                    return title to artist
                }
            }
        }
        return fileNameWithoutExt.trim() to "无损音源"
    }
}
