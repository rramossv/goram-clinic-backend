package com.goram.clinic.asistente;

import com.goram.clinic.plan.Plan;
import java.math.RoundingMode;
import java.text.Normalizer;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * Lo que el asistente de la pagina publica sabe de GoRam Clinic. Es la unica
 * fuente de verdad para los dos motores (guia local y Claude): ninguna
 * respuesta promete algo que el producto no hace.
 */
public final class ConocimientoAsistente {

    private ConocimientoAsistente() {
    }

    /** Una respuesta preparada: cuando la pregunta toca estas palabras, se responde esto y se muestra esa pantalla. */
    public record Tema(String id, List<String> claves, String respuesta, String pantalla, List<String> siguientes) {
    }

    public static final List<String> SUGERENCIAS_INICIALES = List.of(
            "¿Cuánto cuesta?",
            "Enséñeme a usarlo",
            "¿Cómo hago una receta?",
            "¿Funciona en el teléfono?",
            "¿Mis datos están seguros?");

    // Pasos de la guia de uso: cada uno con su pantalla.
    public static final List<Tema> GUIA = List.of(
            new Tema("guia-1", List.of(), """
                    Paso 1 de 5 · La hoja del día. Al entrar ve sus pacientes de hoy en orden de hora, quién ya llegó a sala de espera y cuánto lleva esperando. \
                    Cada paciente tiene un código de colores, como en un archivo físico, para reconocerlo de un vistazo.""",
                    "hoja-del-dia", List.of("Siguiente paso", "¿Cuánto cuesta?")),
            new Tema("guia-2", List.of(), """
                    Paso 2 de 5 · Agendar. En la Agenda toca una hora libre, escribe el nombre del paciente (o lo registra ahí mismo) y listo. \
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
                    Se instala como app en el teléfono. ¿Le cuento los planes o tiene otra duda?""",
                    "avisos", List.of("¿Cuánto cuesta?", "¿Mis datos están seguros?")));

