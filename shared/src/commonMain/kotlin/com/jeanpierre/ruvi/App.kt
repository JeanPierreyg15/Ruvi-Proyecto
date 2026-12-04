package com.jeanpierre.ruvi

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.jeanpierre.ruvi.data.AjustesRepository
import com.jeanpierre.ruvi.data.CupoFotosAgotado
import com.jeanpierre.ruvi.data.ModeracionRepository
import com.jeanpierre.ruvi.data.RutaRepository
import com.jeanpierre.ruvi.data.VotoRepository
import com.jeanpierre.ruvi.data.hayPendientesDeOtraCuenta
import com.jeanpierre.ruvi.data.visiblesPara
import com.jeanpierre.ruvi.domain.AuthRepository
import com.jeanpierre.ruvi.domain.EstadoSesion
import com.jeanpierre.ruvi.domain.Grabador
import com.jeanpierre.ruvi.domain.EstilosMapa
import com.jeanpierre.ruvi.domain.MapaSinConexion
import com.jeanpierre.ruvi.domain.ResultadoAuth
import com.jeanpierre.ruvi.domain.SincronizacionRepository
import com.jeanpierre.ruvi.domain.Tema
import com.jeanpierre.ruvi.ui.AjustarContrasteBarras
import com.jeanpierre.ruvi.ui.BienvenidaGrabacion
import com.jeanpierre.ruvi.ui.ConfirmarBajaCuenta
import com.jeanpierre.ruvi.ui.DetalleRuta
import com.jeanpierre.ruvi.ui.DetalleLinea
import com.jeanpierre.ruvi.ui.FormularioRuta
import com.jeanpierre.ruvi.ui.GaleriaFotos
import com.jeanpierre.ruvi.ui.MarcoNavegacion
import com.jeanpierre.ruvi.ui.LocalConfiguracionMapa
import com.jeanpierre.ruvi.ui.ConfiguracionMapaVisual
import com.jeanpierre.ruvi.ui.MotivoAcceso
import com.jeanpierre.ruvi.ui.Navegador
import com.jeanpierre.ruvi.ui.Pantalla
import com.jeanpierre.ruvi.ui.PantallaAcceso
import com.jeanpierre.ruvi.ui.PantallaAjustes
import com.jeanpierre.ruvi.ui.PantallaGrabar
import com.jeanpierre.ruvi.ui.PantallaMisAportes
import com.jeanpierre.ruvi.ui.PantallaPrincipal
import com.jeanpierre.ruvi.ui.PantallaSolicitudes
import com.jeanpierre.ruvi.ui.PantallaRevisionModeracion
import com.jeanpierre.ruvi.ui.RecorridoLinea
import com.jeanpierre.ruvi.ui.ServiciosFotos
import com.jeanpierre.ruvi.ui.descripcionAccion
import com.jeanpierre.ruvi.ui.requiereAvisoDePermisos
import com.jeanpierre.ruvi.ui.sinConexion
import com.jeanpierre.ruvi.ui.tema.TemaRuvi
import com.jeanpierre.ruvi.util.sugerirLinea
import kotlin.time.Clock
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun App(
    grabador: Grabador,
    repositorio: RutaRepository,
    ajustes: AjustesRepository,
    auth: AuthRepository,
    sincronizacion: SincronizacionRepository,
    votos: VotoRepository,
    moderacion: ModeracionRepository,
    fotos: ServiciosFotos,
    onRevisarSincronizacion: () -> Unit,
    navegador: Navegador,
    onIniciar: () -> Unit,
    onDetener: () -> Unit,
    onAbrirAjustesBateria: () -> Unit,
    mapaSinConexion: MapaSinConexion? = null
) {
    var tema by remember { mutableStateOf(ajustes.leerTema()) }
    val oscuro = when (tema) {
        Tema.SISTEMA -> isSystemInDarkTheme()
        Tema.CLARO -> false
        Tema.OSCURO -> true
    }

    // El cronómetro de la interfaz sigue corriendo al salir de la pantalla Grabar.
    var inicioGrabacionMs by rememberSaveable { mutableStateOf<Long?>(null) }
    LaunchedEffect(grabador.grabando) {
        if (grabador.grabando) {
            if (inicioGrabacionMs == null) {
                inicioGrabacionMs = grabador.puntos.firstOrNull()?.tiempoMs
                    ?: Clock.System.now().toEpochMilliseconds()
            }
        } else {
            inicioGrabacionMs = null
        }
    }

    AjustarContrasteBarras(oscuro)
    TemaRuvi(oscuro) {
        val rutasIniciales = remember(repositorio) { repositorio.listar() }
        val rutas by repositorio.rutas.collectAsState(initial = rutasIniciales)
        val desconectado = sinConexion()
        var mostrarBienvenida by rememberSaveable { mutableStateOf(false) }
        var bienvenidaLeida by rememberSaveable { mutableStateOf(false) }
        val sesion by auth.sesion.collectAsState(initial = EstadoSesion.Cargando)
        val cuentaLocal = when (val cuenta = sesion) {
            is EstadoSesion.Autenticada -> cuenta.usuarioId
            is EstadoSesion.NoVerificada -> cuenta.usuarioId
            else -> null
        }
        val rutasVisibles = remember(rutas, cuentaLocal) { rutas.visiblesPara(cuentaLocal) }
        val remotas by repositorio.rutasRemotas.collectAsState(initial = emptyList())
        val vigencias by votos.vigencias.collectAsState(initial = emptyMap())
        var avisoCuenta by rememberSaveable { mutableStateOf<String?>(null) }
        var confirmarBaja by remember { mutableStateOf<EstadoSesion.Autenticada?>(null) }
        var eliminandoCuenta by remember { mutableStateOf(false) }
        var errorBaja by remember { mutableStateOf<String?>(null) }
        val alcanceCuenta = rememberCoroutineScope()
        LaunchedEffect(auth, desconectado, sesion) {
            if (!desconectado && sesion != EstadoSesion.Cargando) auth.recuperarBajas()
        }

        fun reintentar(id: String) {
            val usuario = cuentaLocal ?: return
            sincronizacion.reintentar(id, usuario)
            onRevisarSincronizacion()
        }

        fun solicitarAccion(motivo: MotivoAcceso) {
            when (sesion) {
                EstadoSesion.Invitado -> navegador.ir(Pantalla.Acceso(motivo))
                EstadoSesion.Cargando -> avisoCuenta = "Estamos comprobando tu sesión. Intenta de nuevo en unos segundos."
                EstadoSesion.NoConfigurada -> avisoCuenta = "El acceso a la cuenta no está configurado en esta instalación."
                is EstadoSesion.NoVerificada -> avisoCuenta = "No se pudo verificar la sesión. Revisa tu conexión."
                is EstadoSesion.Autenticada -> {
                    if (motivo == MotivoAcceso.SUBIR) onRevisarSincronizacion()
                    avisoCuenta = motivo.aviso
                }
            }
        }

        val pendiente = grabador.pendiente
        if (pendiente != null) {
            val cargandoCuenta = sesion == EstadoSesion.Cargando
            val adjuntas = remember(pendiente.id, cuentaLocal, cargandoCuenta) {
                if (cargandoCuenta) mutableStateListOf() else fotos.adjuntasDe(pendiente.id, cuentaLocal)
            }
            var errorGuardado by remember(pendiente.id, cuentaLocal) { mutableStateOf<String?>(null) }
            val lineas = remember(pendiente.id, rutasVisibles, remotas, cuentaLocal) { repositorio.catalogoPara(cuentaLocal) }
            val coincidencia = remember(pendiente.id, rutasVisibles, remotas, cuentaLocal) {
                sugerirLinea(pendiente.puntos, repositorio.trazasParaSugerencia(cuentaLocal))
            }
            val nombreSugerido = remember(lineas) {
                val nombres = lineas.map { it.nombre.trim().lowercase() }.toSet()
                generateSequence(1) { it + 1 }.map { "Línea $it" }
                    .first { it.lowercase() !in nombres }
            }
            FormularioRuta(
                ruta = pendiente,
                lineas = lineas,
                coincidencia = coincidencia,
                nombreSugerido = nombreSugerido,
                oscuro = oscuro,
                adjuntas = adjuntas,
                fotosLinea = { linea, onProcesando ->
                    key(cuentaLocal) { GaleriaFotos(fotos, linea, cuentaLocal, desconectado, adjuntas, onProcesando) }
                },
                errorGuardado = errorGuardado,
                onGuardar = { destino, sentido ->
                    try {
                        repositorio.guardar(pendiente, destino, sentido, cuentaLocal, adjuntas.toList())
                        fotos.limpiarAdjuntas()
                        onRevisarSincronizacion()
                        grabador.pendiente = null
                    } catch (error: CupoFotosAgotado) {
                        errorGuardado = error.message
                    }
                },
                onDescartar = {
                    fotos.limpiarAdjuntas()
                    grabador.descartar()
                }
            )
        }

        val estilos = mapaSinConexion?.estilos?.collectAsState()?.value ?: EstilosMapa()
        val paquetes = mapaSinConexion?.estado?.collectAsState()?.value
        val mapaVisual = ConfiguracionMapaVisual(
            estilos, desconectado, paquetes?.claroListo == true, paquetes?.oscuroListo == true
        )
        val pantalla = navegador.actual
        val contenidoPantalla: @Composable () -> Unit = {
            when (pantalla) {
                Pantalla.Principal -> {
                    PantallaPrincipal(
                        rutas = rutasVisibles.filterNot { it.borradoPendiente },
                        remotas = remotas,
                        vigencias = vigencias,
                        oscuro = oscuro,
                        desconectado = desconectado,
                        sincronizacion = sincronizacion,
                        cuenta = (sesion as? EstadoSesion.Autenticada)?.usuarioId,
                        cuentaLocal = cuentaLocal,
                        sesionCargando = sesion == EstadoSesion.Cargando,
                        cargarPuntos = { id -> repositorio.puntos(id) },
                        onRutaClick = { id -> navegador.ir(Pantalla.Detalle(id)) },
                        onVerLinea = { id -> navegador.ir(Pantalla.DetalleLinea(id)) },
                        onGrabar = { navegador.ir(Pantalla.Grabar) }
                    )
                }
                Pantalla.Grabar -> {
                    val requiereAviso = requiereAvisoDePermisos()
                    PantallaGrabar(
                        grabador = grabador,
                        oscuro = oscuro,
                        desconectado = desconectado,
                        inicioGrabacionMs = inicioGrabacionMs,
                        onIniciar = {
                            if (requiereAviso && !bienvenidaLeida) mostrarBienvenida = true
                            else onIniciar()
                        },
                        onDetener = onDetener,
                        onVolver = { navegador.atras() }
                    )
                    if (mostrarBienvenida) {
                        BienvenidaGrabacion(
                            onContinuar = {
                                mostrarBienvenida = false
                                bienvenidaLeida = true
                                onIniciar()
                            },
                            onCancelar = { mostrarBienvenida = false }
                        )
                    }
                }
                Pantalla.MisAportes -> PantallaMisAportes(
                    rutas = rutasVisibles,
                    hayPendientesDeOtraCuenta = rutas.hayPendientesDeOtraCuenta(cuentaLocal),
                    oscuro = oscuro,
                    cuenta = cuentaLocal,
                    desconectado = desconectado,
                    onReintentar = ::reintentar,
                    onDescartar = { id ->
                        val usuario = cuentaLocal
                        if (usuario != null && sincronizacion.descartarSubida(id, usuario)) onRevisarSincronizacion()
                    },
                    onRutaClick = { id -> navegador.ir(Pantalla.Detalle(id)) },
                    onVerLinea = { id -> navegador.ir(Pantalla.DetalleLinea(id)) },
                    onGrabar = { navegador.ir(Pantalla.Grabar) }
                )
                is Pantalla.Detalle -> {
                    val resumen = rutasVisibles.firstOrNull { it.traza.id == pantalla.id }
                    if (resumen == null) {
                        LaunchedEffect(pantalla.id) { navegador.atras() }
                    } else {
                        val puntos = remember(resumen.traza.id) { repositorio.puntos(resumen.traza.id) }
                        DetalleRuta(
                            ruta = resumen,
                            puntos = puntos,
                            oscuro = oscuro,
                            puedeEliminar = resumen.puedeEliminar(cuentaLocal),
                            puedeSubir = !resumen.borradoPendiente && resumen.traza.estadoSync == "pendiente" &&
                                (resumen.usuarioId == null || resumen.usuarioId == cuentaLocal),
                            onSolicitarAccion = ::solicitarAccion,
                            onVolver = { navegador.atras() },
                            onVerLinea = { navegador.ir(Pantalla.DetalleLinea(resumen.linea.id)) },
                            onEliminar = {
                                if (sincronizacion.solicitarBorrado(resumen.traza.id, cuentaLocal)) {
                                    onRevisarSincronizacion()
                                    navegador.atras()
                                } else {
                                    avisoCuenta = "Solo puedes eliminar tus propios recorridos."
                                }
                            }
                        )
                    }
                }
                is Pantalla.DetalleLinea -> {
                    val linea = remember(pantalla.id) { repositorio.buscarLinea(pantalla.id) }
                    LaunchedEffect(pantalla.id, desconectado) {
                        if (!desconectado) {
                            try {
                                val principal = withContext(Dispatchers.IO) { moderacion.resolverLinea(pantalla.id) }
                                navegador.redirigirLinea(pantalla.id, principal)
                            } catch (cancelacion: CancellationException) {
                                throw cancelacion
                            } catch (_: Exception) {
                                // El detalle conserva la caché y su propia consulta muestra el error de red.
                            }
                        }
                    }
                    if (linea == null) LaunchedEffect(pantalla.id) { navegador.atras() }
                    else {
                        val recorridos = remember(linea.id, rutasVisibles, remotas) {
                            val locales = rutasVisibles.filter { it.linea.id == linea.id && !it.borradoPendiente }.map {
                                RecorridoLinea(it.traza.id, it.traza.sentido, it.traza.distanciaM, repositorio.puntos(it.traza.id),
                                    publicado = !it.pendiente)
                            }
                            (locales + remotas.filter { it.linea.id == linea.id }.map {
                                RecorridoLinea(it.id, it.sentido, it.distanciaM, it.puntos, publicado = true)
                            }).distinctBy { it.id }
                        }
                        key(cuentaLocal) {
                            DetalleLinea(
                                linea = linea,
                                recorridos = recorridos,
                                vigencia = vigencias[linea.id],
                                cuenta = cuentaLocal,
                                cuentaVerificada = (sesion as? EstadoSesion.Autenticada)?.usuarioId,
                                desconectado = desconectado,
                                oscuro = oscuro,
                                fotos = fotos,
                                votos = votos,
                                moderacion = moderacion,
                                remotas = remotas,
                                sincronizacion = sincronizacion,
                                onVotar = { vigente ->
                                    if (!votos.guardar(linea.id, cuentaLocal, vigente)) solicitarAccion(MotivoAcceso.VOTAR)
                                },
                                onPedirAcceso = { solicitarAccion(MotivoAcceso.MODERAR) },
                                onVolver = { navegador.atras() }
                            )
                        }
                    }
                }
                Pantalla.Solicitudes -> PantallaSolicitudes(cuentaLocal, moderacion) { navegador.atras() }
                Pantalla.RevisionModeracion -> PantallaRevisionModeracion(
                    (sesion as? EstadoSesion.Autenticada)?.usuarioId, desconectado, moderacion
                ) { navegador.atras() }
                Pantalla.Ajustes -> {
                    val cuentaVerificada = (sesion as? EstadoSesion.Autenticada)?.usuarioId
                    var esAdmin by remember(cuentaVerificada, desconectado) { mutableStateOf(false) }
                    LaunchedEffect(cuentaVerificada, desconectado) {
                        if (cuentaVerificada != null && !desconectado) {
                            esAdmin = try {
                                moderacion.esAdmin()
                            } catch (cancelacion: CancellationException) {
                                throw cancelacion
                            } catch (_: Exception) {
                                false
                            }
                        }
                    }
                    PantallaAjustes(
                        tema = tema,
                        sesion = sesion,
                        hayRutasSinSubir = rutasVisibles.any { it.pendiente && !it.borradoPendiente },
                        onIniciarSesion = { solicitarAccion(MotivoAcceso.CUENTA) },
                        onCerrarSesion = auth::cerrarSesion,
                        onEliminarCuenta = when (val activa = sesion) {
                            is EstadoSesion.Autenticada -> ({
                                if (activa.correo == null || activa.usuarioId == null) {
                                    avisoCuenta = "Vuelve a iniciar sesión para eliminar tu cuenta."
                                } else if (grabador.grabando || grabador.pendiente != null) {
                                    avisoCuenta = "Termina tu grabación y guarda o descarta el recorrido antes de eliminar tu cuenta."
                                } else {
                                    errorBaja = null
                                    confirmarBaja = activa
                                }
                            })
                            is EstadoSesion.NoVerificada -> ({
                                avisoCuenta = "Conéctate a internet para verificar tu sesión antes de eliminar tu cuenta."
                            })
                            else -> null
                        },
                        onSolicitudes = cuentaLocal?.let { { navegador.ir(Pantalla.Solicitudes) } },
                        onRevision = if (esAdmin) ({ navegador.ir(Pantalla.RevisionModeracion) }) else null,
                        mapaSinConexion = mapaSinConexion,
                        onCambiarTema = { nuevo ->
                            tema = nuevo
                            ajustes.guardarTema(nuevo)
                        },
                        onAbrirAjustesBateria = onAbrirAjustesBateria
                    )
                }
                is Pantalla.Acceso -> PantallaAcceso(
                    auth = auth,
                    motivo = pantalla.motivo.solicitud,
                    onAcceso = {
                        if (navegador.actual == pantalla) {
                            navegador.atras()
                            avisoCuenta = pantalla.motivo.aviso
                        }
                    },
                    onVolver = { navegador.atras() }
                )
            }
        }
        CompositionLocalProvider(LocalConfiguracionMapa provides mapaVisual) {
            MarcoNavegacion(pantalla, navegador::seleccionar, contenido = contenidoPantalla)
        }
        confirmarBaja?.let { cuenta ->
            ConfirmarBajaCuenta(
                correo = checkNotNull(cuenta.correo),
                desconectado = desconectado,
                eliminando = eliminandoCuenta,
                error = errorBaja,
                onCancelar = { confirmarBaja = null },
                onConfirmar = { contrasena ->
                    eliminandoCuenta = true
                    errorBaja = null
                    alcanceCuenta.launch {
                        try {
                            val resultado = auth.eliminarCuenta(checkNotNull(cuenta.usuarioId), cuenta.correo, contrasena)
                            if (resultado == ResultadoAuth.Exito) {
                                confirmarBaja = null
                                avisoCuenta = "Se eliminó tu cuenta. Puedes seguir usando Ruvi como invitado."
                            } else {
                                errorBaja = (resultado as? ResultadoAuth.Error)?.mensaje
                            }
                        } finally {
                            eliminandoCuenta = false
                        }
                    }
                }
            )
        }
        avisoCuenta?.let { aviso ->
            AlertDialog(
                onDismissRequest = { avisoCuenta = null },
                title = { Text("Cuenta") },
                text = { Text(aviso) },
                confirmButton = {
                    TextButton(
                        onClick = { avisoCuenta = null },
                        modifier = Modifier.heightIn(min = 48.dp).descripcionAccion("Cerrar aviso de cuenta")
                    ) { Text("Entendido") }
                }
            )
        }
    }
}
