package com.jeanpierre.ruvi.data

import com.jeanpierre.ruvi.db.RuviDatabase
import com.jeanpierre.ruvi.domain.AuthRepository
import com.jeanpierre.ruvi.domain.EstadoSesion
import com.jeanpierre.ruvi.domain.ResultadoAuth
import com.jeanpierre.ruvi.domain.SincronizacionRepository
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.Auth
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.exception.AuthErrorCode
import io.github.jan.supabase.auth.exception.AuthRestException
import io.github.jan.supabase.auth.providers.builtin.Email
import io.github.jan.supabase.auth.status.SessionStatus
import io.github.jan.supabase.createSupabaseClient
import io.github.jan.supabase.exceptions.HttpRequestException
import io.github.jan.supabase.logging.LogLevel
import io.github.jan.supabase.postgrest.Postgrest
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.storage.Storage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

class RepositoriosSupabase(configuracion: ConfiguracionSupabase, db: RuviDatabase, depuracion: Boolean = false) {
    private val cliente = crearClienteSupabase(configuracion)
    val auth: AuthRepository = cliente?.let { AuthRepositorySupabase(it.auth) } ?: AuthNoConfigurada
    val fotos = FotosRepository(db, cliente?.let(::FuenteFotosSupabase))
    val votos = VotoRepository(db, cliente?.postgrest?.let(::FuenteVotosSupabase), depuracion)
    val moderacion = ModeracionRepository(db, cliente?.postgrest?.let(::FuenteModeracionSupabase), depuracion)
    val sincronizacion: SincronizacionRepository = SincronizacionRepositorySupabase(
        db, fuenteMapa = cliente?.postgrest?.let(::FuenteDescargaSupabase), depuracion = depuracion
    ) { funcion, datos ->
        checkNotNull(cliente).postgrest.rpc(funcion, datos)
    }
}

private fun crearClienteSupabase(configuracion: ConfiguracionSupabase): SupabaseClient? {
    if (!configuracion.disponible) return null

    return createSupabaseClient(configuracion.url, configuracion.claveAnon) {
        defaultLogLevel = LogLevel.NONE
        install(Auth) {
            autoLoadFromStorage = true
            autoSaveToStorage = true
            alwaysAutoRefresh = true
        }
        install(Postgrest)
        install(Storage)
    }
}

private class AuthRepositorySupabase(private val auth: Auth) : AuthRepository {
    override val sesion = auth.sessionStatus.map { estado ->
        when (estado) {
            SessionStatus.Initializing -> EstadoSesion.Cargando
            is SessionStatus.NotAuthenticated -> EstadoSesion.Invitado
            is SessionStatus.RefreshFailure -> {
                // La identidad guardada solo autoriza preparar acciones locales mientras se renueva el token.
                val usuario = try {
                    auth.sessionManager.loadSessionOrNull()?.user?.id
                } catch (cancelacion: CancellationException) {
                    throw cancelacion
                } catch (_: Exception) {
                    null
                }
                EstadoSesion.NoVerificada(usuario)
            }
            is SessionStatus.Authenticated ->
                EstadoSesion.Autenticada(estado.session.user?.email, estado.session.user?.id)
        }
    }.distinctUntilChanged()

    override suspend fun registrarse(correo: String, contrasena: String): ResultadoAuth =
        ejecutar("No se pudo crear la cuenta.") {
            auth.signUpWith(Email) {
                email = correo.trim()
                password = contrasena
            }
            if (auth.currentSessionOrNull() == null) ResultadoAuth.ConfirmarCorreo else ResultadoAuth.Exito
        }

    override suspend fun iniciarSesion(correo: String, contrasena: String): ResultadoAuth =
        ejecutar("No se pudo iniciar sesión.") {
            auth.signInWith(Email) {
                email = correo.trim()
                password = contrasena
            }
            ResultadoAuth.Exito
        }

    override suspend fun cerrarSesion(): ResultadoAuth = ejecutar("No se pudo cerrar la sesión.") {
        try {
            auth.signOut()
        } catch (_: HttpRequestException) {
            // Aunque no se pueda revocar en el servidor, el teléfono olvida la sesión.
            auth.clearSession()
        }
        ResultadoAuth.Exito
    }

    private suspend fun ejecutar(fallo: String, operacion: suspend () -> ResultadoAuth): ResultadoAuth =
        try {
            operacion()
        } catch (cancelacion: CancellationException) {
            throw cancelacion
        } catch (error: AuthRestException) {
            val mensaje = when (error.errorCode) {
                AuthErrorCode.InvalidCredentials -> "El correo o la contraseña no son correctos."
                AuthErrorCode.EmailNotConfirmed -> "Confirma tu correo antes de iniciar sesión."
                AuthErrorCode.UserAlreadyExists, AuthErrorCode.EmailExists ->
                    "Ya existe una cuenta con este correo. Intenta iniciar sesión."
                AuthErrorCode.WeakPassword -> "La contraseña no cumple los requisitos de seguridad."
                AuthErrorCode.EmailAddressInvalid -> "Ingresa un correo electrónico válido."
                AuthErrorCode.SignupDisabled, AuthErrorCode.EmailProviderDisabled ->
                    "El acceso por correo no está disponible en este momento."
                AuthErrorCode.OverEmailSendRateLimit, AuthErrorCode.OverRequestRateLimit ->
                    "Hubo demasiados intentos. Espera un momento y vuelve a intentar."
                else -> "$fallo Vuelve a intentarlo."
            }
            ResultadoAuth.Error(mensaje)
        } catch (_: HttpRequestException) {
            ResultadoAuth.Error("No hay conexión con el servicio. Revisa tu internet y vuelve a intentar.")
        } catch (_: Exception) {
            ResultadoAuth.Error("$fallo Vuelve a intentarlo.")
        }
}

private object AuthNoConfigurada : AuthRepository {
    override val sesion = flowOf(EstadoSesion.NoConfigurada)
    private val error = ResultadoAuth.Error("El acceso a la cuenta no está configurado en esta instalación.")

    override suspend fun registrarse(correo: String, contrasena: String) = error
    override suspend fun iniciarSesion(correo: String, contrasena: String) = error
    override suspend fun cerrarSesion() = error
}
