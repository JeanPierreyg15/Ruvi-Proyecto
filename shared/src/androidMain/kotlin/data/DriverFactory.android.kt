package com.jeanpierre.ruvi.data

import android.content.Context
import androidx.sqlite.db.SupportSQLiteDatabase
import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.driver.android.AndroidSqliteDriver
import com.jeanpierre.ruvi.db.RuviDatabase

actual class DriverFactory(private val context: Context) {
    actual fun crear(): SqlDriver =
        AndroidSqliteDriver(
            RuviDatabase.Schema,
            context,
            "ruvi.db",
            callback = object : AndroidSqliteDriver.Callback(RuviDatabase.Schema) {
                override fun onOpen(db: SupportSQLiteDatabase) {
                    super.onOpen(db)
                    db.setForeignKeyConstraintsEnabled(true)
                }
            }
        )
}

