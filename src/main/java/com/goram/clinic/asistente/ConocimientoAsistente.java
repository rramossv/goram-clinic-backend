package com.goram.clinic.asistente;

import com.goram.clinic.plan.Plan;
import java.math.RoundingMode;
import java.text.Normalizer;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * Lo que el asistente de ayuda (dentro del sistema) sabe de GoRam Clinic. Es la unica
 * fuente de verdad para los dos motores (guia local y Claude): ninguna
 * respuesta promete algo que el producto no hace.
 */
public final class ConocimientoAsistente {

    private ConocimientoAsistente() {
    }

    /** Una respuesta preparada: cuando la pregunta toca estas palabras, se responde esto y se muestra esa pantalla. */
    public record Tema(String id, List<String> claves, String respuesta, String pantalla, List<String> siguientes) {
    }

    /** Correo de soporte humano: lo que el asistente no sepa, lo resuelve una persona. */
    public static final String CONTACTO = "goramclinic.app@gmail.com";

    public static final List<String> SUGERENCIAS_INICIALES = List.of(
            "Enséñeme a usarlo",
            "¿Cómo agendo una cita?",
            "¿Cómo hago una receta?",
            "¿Dónde pongo mi firma y mi logo?",
            "¿Cómo activo los avisos en el teléfono?");

    // Pasos de la guia de uso: cada uno con su pantalla.
    public static final List<Tema> GUIA = List.of(
            new Tema("guia-1", List.of(), """
                    Paso 1 de 5 · La hoja del día. Al entrar ve sus pacientes de hoy en orden de hora, quién ya llegó a sala de espera y cuánto lleva esperando. \
                    Con un toque marca que el paciente llegó o abre su consulta.""",
                    "hoja-del-dia", List.of("Siguiente paso", "¿Cuánto cuesta?")),
            new Tema("guia-2", List.of(), """
                    Paso 2 de 5 · Agendar. En Agenda toque "Nueva cita" o una hora libre, escribe el nombre del paciente (o lo registra ahí mismo) y listo. \
                    Puede ver el día o la semana, marcar su horario de atención y bloquear vacaciones.""",
                    "agenda", List.of("Siguiente paso", "¿Puedo tener varios médicos?")),
            new Tema("guia-3", List.of(), """
                    Paso 3 de 5 · Atender. Al tocar "Atender" se abre la consulta con el expediente al lado: alergias en rojo, antecedentes y consultas anteriores. \
                    Anota signos vitales (el IMC se calcula solo), el diagnóstico con buscador CIE-10 y la receta por líneas. Puede dictar las notas con la voz.""",
                    "consulta", List.of("Siguiente paso", "¿Cómo funciona el dictado?")),
            new Tema("guia-4", List.of(), """
                    Paso 4 de 5 · Receta y documentos. Con un clic imprime la receta con su logo, su J.V.P.M., su firma y un código QR que cualquier farmacia puede verificar. \
                    También genera constancias e incapacidades con las fechas calculadas.""",
                    "receta", List.of("Siguiente paso", "¿Cómo verifica la farmacia?")),
            new Tema("guia-5", List.of(), """
                    Paso 5 de 5 · Su teléfono le avisa. Antes de cada cita, cuando un paciente llega y cada mañana con el resumen del día. \
                    Se activan en Mi perfil, en "Avisos en su teléfono". ¿Tiene otra duda?""",
                    "avisos", List.of("¿Cómo activo los avisos en el teléfono?", "¿Dónde pongo mi firma y mi logo?")));

