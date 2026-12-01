package com.jeanpierre.ruvi.ui

/**
 * Indica si el motor nativo del mapa se puede cargar en esta plataforma.
 * Si devuelve false hay que mostrar el respaldo con [RutaCanvas], porque un
 * `UnsatisfiedLinkError` es un `Error` y no se puede atrapar con `catch (Exception)`.
 */
expect fun motorMapaDisponible(): Boolean
