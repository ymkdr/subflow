package com.subflow.app.data

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract

/**
 * Finds a same-basename subtitle next to the video inside a user-granted SAF
 * folder. Android 13+ hides non-media files from MediaStore/EACCES, so a tree
 * URI is the only reliable way to read an .srt the user already has.
 */
object SidecarSubtitles {
    private val extensions = listOf(".srt", ".ass", ".ssa", ".vtt")

    fun find(context: Context, videoName: String, treeUri: String): SubtitleCueList? {
        if (treeUri.isBlank() || videoName.isBlank()) return null
        val tree = runCatching { Uri.parse(treeUri) }.getOrNull() ?: return null
        val base = videoName.substringBeforeLast('.').lowercase()
        val docId = runCatching { DocumentsContract.getTreeDocumentId(tree) }.getOrNull()
            ?: return null
        val match = findInTree(context, tree, docId, base, depth = 2) ?: return null
        val bytes = runCatching {
            context.contentResolver.openInputStream(match.uri)?.use { it.readBytes() }
        }.getOrNull() ?: return null
        val text = runCatching { SubtitleTextDecoder.decode(bytes) }.getOrNull() ?: return null
        val cues = runCatching { SubtitleParser.parse(text) }.getOrNull().orEmpty()
        if (cues.isEmpty()) return null
        return SubtitleCueList(match.name, cues)
    }

    private data class Match(val uri: Uri, val name: String)
    data class SubtitleCueList(val name: String, val cues: List<SubtitleCue>)

    private fun findInTree(
        context: Context,
        tree: Uri,
        parentDocId: String,
        base: String,
        depth: Int,
    ): Match? {
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(tree, parentDocId)
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
        )
        val rows = runCatching {
            context.contentResolver.query(childrenUri, projection, null, null, null)?.use { c ->
                buildList {
                    while (c.moveToNext()) {
                        add(
                            Triple(
                                c.getString(0),
                                c.getString(1).orEmpty(),
                                c.getString(2).orEmpty(),
                            ),
                        )
                    }
                }
            }
        }.getOrNull().orEmpty()

        val dirs = mutableListOf<String>()
        for ((docId, name, mime) in rows) {
            if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                if (depth > 0) dirs += docId
                continue
            }
            val lower = name.lowercase()
            if (!lower.startsWith(base + ".")) continue
            if (extensions.none { lower.endsWith(it) }) continue
            val uri = DocumentsContract.buildDocumentUriUsingTree(tree, docId)
            return Match(uri, name)
        }
        for (dir in dirs) {
            findInTree(context, tree, dir, base, depth - 1)?.let { return it }
        }
        return null
    }
}
