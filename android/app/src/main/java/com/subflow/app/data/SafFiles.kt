package com.subflow.app.data

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract

/**
 * Minimal SAF write access for one user-granted folder tree.
 *
 * MediaStore only lets us read and trash files, so moving/renaming a download
 * into a series folder needs a tree the user granted. Everything here is
 * best-effort: a provider may refuse any single call, so each returns Boolean
 * and the screen reports the failure instead of crashing.
 */
object SafFiles {

    data class Entry(
        val docId: String,
        val uri: Uri,
        val name: String,
        val isDir: Boolean,
        val sizeBytes: Long,
    )

    fun rootDocId(tree: Uri): String? =
        runCatching { DocumentsContract.getTreeDocumentId(tree) }.getOrNull()

    fun docUri(tree: Uri, docId: String): Uri =
        DocumentsContract.buildDocumentUriUsingTree(tree, docId)

    fun parentOf(docId: String): String {
        val cut = docId.lastIndexOf('/')
        return if (cut <= 0) docId else docId.substring(0, cut)
    }

    fun children(context: Context, tree: Uri, parentDocId: String): List<Entry> {
        val uri = DocumentsContract.buildChildDocumentsUriUsingTree(tree, parentDocId)
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_SIZE,
        )
        return runCatching {
            context.contentResolver.query(uri, projection, null, null, null)?.use { c ->
                buildList {
                    while (c.moveToNext()) {
                        val id = c.getString(0) ?: continue
                        val name = c.getString(1).orEmpty()
                        val mime = c.getString(2).orEmpty()
                        val size = if (c.isNull(3)) 0L else c.getLong(3)
                        add(
                            Entry(
                                docId = id,
                                uri = docUri(tree, id),
                                name = name,
                                isDir = mime == DocumentsContract.Document.MIME_TYPE_DIR,
                                sizeBytes = size,
                            ),
                        )
                    }
                }
            }
        }.getOrNull().orEmpty()
    }

    fun createFolder(context: Context, tree: Uri, parentDocId: String, name: String): Boolean =
        runCatching {
            DocumentsContract.createDocument(
                context.contentResolver,
                docUri(tree, parentDocId),
                DocumentsContract.Document.MIME_TYPE_DIR,
                name,
            ) != null
        }.getOrDefault(false)

    fun rename(context: Context, tree: Uri, docId: String, newName: String): Boolean =
        runCatching {
            DocumentsContract.renameDocument(
                context.contentResolver,
                docUri(tree, docId),
                newName,
            ) != null
        }.getOrDefault(false)

    fun delete(context: Context, tree: Uri, docId: String): Boolean =
        runCatching {
            DocumentsContract.deleteDocument(context.contentResolver, docUri(tree, docId))
        }.getOrDefault(false)

    fun move(context: Context, tree: Uri, docId: String, targetParentDocId: String): Boolean =
        runCatching {
            DocumentsContract.moveDocument(
                context.contentResolver,
                docUri(tree, docId),
                docUri(tree, parentOf(docId)),
                docUri(tree, targetParentDocId),
            ) != null
        }.getOrDefault(false)

    /** All folders under the tree, for the "move to" picker; [depth] limits the walk. */
    fun folders(context: Context, tree: Uri, rootDocId: String, depth: Int = 3): List<Pair<String, String>> {
        val out = mutableListOf<Pair<String, String>>()
        fun walk(parentId: String, path: String, left: Int) {
            if (left < 0) return
            for (entry in children(context, tree, parentId)) {
                if (!entry.isDir) continue
                val childPath = if (path.isBlank()) entry.name else path + "/" + entry.name
                out += entry.docId to childPath
                walk(entry.docId, childPath, left - 1)
            }
        }
        walk(rootDocId, "", depth)
        return out
    }
}
