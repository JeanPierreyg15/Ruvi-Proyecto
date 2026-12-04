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
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

class RepositoriosSupabase(
    configuracion: ConfiguracionSupabase,
    db: RuviDatabase,
    depuracion: Boolean = false,
    limpiarMiniaturas: suspend () -> Unit = {}
) {
    private val cliente = crearClienteSupabase(configuracion)
    val fotos = FotosRepository(db, cliente?.let(::FuenteFotosSupabase))
    val auth: AuthRepository = cliente?.let {
        AuthRepositorySupabase(it, BajaCuentaLocal(db)) { limpiar ->
            fotos.limpiarBaja {
                limpiarMiniaturas()
                limpiar()
            }
        }
    } ?: AuthNoConfigurada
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

private class AuthRepositorySupabase(
    private val cliente: SupabaseClient,
    private val bajas: BajaCuentaLocal,
    private val limpiarBaja: suspend (() -> Unit) -> Unit
) : AuthRepository {
    private val auth = cliente.auth
    private val bloqueoBajas = Mutex()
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

    override suspend fun eliminarCuenta(cuenta: String, correo: String, contrasena: String): ResultadoAuth =
        bloqueoBajas.withLock {
            ejecutar("No se pudo confirmar la eliminación de la cuenta.") {
                if (auth.currentUserOrNull()?.id != cuenta) {
                    return@ejecutar ResultadoAuth.Error("Vuelve a iniciar sesión para eliminar tu cuenta.")
                }
                val comprobante = withContext(Dispatchers.IO) { bajas.preparar(cuenta) }
                val respuesta = cliente.httpClient.request("${cliente.supabaseHttpUrl}/functions/v1/eliminar-cuenta") {
                    method = HttpMethod.Post
                    contentType(ContentType.Application.Json)
                    setBody(buildJsonObject {
                        put("cuenta", cuenta)
                        put("correo", correo)
                        put("contrasena", contrasena)
                        put("comprobante", comprobante)
                    }.toString())
                }
                if (respuesta.status == HttpStatusCode.OK || bajaConfirmada(comprobante)) {
                    confirmarBaja(cuenta)
                    ResultadoAuth.Exito
                } else when (respuesta.status) {
                    HttpStatusCode.Unauthorized -> ResultadoAuth.Error("La contraseña no es correcta.")
                    HttpStatusCode.TooManyRequests -> ResultadoAuth.Error("Espera un momento y vuelve a intentarlo.")
                    else -> ResultadoAuth.Error("No se pudo confirmar la baja. Vuelve a intentarlo.")
                }
            }
        }

    override suspend fun recuperarBajas() {
        bloqueoBajas.withLock {
            ejecutar("No se pudo comprobar la baja.") {
                val pendientes = withContext(Dispatchers.IO) { bajas.pendientes() }
                for ((cuenta, comprobante) in pendientes) {
                    if (bajaConfirmada(comprobante)) confirmarBaja(cuenta)
                }
                ResultadoAuth.Exito
            }
        }
    }

    private suspend fun bajaConfirmada(comprobante: String): Boolean {
        // La recuperación funciona también cuando el JWT de la cuenta eliminada ya caducó.
        val respuesta = cliente.httpClient.request("${cliente.supabaseHttpUrl}/rest/v1/rpc/baja_cuenta_confirmada") {
            method = HttpMethod.Post
            contentType(ContentType.Application.Json)
            setBody(buildJsonObject { put("p_comprobante", comprobante) }.toString())
        }
        return respuesta.status == HttpStatusCode.OK && respuesta.bodyAsText().toBooleanStrict()
    }

    private suspend fun confirmarBaja(cuenta: String) = withContext(NonCancellable + Dispatchers.IO) {
        val usuarioGuardado = auth.sessionManager.loadSessionOrNull()?.user?.id
        if ((auth.currentUserOrNull()?.id ?: usuarioGuardado) == cuenta) auth.clearSession()
        limpiarBaja { bajas.confirmar(cuenta) }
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
    override suspend fun eliminarCuenta(cuenta: String, correo: String, contrasena: String) = error
}
