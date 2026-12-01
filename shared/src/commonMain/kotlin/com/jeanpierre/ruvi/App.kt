package com.jeanpierre.ruvi

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.jeanpierre.ruvi.data.AjustesRepository
import com.jeanpierre.ruvi.data.RutaRepository
import com.jeanpierre.ruvi.domain.Grabador
import com.jeanpierre.ruvi.domain.Tema
import com.jeanpierre.ruvi.ui.AjustarContrasteBarras
import com.jeanpierre.ruvi.ui.BienvenidaGrabacion
import com.jeanpierre.ruvi.ui.DetalleRuta
import com.jeanpierre.ruvi.ui.FormularioRuta
import com.jeanpierre.ruvi.ui.MarcoNavegacion
import com.jeanpierre.ruvi.ui.Navegador
import com.jeanpierre.ruvi.ui.Pantalla
import com.jeanpierre.ruvi.ui.PantallaAjustes
import com.jeanpierre.ruvi.ui.PantallaGrabar
import com.jeanpierre.ruvi.ui.PantallaMisAportes
import com.jeanpierre.ruvi.ui.PantallaPrincipal
import com.jeanpierre.ruvi.ui.requiereAvisoDePermisos
import com.jeanpierre.ruvi.ui.sinConexion
import com.jeanpierre.ruvi.ui.tema.TemaRuvi
import com.jeanpierre.ruvi.util.sugerirLinea
import kotlin.time.Clock

@Composable
fun App(
    grabador: Grabador,
    repositorio: RutaRepository,
    ajustes: AjustesRepository,
    navegador: Navegador,
    onIniciar: () -> Unit,
    onDetener: () -> Unit,
    onAbrirAjustesBateria: () -> Unit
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
        var rutas by remember { mutableStateOf(repositorio.listar()) }
        val desconectado = sinConexion()
        var mostrarBienvenida by rememberSaveable { mutableStateOf(false) }
        var bienvenidaLeida by rememberSaveable { mutableStateOf(false) }

        val pendiente = grabador.pendiente
        if (pendiente != null) {
            val lineas = remember(pendiente.id, rutas) { repositorio.listarLineas() }
            val coincidencia = remember(pendiente.id, rutas) {
                sugerirLinea(pendiente.puntos, repositorio.trazasParaSugerencia())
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
                onGuardar = { destino, sentido ->
                    repositorio.guardar(pendiente, destino, sentido)
                    grabador.pendiente = null
                    rutas = repositorio.listar()
                },
                onDescartar = {
                    grabador.descartar()
                    rutas = repositorio.listar()
                }
            )
        }

        val pantalla = navegador.actual
        MarcoNavegacion(pantalla, navegador::seleccionar) {
            when (pantalla) {
                Pantalla.Principal -> PantallaPrincipal(
                    rutas = rutas,
                    oscuro = oscuro,
                    desconectado = desconectado,
                    cargarPuntos = { id -> repositorio.puntos(id) },
                    onRutaClick = { id -> navegador.ir(Pantalla.Detalle(id)) },
                    onGrabar = { navegador.ir(Pantalla.Grabar) }
                )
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
                    rutas = rutas,
                    oscuro = oscuro,
                    onRutaClick = { id -> navegador.ir(Pantalla.Detalle(id)) },
                    onGrabar = { navegador.ir(Pantalla.Grabar) }
                )
                is Pantalla.Detalle -> {
                    val resumen = rutas.firstOrNull { it.traza.id == pantalla.id }
                    if (resumen == null) {
                        LaunchedEffect(pantalla.id) { navegador.atras() }
                    } else {
                        val puntos = remember(resumen.traza.id) { repositorio.puntos(resumen.traza.id) }
                        DetalleRuta(
                            ruta = resumen,
                            puntos = puntos,
                            oscuro = oscuro,
                            onVolver = { navegador.atras() },
                            onEliminar = {
                                repositorio.eliminar(resumen.traza.id)
                                rutas = repositorio.listar()
                                navegador.atras()
                            }
                        )
                    }
                }
                Pantalla.Ajustes -> PantallaAjustes(
                    tema = tema,
                    onCambiarTema = { nuevo ->
                        tema = nuevo
                        ajustes.guardarTema(nuevo)
                    },
                    onAbrirAjustesBateria = onAbrirAjustesBateria
                )
            }
        }
    }
}
