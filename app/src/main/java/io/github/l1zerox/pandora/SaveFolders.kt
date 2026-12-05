package io.github.l1zerox.pandora

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import androidx.core.net.toUri
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.io.OutputStream
import java.util.concurrent.CancellationException

data class SaveFolder(val uri: String, val name: String)

data class SaveFolders(val video: SaveFolder? = null, val audio: SaveFolder? = null) {
    fun forFormat(format: String): SaveFolder? = if(format == "MP4") video else audio
    fun withFolder(format: String, folder: SaveFolder?): SaveFolders =
        if(format == "MP4") copy(video=folder) else copy(audio=folder)

    internal fun json()=JSONObject().apply {
        video?.let { put("video",it.json()) }
        audio?.let { put("audio",it.json()) }
    }
}

private fun SaveFolder.json()=JSONObject().put("uri",uri).put("name",name)

internal fun readSaveFolders(json: JSONObject?): SaveFolders {
    fun folder(key: String): SaveFolder? {
        val item=json?.optJSONObject(key) ?: return null
        val uri=item.optString("uri").takeIf { it.startsWith("content://") } ?: return null
        return SaveFolder(uri,item.optString("name").ifBlank { "選択したフォルダー" })
    }
    return SaveFolders(folder("video"),folder("audio"))
}

internal fun saveLocationLabel(format: String, folder: SaveFolder?): String =
    folder?.name ?: "内部ストレージ/${saveRelativePath(format)}"

private const val FOLDER_ACCESS=Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
private const val FOLDER_ERROR="保存先フォルダーに書き込めません。「保存設定 → 保存先」でフォルダーを選び直してください。"

private fun folderDocument(tree: Uri): Uri {
    require(tree.scheme == "content" && DocumentsContract.isTreeUri(tree)) { FOLDER_ERROR }
    return DocumentsContract.buildDocumentUriUsingTree(tree,DocumentsContract.getTreeDocumentId(tree))
}

private fun writableFolderName(context: Context, directory: Uri): String {
    val columns=arrayOf(Document.COLUMN_DISPLAY_NAME,Document.COLUMN_MIME_TYPE,Document.COLUMN_FLAGS)
    return context.contentResolver.query(directory,columns,null,null,null)?.use { cursor ->
        check(cursor.moveToFirst() && cursor.getString(1) == Document.MIME_TYPE_DIR &&
            cursor.getInt(2) and Document.FLAG_DIR_SUPPORTS_CREATE != 0) { FOLDER_ERROR }
        cursor.getString(0).orEmpty().ifBlank { "選択したフォルダー" }
    } ?: error(FOLDER_ERROR)
}

internal fun selectSaveFolder(context: Context, tree: Uri): SaveFolder {
    val name=writableFolderName(context,folderDocument(tree))
    context.contentResolver.takePersistableUriPermission(tree,FOLDER_ACCESS)
    return SaveFolder(tree.toString(),name)
}

internal fun requireSaveFolder(context: Context, folder: SaveFolder) {
    try {
        val tree=folder.uri.toUri()
        check(context.contentResolver.persistedUriPermissions.any {
            it.uri == tree && it.isReadPermission && it.isWritePermission
        }) { FOLDER_ERROR }
        writableFolderName(context,folderDocument(tree))
    } catch(error: Exception) {
        throw IOException(FOLDER_ERROR,error)
    }
}

internal fun savedMediaMime(format: String)=if(format == "MP4") "video/mp4" else "audio/mpeg"

/** A new document is tracked only after its stream closes successfully. */
internal fun writeFolderDownload(context: Context, folder: SaveFolder, name: String, format: String,
    write: (OutputStream)->Unit, onSaved: (Uri)->Unit): String {
    val resolver=context.contentResolver
    var created: Uri?=null
    try {
        val directory=folderDocument(folder.uri.toUri())
        val uri=DocumentsContract.createDocument(resolver,directory,savedMediaMime(format),name) ?: error(FOLDER_ERROR)
        created=uri
        val stream=resolver.openOutputStream(uri,"w") ?: error(FOLDER_ERROR)
        stream.use(write)
        onSaved(uri)
        return uri.toString()
    } catch(error: Exception) {
        created?.let { uri -> runCatching {
            check(DocumentsContract.deleteDocument(resolver,uri)) { "未完了ファイルを削除できませんでした。" }
        }.onFailure { AppLog.error("保存先の一時ファイル",it) } }
        if(error is CancellationException) throw error
        throw IOException(FOLDER_ERROR,error)
    }
}

internal fun copySavedMedia(file: File, stream: OutputStream, checkTransfer: ()->Unit) {
    file.inputStream().use { input ->
        val buffer=ByteArray(256 * 1024)
        while(true) {
            checkTransfer()
            val count=input.read(buffer)
            if(count < 0) break
            stream.write(buffer,0,count)
        }
    }
}
