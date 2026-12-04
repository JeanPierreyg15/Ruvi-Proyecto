package com.jeanpierre.ruvi

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver

class ColaSincronizacionAndroidTest : ColaSincronizacionTest() {
    override fun crearDriver() = crearSqliteDePrueba()
}

class DescargaMapaAndroidTest : DescargaMapaTest() {
    override fun crearDriver() = crearSqliteDePrueba()
}

class ColaFotosAndroidTest : ColaFotosTest() {
    override fun crearDriver() = crearSqliteDePrueba()
}

class ColaVotosAndroidTest : ColaVotosTest() {
    override fun crearDriver() = crearSqliteDePrueba()
}

class ColaModeracionAndroidTest : ColaModeracionTest() {
    override fun crearDriver() = crearSqliteDePrueba()
}

class BajaCuentaAndroidTest : BajaCuentaTest() {
    override fun crearDriver() = crearSqliteDePrueba()
}

private fun crearSqliteDePrueba() = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY).apply {
    execute(null, "PRAGMA foreign_keys = ON", 0)
}
