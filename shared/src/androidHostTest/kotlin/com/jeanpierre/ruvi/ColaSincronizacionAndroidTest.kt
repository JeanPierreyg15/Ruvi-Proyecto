package com.jeanpierre.ruvi

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver

class ColaSincronizacionAndroidTest : ColaSincronizacionTest() {
    override fun crearDriver() = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY).apply {
        execute(null, "PRAGMA foreign_keys = ON", 0)
    }
}
