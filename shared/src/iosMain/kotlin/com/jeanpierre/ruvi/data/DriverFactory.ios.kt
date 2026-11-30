package com.jeanpierre.ruvi.data

import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.driver.native.NativeSqliteDriver
import com.jeanpierre.ruvi.db.RuviDatabase

actual class DriverFactory {
    actual fun crear(): SqlDriver = NativeSqliteDriver(RuviDatabase.Schema, "ruvi.db")
}