    public static final List<Tema> TEMAS = List.of(
            new Tema("paciente-nuevo", List.of("paciente nuevo", "nuevo paciente", "registrar paciente", "registrar un paciente", "agregar paciente", "crear paciente"),
                    """
                    En Pacientes toque "Nuevo paciente" y llene nombre, fecha de nacimiento, teléfono y, si los tiene, DUI, alergias y antecedentes. \
                    También puede registrarlo al agendar: en la cita escriba el nombre y elija "Nuevo paciente".""",
                    "agenda", List.of("¿Cómo agendo una cita?", "¿Cómo hago una receta?")),
            new Tema("membrete", List.of("firma", "logo", "membrete", "jvpm", "especialidad", "encabezado", "sello"),
                    """
                    Su firma, su sello, su especialidad y su número de J.V.P.M. se cargan en Mi perfil, en "Membrete profesional" (abra el menú con su nombre, abajo a la izquierda). \
                    Para el sello, estámpelo en una hoja blanca y súbale una foto: el fondo se quita solo. Cada médico carga el suyo. \
                    El logo de la clínica se sube en Configuración. Desde ese momento salen en cada receta, constancia e incapacidad.""",
                    "receta", List.of("¿Cómo hago una receta?", "¿Cómo activo los avisos en el teléfono?")),
            new Tema("contrasena", List.of("contrasena", "clave", "password", "olvide"),
                    """
                    Su contraseña se cambia en Mi perfil, en la sección de contraseña. Si la olvidó, en la pantalla de ingreso toque "¿La olvidó?" \
                    y le llega un enlace a su correo.""",
                    null, List.of("¿Dónde pongo mi firma y mi logo?", "Enséñeme a usarlo")),
            new Tema("soporte", List.of("soporte", "hablar con alguien", "una persona", "contacto", "contactar", "correo", "problema", "error", "falla", "no funciona", "reclamo"),
                    "Si algo no funciona como espera o necesita ayuda de una persona, escríbanos a " + CONTACTO + " contando qué pasó y en qué pantalla. Le respondemos lo antes posible.",
                    null, List.of("Enséñeme a usarlo", "¿Cómo agendo una cita?")),
            new Tema("referidos", List.of("referido", "referidos", "invitar", "invite", "recomendar", "recomiendo", "mi enlace", "billetera", "saldo", "descuento", "gane"),
                    """
                    En Suscripción, sección Invite y gane, está su enlace para invitar a otros médicos; puede copiarlo o enviarlo por WhatsApp. \
                    Cuando un consultorio o clínica se registra con su enlace y paga su primer mes, usted recibe saldo en su billetera (el monto aparece ahí mismo). \
                    Ese saldo se descuenta solo de su siguiente mensualidad: si tiene $10 y su plan cuesta $30, a su tarjeta se cobran $20. El saldo no se retira en efectivo.""",
                    null, List.of("¿Puedo cambiar de plan después?", "Enséñeme a usarlo")),
            new Tema("precios", List.of("cuanto", "cuesta", "precio", "precios", "plan", "planes", "costo", "pagar", "mensual", "tarifa", "valor", "cobran"),
                    "", "planes", List.of("¿Cuál plan me conviene?", "¿Qué incluye la facturación electrónica?", "Enséñeme a usarlo")),
            new Tema("plan-conviene", List.of("conviene", "recomienda", "cual plan", "elegir", "escoger", "atiendo solo", "varios medicos", "varios doctores"),
                    "", "planes", List.of("¿Cuánto cuesta?", "¿Puedo cambiar de plan después?")),
            new Tema("cambiar-plan", List.of("cambiar de plan", "cambiar plan", "subir de plan", "bajar de plan", "mejorar plan"),
                    "En Suscripción puede cambiar de plan cuando lo necesite. Si baja a un plan más pequeño, el sistema le avisa si tiene más médicos o usuarios activos de los que ese plan permite.",
                    "planes", List.of("¿Cuál plan me conviene?", "Enséñeme a usarlo")),
            new Tema("receta", List.of("receta", "recetar", "medicamento", "medicamentos", "imprimir", "prescripcion", "rx"),
                    """
                    En la consulta agrega cada medicamento con su dosis, frecuencia y duración; el sistema recuerda los que usted ya ha recetado y se los sugiere. \
                    Al guardar imprime la receta en carta o media carta, con su logo, su J.V.P.M., su firma y un código QR para que la farmacia la verifique.""",
                    "receta", List.of("¿Cómo verifica la farmacia?", "¿Puedo hacer constancias e incapacidades?")),
            new Tema("verificar", List.of("verifica", "verificar", "qr", "falsificar", "autentica", "farmacia"),
                    """
                    Cada receta lleva un código y un QR. La farmacia lo escanea y ve que la receta es auténtica, el médico, la fecha y los medicamentos indicados. \
                    Del paciente solo ve las iniciales, para proteger su privacidad.""",
                    "receta", List.of("¿Cómo hago una receta?", "¿Mis datos están seguros?")),
            new Tema("constancias", List.of("constancia", "constancias", "incapacidad", "incapacidades", "reposo", "certificado"),
                    "Sí. Desde la consulta genera la constancia médica o la incapacidad: el texto se arma con los datos del paciente y, en la incapacidad, las fechas de reposo se calculan solas. Puede ajustar el texto antes de imprimir.",
                    "receta", List.of("¿Cómo hago una receta?", "Enséñeme a usarlo")),
            new Tema("consulta", List.of("consulta", "expediente", "historia", "historial", "notas", "diagnostico", "cie", "cie-10", "signos", "vitales", "atender"),
                    """
                    La consulta se abre con el expediente al lado: alergias en rojo, antecedentes, medicamentos actuales y consultas anteriores. \
                    Anota signos vitales (con el valor de la consulta anterior para comparar), diagnóstico con buscador CIE-10, receta e indicaciones. \
                    Si se va la luz, el borrador queda guardado.""",
                    "consulta", List.of("¿Cómo funciona el dictado?", "¿Cómo hago una receta?")),
            new Tema("dictado", List.of("dictado", "dictar", "voz", "hablar", "microfono"),
                    "En los campos de la consulta hay un micrófono: usted habla y el texto aparece. Si dice \"punto\", \"coma\" o \"nueva línea\" se escriben los signos. Funciona en Chrome y Edge, y en la mayoría de teléfonos.",
                    "consulta", List.of("¿Cómo hago una receta?", "¿Funciona en el teléfono?")),
            new Tema("agenda", List.of("agenda", "cita", "citas", "agendar", "calendario", "horario", "reprogramar", "vacaciones", "semana"),
                    """
                    En Agenda toque "Nueva cita" o una hora libre, elija el paciente (o regístrelo ahí mismo) y guarde. Puede ver el día o la semana, \
                    reprogramar tocando la cita, marcar su horario de atención en Configuración (fuera de él le pide confirmación) \
                    y bloquear vacaciones o congresos para que nadie agende esos días.""",
                    "agenda", List.of("¿Me avisa de mis citas?", "¿Puedo tener varios médicos?")),
            new Tema("avisos", List.of("avisa", "aviso", "avisos", "notificacion", "notificaciones", "recordatorio", "recordatorios", "alerta", "activo los avisos"),
                    """
                    Se activan en Mi perfil, en "Avisos en su teléfono": toque activar y acepte el permiso del navegador. \
                    Su teléfono le avisa antes de cada cita (usted elige cuántos minutos antes), cuando un paciente llega a sala de espera y cada mañana a las 6:30 con el resumen del día. \
                    En iPhone, primero agregue GoRam Clinic a la pantalla de inicio desde Safari.""",
                    "avisos", List.of("¿Funciona en el teléfono?", "Enséñeme a usarlo")),
            new Tema("whatsapp", List.of("whatsapp", "mensaje al paciente", "mandar indicaciones", "enviar receta"),
                    "En la cita o al terminar la consulta, el botón de WhatsApp le abre un mensaje listo para el paciente: el recordatorio de su cita o sus indicaciones y medicamentos. Usted solo lo envía.",
                    "consulta", List.of("¿Cómo hago una receta?", "¿Cómo agendo una cita?")),
            new Tema("movil", List.of("telefono", "celular", "movil", "tablet", "app", "aplicacion", "android", "iphone", "instalar"),
                    "Funciona en computadora, tablet y teléfono. Para instalarlo como app: en Android, menú del navegador y \"Instalar app\"; en iPhone, en Safari toque Compartir y \"Agregar a inicio\". En el teléfono la navegación queda abajo, al alcance del pulgar.",
                    "movil", List.of("¿Me avisa de mis citas?", "¿Cuánto cuesta?")),
            new Tema("seguridad", List.of("es seguro", "esta seguro", "seguros", "seguridad", "datos", "privacidad", "confidencial", "hackeo", "respaldo", "proteccion"),
                    """
                    Cada consultorio tiene su información separada a nivel de base de datos: nadie de otra clínica puede verla. \
                    Los roles cuidan la privacidad clínica: la recepción agenda y cobra, pero no lee notas ni diagnósticos. \
                    Las recetas verificables solo muestran las iniciales del paciente.""",
                    "seguridad", List.of("¿Cuánto cuesta?", "Enséñeme a usarlo")),
            new Tema("facturacion", List.of("factura", "facturas", "facturacion", "dte", "hacienda", "electronica", "iva", "credito fiscal", "ccf"),
                    """
                    En Facturación toque "Nueva factura", elija el paciente y los servicios de su catálogo; el IVA del 13 % se calcula sobre el subtotal. \
                    Por ahora el sistema emite facturas internas. La facturación electrónica DTE ante Hacienda se activará en los planes que la incluyen \
                    cuando termine la integración con un proveedor autorizado; le avisaremos.""",
                    "facturacion", List.of("¿Cuánto cuesta?", "¿Cuál plan me conviene?")),
            new Tema("varios-medicos", List.of("varios medicos", "medicos", "doctores", "asistente", "recepcionista", "secretaria", "personal", "usuarios", "equipo"),
                    """
                    Sí. Puede tener asistente o recepcionista con su propio usuario, y en los planes Clínica varios médicos, cada uno con su agenda. \
                    Cada rol ve lo que le toca: la recepción agenda y cobra; el médico atiende.""",
                    "agenda", List.of("¿Cuál plan me conviene?", "¿Mis datos están seguros?")),
            new Tema("salvador", List.of("el salvador", "salvadoreno", "jvpm", "j.v.p.m", "dui", "nit", "nrc", "minsal"),
                    "Está hecho para la práctica médica en El Salvador: recetas con número de J.V.P.M., datos de DUI y NIT e IVA del 13 %. Su J.V.P.M. se carga en Mi perfil, en \"Membrete profesional\".",
                    "receta", List.of("¿Cuánto cuesta?", "Enséñeme a usarlo")),
            new Tema("saludo", List.of("hola", "buenas", "buenos dias", "buenas tardes", "buenas noches", "saludos"),
                    "¡Buen día! Dígame qué quiere hacer en el sistema y le explico dónde tocar, o le enseño a usarlo paso a paso.",
                    null, SUGERENCIAS_INICIALES),
            new Tema("gracias", List.of("gracias", "excelente", "perfecto", "muy bien", "genial"),
                    "Con gusto. Si le queda otra duda, aquí estoy a cualquier hora.",
                    null, List.of("Enséñeme a usarlo", "¿Cómo hago una receta?")));

