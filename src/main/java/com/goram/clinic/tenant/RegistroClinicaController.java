package com.goram.clinic.tenant;

import com.goram.clinic.common.BadRequestException;
import com.goram.clinic.common.ConflictException;
import com.goram.clinic.embudo.AvisoNuevoRegistro;
import com.goram.clinic.embudo.EmbudoRegistroService;
import com.goram.clinic.meta.MetaConversionsService;
import com.goram.clinic.tenancy.TenantContext;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import java.util.Comparator;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Slf4j
@RestController
@RequestMapping("/api/v1/clinicas")
@RequiredArgsConstructor
public class RegistroClinicaController {

    private final RegistroClinicaService registroClinicaService;
    private final MetaConversionsService meta;
    private final Validator validator;
    private final EmbudoRegistroService embudo;
    private final AvisoNuevoRegistro aviso;

    // Cada error dice el campo con el nombre que ve el medico ("Correo: ..."):
    // el formulario lo muestra debajo de ese campo.
    private static final Map<String, String> CAMPOS = Map.of(
            "nombreAdmin", "Nombre",
            "emailAdmin", "Correo",
            "password", "Contraseña",
            "telefono", "WhatsApp",
            "nombreClinica", "Nombre de la clínica",
            "planCodigo", "Plan");

    private static String mensaje(ConstraintViolation<RegistroClinicaRequest> v) {
        String campo = v.getPropertyPath().toString();
        Object valor = v.getInvalidValue();
        boolean vacio = valor == null || valor.toString().isBlank();
        String texto = switch (campo) {
            case "password" -> "debe tener al menos 8 caracteres";
            case "emailAdmin" -> vacio ? "es obligatorio" : "revise que esté bien escrito, por ejemplo nombre@gmail.com";
            default -> vacio ? "es obligatorio" : v.getMessage();
        };
        return CAMPOS.getOrDefault(campo, campo) + ": " + texto;
    }

    @PostMapping("/registro")
    public ResponseEntity<RegistroClinicaResponse> registrar(@RequestBody RegistroClinicaRequest request,
                                                             HttpServletRequest http) {
        String userAgent = http.getHeader("User-Agent");
        boolean prueba = Boolean.TRUE.equals(request.prueba());
        // La validacion va aqui (no con @Valid) para anotar tambien los
        // intentos rechazados en el embudo del registro.
        Set<ConstraintViolation<RegistroClinicaRequest>> violaciones = validator.validate(request);
        if (!violaciones.isEmpty()) {
            ConstraintViolation<RegistroClinicaRequest> primera = violaciones.stream()
                    .min(Comparator.comparing(v -> v.getPropertyPath().toString())).orElseThrow();
            fallo(request, userAgent, "VALIDACION", primera.getPropertyPath().toString());
            throw new BadRequestException(violaciones.stream().map(RegistroClinicaController::mensaje)
                    .sorted().collect(Collectors.joining("; ")));
        }

        RegistroClinicaService.Navegador navegador = new RegistroClinicaService.Navegador(
                MetaConversionsService.ipDe(http), userAgent);
        // Bootstrap: crear una clinica nueva implica insertar su primer usuario
        // sin que exista todavia un "tenant actual" (el request llega sin JWT).
        // Se fija ANTES de llamar al servicio porque el proxy @Transactional
        // obtiene la conexion al entrar al metodo, no en su primera linea.
        TenantContext.set(null, true);
        try {
            RegistroClinicaResponse response;
            try {
                response = registroClinicaService.registrar(request, navegador);
            } catch (ConflictException e) {
                String campo = campoDe(e.getMessage());
                fallo(request, userAgent, "emailAdmin".equals(campo) ? "CORREO_EXISTE" : "CONFLICTO", campo);
                throw e;
            } catch (BadRequestException e) {
                String campo = campoDe(e.getMessage());
                fallo(request, userAgent, "telefono".equals(campo) ? "TELEFONO_INVALIDO" : "DATOS", campo);
                throw e;
            } catch (RuntimeException e) {
                fallo(request, userAgent, "SERVIDOR:" + e.getClass().getSimpleName(), null);
                throw e;
            }
            // ya guardada la clinica: la prueba iniciada tambien se avisa a Meta desde el servidor
            if (prueba) {
                meta.pruebaIniciada(response.tenantId(), request.metaEventId());
            }
            embudo.anotar(new EmbudoRegistroService.Evento("COMPLETO", request.intento(), null, null, request.origen(),
                    userAgent, prueba, response.tenantId()));
            aviso.avisar(new AvisoNuevoRegistro.Datos(request.nombreAdmin().trim(), response.nombreClinica(),
                    response.emailAdmin(), telefonoGuardado(response.tenantId()),
                    request.pais() == null ? "SV" : request.pais().name(), response.planCodigo(), prueba,
                    request.origen(), dispositivo(userAgent)));
            log.info("Registro completo: clinica {} (prueba={})", response.tenantId(), prueba);
            return ResponseEntity.status(HttpStatus.CREATED).body(response);
        } finally {
            TenantContext.clear();
        }
    }

    private String telefonoGuardado(UUID tenantId) {
        try {
            return registroClinicaService.telefono(tenantId);
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static String dispositivo(String ua) {
        if (ua == null) {
            return null;
        }
        String u = ua.toLowerCase(java.util.Locale.ROOT);
        if (u.contains("instagram")) {
            return "Instagram";
        }
        if (u.contains("fban") || u.contains("fbav")) {
            return "Facebook";
        }
        if (u.contains("iphone")) {
            return "iPhone";
        }
        if (u.contains("android")) {
            return "Android";
        }
        return "Computadora";
    }

    /** "Correo: ya hay..." -> emailAdmin; sin prefijo conocido -> null. */
    private static String campoDe(String mensaje) {
        if (mensaje == null) {
            return null;
        }
        for (Map.Entry<String, String> e : CAMPOS.entrySet()) {
            if (mensaje.startsWith(e.getValue() + ":")) {
                return e.getKey();
            }
        }
        return null;
    }

    private void fallo(RegistroClinicaRequest r, String userAgent, String tipo, String campo) {
        log.info("Registro rechazado: tipo={} campo={} prueba={} origen={}", tipo, campo, r.prueba(), r.origen());
        embudo.anotar(new EmbudoRegistroService.Evento("ERROR", r.intento(), tipo, campo, r.origen(), userAgent,
                Boolean.TRUE.equals(r.prueba()), null));
    }
}
