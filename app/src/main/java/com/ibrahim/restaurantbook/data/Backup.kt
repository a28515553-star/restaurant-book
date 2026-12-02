package com.ibrahim.restaurantbook.data

import android.content.ContentValues
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import org.json.JSONArray
import org.json.JSONObject

/**
 * Whole-database backup as JSON. Restoring keeps only columns this version knows, so a backup
 * from an older version still restores (missing columns take their defaults).
 */
object Backup {
    // Parents before children, so foreign keys hold while restoring.
    private val TABLES = listOf(
        "categories", "suppliers", "employees", "expenses", "salaries", "incomes", "notes",
        "health_cards", "recurring_expenses", "supplier_payments", "waste", "cleaning_duties", "worker_phones",
    )

    fun export(db: AppDatabase): String {
        val sql = db.openHelper.readableDatabase
        val root = JSONObject()
        root.put("app", "restaurant-book")
        root.put("version", 3)
        val tables = JSONObject()
        for (table in TABLES) {
            val rows = JSONArray()
            sql.query("SELECT * FROM `$table`").use { c ->
                while (c.moveToNext()) {
                    val row = JSONObject()
                    for (i in 0 until c.columnCount) {
                        when (c.getType(i)) {
                            Cursor.FIELD_TYPE_NULL -> row.put(c.getColumnName(i), JSONObject.NULL)
                            Cursor.FIELD_TYPE_INTEGER -> row.put(c.getColumnName(i), c.getLong(i))
                            Cursor.FIELD_TYPE_FLOAT -> row.put(c.getColumnName(i), c.getDouble(i))
                            else -> row.put(c.getColumnName(i), c.getString(i))
                        }
                    }
                    rows.put(row)
                }
            }
            tables.put(table, rows)
        }
        root.put("tables", tables)
        return root.toString()
    }

    /** Replaces all data with the backup's. Throws if the file is not a backup of this app. */
    fun restore(db: AppDatabase, json: String) {
        val root = JSONObject(json)
        require(root.optString("app") == "restaurant-book") { "ليس ملف نسخة احتياطية لدفتر المطعم" }
        val tables = root.getJSONObject("tables")
        val sql = db.openHelper.writableDatabase
        db.runInTransaction {
            for (table in TABLES.reversed()) sql.execSQL("DELETE FROM `$table`")
            for (table in TABLES) {
                val known = columnsOf(db, table)
                val rows = tables.optJSONArray(table) ?: continue
                for (r in 0 until rows.length()) {
                    val row = rows.getJSONObject(r)
                    val values = ContentValues()
                    for (key in row.keys()) {
                        if (key !in known) continue
                        when (val v = row.get(key)) {
                            JSONObject.NULL -> values.putNull(key)
                            is Int -> values.put(key, v.toLong())
                            is Long -> values.put(key, v)
                            is Double -> values.put(key, v)
                            is Boolean -> values.put(key, if (v) 1L else 0L)
                            else -> values.put(key, v.toString())
                        }
                    }
                    sql.insert(table, SQLiteDatabase.CONFLICT_REPLACE, values)
                }
            }
        }
    }

    private fun columnsOf(db: AppDatabase, table: String): Set<String> =
        db.openHelper.readableDatabase.query("PRAGMA table_info(`$table`)").use { c ->
            val name = c.getColumnIndexOrThrow("name")
            buildSet { while (c.moveToNext()) add(c.getString(name)) }
        }
}
