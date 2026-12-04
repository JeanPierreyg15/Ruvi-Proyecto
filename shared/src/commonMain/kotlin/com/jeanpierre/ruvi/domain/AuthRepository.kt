package com.jeanpierre.ruvi.domain

import kotlinx.coroutines.flow.Flow

interface AuthRepository {
    val sesion: Flow<EstadoSesion>

    suspend fun registrarse(correo: String, contrasena: String): ResultadoAuth
    suspend fun iniciarSesion(correo: String, contrasena: String): ResultadoAuth
    suspend fun cerrarSesion(): ResultadoAuth
    suspend fun eliminarCuenta(cuenta: String, correo: String, contrasena: String): ResultadoAuth
    suspend fun recuperarBajas() = Unit
}

sealed interface EstadoSesion {
    data object Cargando : EstadoSesion
    data object Invitado : EstadoSesion
    data object NoConfigurada : EstadoSesion
    data class NoVerificada(val usuarioId: String?) : EstadoSesion
    data class Autenticada(val correo: String?, val usuarioId: String?) : EstadoSesion
}

sealed interface ResultadoAuth {
    data object Exito : ResultadoAuth
    data object ConfirmarCorreo : ResultadoAuth
    data class Error(val mensaje: String) : ResultadoAuth
}
