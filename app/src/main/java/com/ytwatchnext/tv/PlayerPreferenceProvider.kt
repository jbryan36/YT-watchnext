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
        val cursor = MatrixCursor(arrayOf("package_name"))
        val ctx = context ?: return cursor

        val preferred = PrefsManager(ctx).preferredPlayerPackage
        val resolvedPackage = if (!preferred.isNullOrBlank()) {
            preferred
        } else {
            WatchNextManager.resolvePackage(ctx)
        }

        if (!resolvedPackage.isNullOrBlank()) {
            cursor.addRow(arrayOf(resolvedPackage))
        }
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
