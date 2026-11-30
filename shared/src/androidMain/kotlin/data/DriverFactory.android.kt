package com.jeanpierre.ruvi.data

import android.content.Context
import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.driver.android.AndroidSqliteDriver
import com.jeanpierre.ruvi.db.RuviDatabase

actual class DriverFactory(private val context: Context) {
    actual fun crear(): SqlDriver =
        AndroidSqliteDriver(RuviDatabase.Schema, context, "ruvi.db")
}

