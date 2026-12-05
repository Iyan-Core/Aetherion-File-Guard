package com.aetherion.fileguard.scan

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import com.aetherion.fileguard.core.Meta
import com.aetherion.fileguard.core.Protection
import com.aetherion.fileguard.data.FileCategory
import com.aetherion.fileguard.data.FileEntity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/** Memindai pohon folder SAF (yang dipilih pengguna) secara iteratif, tanpa rekursi dalam. */
class SafScanner(private val ctx: Context) {

    suspend fun scan(tree: Uri, scanId: Long, onBatch: suspend (List<FileEntity>) -> Unit) =
        withContext(Dispatchers.IO) {
            val resolver = ctx.contentResolver
            val key = tree.toString()
            val stack = ArrayDeque<String>()
            stack.addLast(DocumentsContract.getTreeDocumentId(tree))
            val buf = ArrayList<FileEntity>(BATCH)
            val cols = arrayOf(
                Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME, Document.COLUMN_MIME_TYPE,
                Document.COLUMN_SIZE, Document.COLUMN_LAST_MODIFIED
            )
            while (stack.isNotEmpty()) {
                ensureActive()
                val parentId = stack.removeLast()
                val location = Meta.docIdToLocation(parentId)
                if (Protection.isAndroidPrivate(Protection.normalize(location))) continue
                val parentUri = DocumentsContract.buildDocumentUriUsingTree(tree, parentId).toString()
                val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, parentId)
                try {
                    resolver.query(children, cols, null, null, null)?.use { c ->
                        while (c.moveToNext()) {
                            ensureActive()
                            val docId = c.getString(0) ?: continue
                            val name = c.getString(1) ?: continue
                            val mime = c.getString(2)
                            if (mime == Document.MIME_TYPE_DIR) {
                                stack.addLast(docId)
                                continue
                            }
                            val ext = name.substringAfterLast('.', "").lowercase()
                            buf.add(
                                FileEntity(
                                    uri = DocumentsContract.buildDocumentUriUsingTree(tree, docId).toString(),
                                    name = name,
                                    ext = ext,
                                    size = c.getLong(3),
                                    mime = mime,
                                    category = FileCategory.of(ext, mime).name,
                                    location = location,
                                    source = "SAF",
                                    sourceKey = key,
                                    parentUri = parentUri,
                                    modified = if (c.isNull(4)) null else Meta.safMillis(c.getLong(4)),
                                    scanId = scanId
                                )
                            )
                            if (buf.size >= BATCH) {
                                onBatch(buf.toList())
                                buf.clear()
                            }
                        }
                    }
                } catch (e: Exception) {
                    if (e is CancellationException) throw e
                    // folder tidak terbaca: lewati
                }
            }
            if (buf.isNotEmpty()) onBatch(buf.toList())
        }

    companion object {
        private const val BATCH = 300
    }
}