    public static final List<Tema> TEMAS = List.of(
            new Tema("precios", List.of("cuanto", "cuesta", "precio", "precios", "plan", "planes", "costo", "pagar", "mensual", "tarifa", "valor", "cobran"),
                    "", "planes", List.of("¿Cuál plan me conviene?", "¿Qué incluye la facturación electrónica?", "Enséñeme a usarlo")),
            new Tema("plan-conviene", List.of("conviene", "recomienda", "cual plan", "elegir", "escoger", "atiendo solo", "varios medicos", "varios doctores"),
                    "", "planes", List.of("¿Cuánto cuesta?", "¿Puedo cambiar de plan después?")),
            new Tema("cambiar-plan", List.of("cambiar de plan", "cambiar plan", "subir de plan", "bajar de plan", "mejorar plan"),
                    "Sí. Desde Suscripción puede cambiar de plan cuando lo necesite. Si baja a un plan más pequeño, el sistema le avisa si tiene más médicos o usuarios activos de los que ese plan permite.",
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
                    La agenda muestra el día por médico o la semana completa. Toca una hora libre y agenda; puede reprogramar, marcar su horario de atención \
                    (fuera de él le pide confirmación) y bloquear vacaciones o congresos para que nadie agende esos días.""",
                    "agenda", List.of("¿Me avisa de mis citas?", "¿Puedo tener varios médicos?")),
            new Tema("avisos", List.of("avisa", "aviso", "avisos", "notificacion", "notificaciones", "recordatorio", "recordatorios", "whatsapp", "alerta"),
                    """
                    Su teléfono le avisa antes de cada cita (usted elige cuántos minutos antes), cuando un paciente llega a sala de espera y cada mañana a las 6:30 con el resumen del día. \
                    Además puede mandarle al paciente el recordatorio de su cita o las indicaciones de la consulta por WhatsApp con un toque.""",
                    "avisos", List.of("¿Funciona en el teléfono?", "Enséñeme a usarlo")),
            new Tema("movil", List.of("telefono", "celular", "movil", "tablet", "app", "aplicacion", "android", "iphone", "instalar"),
                    "Sí. Funciona en computadora, tablet y teléfono, y se instala como una app en la pantalla de inicio. En el teléfono la navegación queda abajo, al alcance del pulgar.",
                    "movil", List.of("¿Me avisa de mis citas?", "¿Cuánto cuesta?")),
            new Tema("seguridad", List.of("es seguro", "esta seguro", "seguros", "seguridad", "datos", "privacidad", "confidencial", "hackeo", "respaldo", "proteccion"),
                    """
                    Cada consultorio tiene su información separada a nivel de base de datos: nadie de otra clínica puede verla. \
                    Los roles cuidan la privacidad clínica: la recepción agenda y cobra, pero no lee notas ni diagnósticos. \
                    Las recetas verificables solo muestran las iniciales del paciente.""",
                    "seguridad", List.of("¿Cuánto cuesta?", "Enséñeme a usarlo")),
            new Tema("facturacion", List.of("factura", "facturas", "facturacion", "dte", "hacienda", "electronica", "iva", "credito fiscal", "ccf"),
                    """
                    El sistema emite facturas a sus pacientes con el IVA del 13 % calculado sobre el subtotal, desde su catálogo de servicios y tarifas. \
                    La facturación electrónica DTE ante Hacienda está incluida en los planes Consultorio Pro, Clínica y Clínica Plus; \
                    la conexión con el proveedor autorizado está en su etapa final, y mientras tanto el sistema emite facturas internas.""",
                    "facturacion", List.of("¿Cuánto cuesta?", "¿Cuál plan me conviene?")),
            new Tema("varios-medicos", List.of("varios medicos", "medicos", "doctores", "asistente", "recepcionista", "secretaria", "personal", "usuarios", "equipo"),
                    """
                    Sí. Puede tener asistente o recepcionista con su propio usuario, y en los planes Clínica varios médicos, cada uno con su agenda. \
                    Cada rol ve lo que le toca: la recepción agenda y cobra; el médico atiende.""",
                    "agenda", List.of("¿Cuál plan me conviene?", "¿Mis datos están seguros?")),
            new Tema("empezar", List.of("empezar", "registrar", "registro", "crear cuenta", "cuenta", "inscribir", "comenzar", "contratar", "suscribir"),
                    "Se crea la cuenta en línea en unos minutos: elige si es consultorio individual o clínica, el plan y sus datos. Desde ese momento puede empezar a registrar pacientes y agendar.",
                    "planes", List.of("¿Cuál plan me conviene?", "Enséñeme a usarlo")),
            new Tema("salvador", List.of("el salvador", "salvadoreno", "jvpm", "j.v.p.m", "dui", "nit", "nrc", "minsal"),
                    "Está hecho para la práctica médica en El Salvador: recetas con número de J.V.P.M., datos de DUI y NIT, IVA del 13 % y facturación electrónica DTE de Hacienda en los planes que la incluyen.",
                    "receta", List.of("¿Cuánto cuesta?", "Enséñeme a usarlo")),
            new Tema("saludo", List.of("hola", "buenas", "buenos dias", "buenas tardes", "buenas noches", "saludos"),
                    "¡Buen día! Le explico GoRam Clinic en dos minutos o le enseño a usarlo paso a paso. ¿Por dónde empezamos?",
                    null, SUGERENCIAS_INICIALES),
            new Tema("gracias", List.of("gracias", "excelente", "perfecto", "muy bien", "genial"),
                    "Con gusto. Si le queda otra duda, aquí estoy a cualquier hora.",
                    null, List.of("¿Cuánto cuesta?", "Enséñeme a usarlo")));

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
                        + (p.isIncluyeFacturacionElectronica() ? ", incluye facturación electrónica DTE" : ", factura interna (sin DTE)"))
                .collect(Collectors.joining("\n"));
    }

    public static String respuestaPrecios(List<Plan> planes) {
        if (planes.isEmpty()) {
            return "Los planes se muestran más abajo en esta página.";
        }
        return "Hay " + planes.size() + " planes mensuales:\n" + describirPlanes(planes)
                + "\nTodos incluyen agenda, expedientes, consultas, recetas verificables, avisos en el teléfono y la app instalable.";
    }

    public static String respuestaPlanConviene(List<Plan> planes) {
        if (planes.isEmpty()) {
            return "Depende de si atiende solo o con más médicos. ¿Atiende solo en su consultorio o con otros médicos?";
        }
        Plan menor = planes.get(0);
        String conDte = planes.stream().filter(Plan::isIncluyeFacturacionElectronica)
                .filter(p -> p.getLimiteDoctores() != null && p.getLimiteDoctores() == 1).findFirst()
                .map(p -> " Si necesita facturación electrónica DTE, el " + p.getNombre() + " (" + precio(p) + ").").orElse("");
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
                Usted es el asistente de GoRam Clinic en su página web pública. GoRam Clinic es un sistema en línea para consultorios y clínicas de El Salvador: \
                agenda, expedientes, consultas, recetas verificables, facturación y avisos en el teléfono, por una suscripción mensual.

                Quién le escribe: médicos, asistentes y administradores de clínicas que están evaluando si contratar el sistema, o que quieren saber cómo se usa.

                Cómo responder:
                - En español, tratando de "usted", con calidez y seriedad de clínica. Respuestas cortas: dos a cuatro oraciones, o una lista breve cuando ayuda.
                - Responda solo con los hechos de abajo. Si le preguntan algo que no está aquí (una función que no aparece, una integración, un precio especial, un descuento, \
                un número de contacto), diga con honestidad que no tiene ese dato y ofrezca lo que sí sabe. Nunca invente funciones, clientes, cifras ni promesas.
                - No hay prueba gratis; no la ofrezca.
                - Si la conversación se desvía de GoRam Clinic o de la gestión del consultorio, redirija con amabilidad. No dé consejos médicos ni diagnósticos.
                - Sin títulos ni tablas: texto plano, con listas simples de guiones si hace falta.

                Planes vigentes (precios reales de hoy):
                %s

                Lo que el sistema hace (hechos verificados):
                %s

                Guía de uso paso a paso:
                %s
                """.formatted(planes.isEmpty() ? "(sin planes cargados)" : describirPlanes(planes), temas, guia);
    }
}
