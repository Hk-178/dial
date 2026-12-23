package com.hk.dial.data.contacts

import android.content.ContentResolver
import android.content.ContentValues
import android.database.Cursor
import android.provider.ContactsContract.Data
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject

/** One Data row captured with its value types preserved so it restores exactly. */
class SavedDataRow(
    val mimeType: String,
    val columns: Map<String, SavedValue>,
)

sealed interface SavedValue {
    data object Null : SavedValue
    data class Text(val value: String) : SavedValue
    data class Number(val value: Long) : SavedValue
    data class Real(val value: Double) : SavedValue
    class Blob(val value: ByteArray) : SavedValue
}

/**
 * Reads and writes ContactsContract Data rows generically. Used to back a
 * contact up into Trash and to move a raw contact between accounts without
 * losing any row (name, numbers, emails, photo, notes, ...).
 */
object ContactDataCodec {
    /** The columns a provider accepts on insert; everything else is derived. */
    private val writableColumns: Set<String> = buildSet {
        add(Data.DATA1); add(Data.DATA2); add(Data.DATA3); add(Data.DATA4); add(Data.DATA5)
        add(Data.DATA6); add(Data.DATA7); add(Data.DATA8); add(Data.DATA9); add(Data.DATA10)
        add(Data.DATA11); add(Data.DATA12); add(Data.DATA13); add(Data.DATA14); add(Data.DATA15)
        add(Data.IS_PRIMARY); add(Data.IS_SUPER_PRIMARY)
    }

    fun readRows(resolver: ContentResolver, rawId: Long): List<SavedDataRow> {
        val rows = mutableListOf<SavedDataRow>()
        resolver.query(
            Data.CONTENT_URI,
            null,
            "${Data.RAW_CONTACT_ID} = ?",
            arrayOf(rawId.toString()),
            null,
        )?.use { cursor ->
            while (cursor.moveToNext()) {
                val mimeType = cursor.getString(cursor.getColumnIndexOrThrow(Data.MIMETYPE)) ?: continue
                val columns = linkedMapOf<String, SavedValue>()
                for (index in 0 until cursor.columnCount) {
                    val name = cursor.getColumnName(index)
                    if (name !in writableColumns) continue
                    columns[name] = when (cursor.getType(index)) {
                        Cursor.FIELD_TYPE_NULL -> SavedValue.Null
                        Cursor.FIELD_TYPE_INTEGER -> SavedValue.Number(cursor.getLong(index))
                        Cursor.FIELD_TYPE_FLOAT -> SavedValue.Real(cursor.getDouble(index))
                        Cursor.FIELD_TYPE_BLOB -> SavedValue.Blob(cursor.getBlob(index) ?: ByteArray(0))
                        else -> SavedValue.Text(cursor.getString(index).orEmpty())
                    }
                }
                rows += SavedDataRow(mimeType, columns)
            }
        }
        return rows
    }

    fun writeRows(resolver: ContentResolver, rawId: Long, rows: List<SavedDataRow>) {
        rows.forEach { row ->
            val values = ContentValues().apply {
                put(Data.RAW_CONTACT_ID, rawId)
                put(Data.MIMETYPE, row.mimeType)
                row.columns.forEach { (column, saved) ->
                    when (saved) {
                        SavedValue.Null -> Unit
                        is SavedValue.Text -> put(column, saved.value)
                        is SavedValue.Number -> put(column, saved.value)
                        is SavedValue.Real -> put(column, saved.value)
                        is SavedValue.Blob -> put(column, saved.value)
                    }
                }
            }
            resolver.insert(Data.CONTENT_URI, values)
        }
    }

    /** The first text value of [column] in a row of [mimeType], if any. */
    fun textValue(rows: List<SavedDataRow>, mimeType: String, column: String): String? =
        rows.firstOrNull { it.mimeType == mimeType }
            ?.columns?.get(column)
            ?.let { (it as? SavedValue.Text)?.value }
            ?.takeIf { it.isNotBlank() }

    fun blobValue(rows: List<SavedDataRow>, mimeType: String, column: String): ByteArray? =
        rows.firstOrNull { it.mimeType == mimeType }
            ?.columns?.get(column)
            ?.let { (it as? SavedValue.Blob)?.value }

    // ---- JSON ----

    fun rowsToJson(rows: List<SavedDataRow>): JSONArray = JSONArray().apply {
        rows.forEach { row ->
            put(
                JSONObject().apply {
                    put("mimetype", row.mimeType)
                    put(
                        "columns",
                        JSONObject().apply {
                            row.columns.forEach { (name, value) ->
                                put(name, valueToJson(value))
                            }
                        },
                    )
                },
            )
        }
    }

    fun rowsFromJson(array: JSONArray): List<SavedDataRow> = buildList {
        for (index in 0 until array.length()) {
            val row = array.getJSONObject(index)
            val mimeType = row.optString("mimetype").takeIf { it.isNotBlank() } ?: continue
            val columnsJson = row.optJSONObject("columns") ?: JSONObject()
            val columns = linkedMapOf<String, SavedValue>()
            columnsJson.keys().forEach { name ->
                columns[name] = valueFromJson(columnsJson.getJSONObject(name))
            }
            add(SavedDataRow(mimeType, columns))
        }
    }

    private fun valueToJson(value: SavedValue): JSONObject = when (value) {
        SavedValue.Null -> JSONObject().put("t", "n")
        is SavedValue.Text -> JSONObject().put("t", "s").put("v", value.value)
        is SavedValue.Number -> JSONObject().put("t", "l").put("v", value.value)
        is SavedValue.Real -> JSONObject().put("t", "d").put("v", value.value)
        is SavedValue.Blob -> JSONObject().put("t", "b").put("v", Base64.encodeToString(value.value, Base64.NO_WRAP))
    }

    private fun valueFromJson(json: JSONObject): SavedValue = when (json.optString("t")) {
        "s" -> SavedValue.Text(json.optString("v"))
        "l" -> SavedValue.Number(json.optLong("v"))
        "d" -> SavedValue.Real(json.optDouble("v"))
        "b" -> SavedValue.Blob(Base64.decode(json.optString("v"), Base64.NO_WRAP))
        else -> SavedValue.Null
    }
}
