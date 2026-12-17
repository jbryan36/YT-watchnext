package com.ytwatchnext.tv

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri

class PlayerPreferenceProvider : ContentProvider() {

    override fun onCreate(): Boolean = true

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?
    ): Cursor {
        val columns = arrayOf("package_name", "imdb_key", "addon_url")
        val cursor = MatrixCursor(columns)
        val ctx = context ?: return cursor

        val prefs = PrefsManager(ctx)
        val resolvedPackage = if (!prefs.preferredPlayerPackage.isNullOrBlank()) {
            prefs.preferredPlayerPackage
        } else {
            WatchNextManager.resolvePackage(ctx)
        }.orEmpty()

        cursor.addRow(
            arrayOf(
                resolvedPackage,
                prefs.imdbKey,
                prefs.addonUrl
            )
        )
        return cursor
    }

    override fun getType(uri: Uri): String =
        "vnd.android.cursor.item/vnd.com.ytwatchnext.tv.player"

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0

    override fun update(
        uri: Uri,
        values: ContentValues?,
        selection: String?,
        selectionArgs: Array<out String>?
    ): Int = 0
}