    public static String normalizar(String texto) {
        return Normalizer.normalize(texto == null ? "" : texto, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .toLowerCase()
                .replaceAll("[¿?¡!.,;:()]", " ")
                .replaceAll("\\s+", " ")
                .trim();
    }

    /** El tema con mas coincidencias; las frases de varias palabras pesan mas. */
    public static Optional<Tema> clasificar(String pregunta) {
        String q = " " + normalizar(pregunta) + " ";
        return TEMAS.stream()
                .map(t -> new Object[] {t, t.claves().stream()
                        .filter(c -> q.contains(" " + c + " ") || (c.length() > 5 && q.contains(c)))
                        .mapToInt(c -> c.contains(" ") ? 3 : 1)
                        .sum()})
                .filter(p -> (int) p[1] > 0)
                .max(Comparator.comparingInt(p -> (int) p[1]))
                .map(p -> (Tema) p[0]);
    }

    public static String precio(Plan p) {
        return "$" + p.getPrecioMensual().setScale(0, RoundingMode.HALF_UP).toPlainString();
    }

    public static String describirPlanes(List<Plan> planes) {
        return planes.stream().map(p -> "- " + p.getNombre() + ": " + precio(p) + " al mes"
                        + (p.getLimiteDoctores() == null ? ", médicos sin límite" : p.getLimiteDoctores() == 1 ? ", 1 médico" : ", hasta " + p.getLimiteDoctores() + " médicos")
                        + (p.getLimiteUsuarios() == null ? ", usuarios sin límite" : ", " + p.getLimiteUsuarios() + " usuarios")
                        + (p.isIncluyeFacturacionElectronica() ? ", con facturación electrónica DTE cuando se active la integración" : ", factura interna (sin DTE)"))
                .collect(Collectors.joining("\n"));
    }

    public static String respuestaPrecios(List<Plan> planes) {
        if (planes.isEmpty()) {
            return "Los planes y su plan actual se ven en Suscripción.";
        }
        return "Hay " + planes.size() + " planes mensuales:\n" + describirPlanes(planes)
                + "\nTodos incluyen agenda, expedientes, consultas, recetas verificables, avisos en el teléfono y la app instalable. Puede cambiar de plan en Suscripción.";
    }

    public static String respuestaPlanConviene(List<Plan> planes) {
        if (planes.isEmpty()) {
            return "Depende de si atiende solo o con más médicos. ¿Atiende solo en su consultorio o con otros médicos?";
        }
        Plan menor = planes.get(0);
        String conDte = planes.stream().filter(Plan::isIncluyeFacturacionElectronica)
                .filter(p -> p.getLimiteDoctores() != null && p.getLimiteDoctores() == 1).findFirst()
                .map(p -> " Si va a necesitar facturación electrónica DTE, el " + p.getNombre() + " (" + precio(p) + ").").orElse("");
        String clinica = planes.stream().filter(p -> p.getLimiteDoctores() == null || p.getLimiteDoctores() > 1).findFirst()
                .map(p -> " Si son varios médicos, el " + p.getNombre() + " (" + precio(p) + ")"
                        + (p.getLimiteDoctores() == null ? "" : ", hasta " + p.getLimiteDoctores() + " médicos") + ".").orElse("");
        return "Si atiende solo en su consultorio, el " + menor.getNombre() + " (" + precio(menor) + " al mes) le basta." + conDte + clinica;
    }

    /** Instrucciones del motor Claude: tono, limites y los hechos verificables. */
    public static String promptSistema(List<Plan> planes) {
        String temas = TEMAS.stream().filter(t -> !t.respuesta().isBlank() && t.pantalla() != null)
                .map(t -> "- " + t.respuesta().replace("\n", " ")).collect(Collectors.joining("\n"));
        String guia = GUIA.stream().map(t -> "- " + t.respuesta().replace("\n", " ")).collect(Collectors.joining("\n"));
        return """
                Usted es el asistente de ayuda de GoRam Clinic, dentro del sistema. GoRam Clinic es un sistema en línea para consultorios y clínicas de El Salvador: \
                agenda, expedientes, consultas, recetas verificables, facturación y avisos en el teléfono.

                Quién le escribe: un médico, asistente o administrador que ya usa el sistema y quiere saber cómo hacer algo.

                Cómo responder:
                - En español, tratando de "usted", con calidez y seriedad de clínica. Respuestas cortas: dos a cuatro oraciones, o pasos numerados breves.
                - Diga dónde tocar con los nombres reales del menú: Hoja del día, Agenda, Pacientes, Consultas, Farmacias, Facturación, Reportes, Personal, Suscripción, Configuración y Mi perfil.
                - Responda solo con los hechos de abajo. Si no sabe algo o es una falla, no lo invente: pida que escriban a CORREO_SOPORTE contando qué pasó y en qué pantalla.
                - La facturación electrónica DTE todavía no está activa: hoy el sistema emite facturas internas. Nunca diga que ya transmite a Hacienda.
                - Si la conversación se desvía del uso del sistema, redirija con amabilidad. No dé consejos médicos ni diagnósticos.
                - Sin títulos ni tablas: texto plano, con listas simples si hace falta.

                Planes vigentes (precios reales de hoy):
                %s

                Lo que el sistema hace (hechos verificados):
                %s

                Guía de uso paso a paso:
                %s
                """.replace("CORREO_SOPORTE", CONTACTO).formatted(planes.isEmpty() ? "(sin planes cargados)" : describirPlanes(planes), temas, guia);
    }
}
