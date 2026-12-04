import { createClient } from "npm:@supabase/supabase-js@2";

const url = Deno.env.get("SUPABASE_URL")!;
const publicable = Deno.env.get("SUPABASE_ANON_KEY")!;
const privada = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY")!;
const opciones = { auth: { persistSession: false, autoRefreshToken: false } };
const uuid = /^[\da-f]{8}-(?:[\da-f]{4}-){3}[\da-f]{12}$/i;

function responder(estado: number, mensaje: string): Response {
  return new Response(mensaje, {
    status: estado,
    headers: {
      "Content-Type": "text/plain; charset=utf-8",
      "Cache-Control": "no-store",
      "X-Content-Type-Options": "nosniff",
    },
  });
}

Deno.serve(async (solicitud) => {
  if (solicitud.method !== "POST") return responder(405, "Usa el formulario de baja de Ruvi.");

  const tipo = solicitud.headers.get("content-type")?.split(";")[0];
  let datos;
  try {
    if (tipo === "application/json") datos = await solicitud.json();
    else if (tipo === "application/x-www-form-urlencoded") {
      datos = Object.fromEntries(await solicitud.formData());
    } else return responder(415, "Formato de solicitud inválido.");
  } catch {
    return responder(400, "Solicitud inválida.");
  }
  const { correo, contrasena, confirmar, cuenta, comprobante } = datos ?? {};
  if (typeof correo !== "string" || correo.length > 320 ||
      typeof contrasena !== "string" || !contrasena || contrasena.length > 1024 ||
      (tipo === "application/json"
        ? typeof cuenta !== "string" || !uuid.test(cuenta) ||
          typeof comprobante !== "string" || !uuid.test(comprobante)
        : confirmar !== "si")) {
    return responder(400, "Completa los datos y confirma la eliminación de tu cuenta.");
  }

  const usuario = createClient(url, publicable, opciones);
  try {
    const ingreso = await usuario.auth.signInWithPassword({ email: correo.trim(), password: contrasena });
    if (ingreso.error) {
      if (ingreso.error.status === 429) return responder(429, "Espera antes de volver a intentarlo.");
      if (ingreso.error.status && ingreso.error.status < 500) {
        return responder(401, "El correo o la contraseña no son correctos.");
      }
      throw ingreso.error;
    }
    const id = ingreso.data.user?.id;
    if (!id || (tipo === "application/json" && id !== cuenta)) {
      return responder(401, "Las credenciales no corresponden a esa cuenta.");
    }

    const admin = createClient(url, privada, opciones);
    for (;;) {
      const { data: rutas, error } = await admin.rpc("preparar_baja_cuenta", { p_cuenta: id });
      if (error) throw error;
      if (rutas.length === 0) break;
      const { error: errorArchivos } = await admin.storage.from("fotos-lineas")
        .remove(rutas.map(({ ruta }: { ruta: string }) => ruta));
      if (errorArchivos) throw errorArchivos;
    }
    const { error } = await admin.rpc("finalizar_baja_cuenta", {
      p_cuenta: id,
      p_comprobante: tipo === "application/json" ? comprobante : crypto.randomUUID(),
    });
    if (error) throw error;
    return responder(200, "Tu cuenta de Ruvi y sus datos asociados se eliminaron.");
  } catch {
    return responder(503, "No se pudo confirmar la baja. Vuelve a intentarlo.");
  } finally {
    // La sesión usada para comprobar la contraseña no queda abierta si falla un paso.
    await usuario.auth.signOut({ scope: "local" }).catch(() => {});
  }
});
