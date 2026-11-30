package com.jeanpierre.ruvi.data

import app.cash.sqldelight.db.SqlDriver

expect class DriverFactory {
    fun crear(): SqlDriver
}