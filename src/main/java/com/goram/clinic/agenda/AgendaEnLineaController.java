package com.goram.clinic.agenda;

import com.goram.clinic.common.ConflictException;
import com.goram.clinic.common.ForbiddenException;
import com.goram.clinic.security.JwtPrincipal;
import com.goram.clinic.usuario.Rol;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class AgendaEnLineaController {

    private static final int RESERVAS_POR_HORA_POR_IP = 8;

    private final AgendaEnLineaService service;
    private final Map<String, Deque<Instant>> reservasPorIp = new ConcurrentHashMap<>();

    // ---------------------------------------------------------- panel

    public record ConfiguracionPedido(boolean activa, @NotBlank @Size(max = 60) String slug,
                                      @Min(10) @Max(120) int duracionMinutos) {
    }

    @GetMapping("/api/v1/agenda-en-linea")
    public AgendaEnLineaService.Configuracion configuracion() {
        return service.configuracion();
    }

    @PutMapping("/api/v1/agenda-en-linea")
    public AgendaEnLineaService.Configuracion actualizar(@Valid @RequestBody ConfiguracionPedido pedido,
                                                         @AuthenticationPrincipal JwtPrincipal principal) {
        if (!Rol.ADMIN_CLINICA.name().equals(principal.rol())) {
            throw new ForbiddenException("Solo la administración de la clínica puede cambiar la agenda en línea");
        }
        return service.actualizar(pedido.activa(), pedido.slug(), pedido.duracionMinutos());
    }

    // ------------------------------------------- publico: agenda de la clinica

    public record ReservaPedido(@NotNull UUID doctorId, @NotNull Instant fechaHora,
                                @NotBlank @Size(min = 3, max = 120) String nombre,
                                @NotBlank @Size(max = 30) String telefono,
                                @NotBlank @Email @Size(max = 160) String email,
                                @Size(max = 200) String motivo,
                                @Size(max = 200) String sitioWeb) {
    }

    @GetMapping("/api/v1/publico/agenda/{slug}")
    public AgendaEnLineaService.AgendaPublica agenda(@PathVariable String slug) {
        return service.agendaPublica(slug);
    }

    @GetMapping("/api/v1/publico/agenda/{slug}/disponibilidad")
    public List<AgendaEnLineaService.DiaDisponible> disponibilidad(@PathVariable String slug, @RequestParam UUID doctorId,
                                                                   @RequestParam(required = false) LocalDate desde,
                                                                   @RequestParam(defaultValue = "21") int dias) {
        return service.disponibilidad(slug, doctorId, desde, dias);
    }

    @PostMapping("/api/v1/publico/agenda/{slug}/citas")
    public ResponseEntity<AgendaEnLineaService.ReservaHecha> reservar(@PathVariable String slug,
                                                                      @Valid @RequestBody ReservaPedido pedido,
                                                                      HttpServletRequest request) {
        frenarAbuso(request.getRemoteAddr());
        return ResponseEntity.status(HttpStatus.CREATED).body(service.reservar(slug, new AgendaEnLineaService.Reserva(
                pedido.doctorId(), pedido.fechaHora(), pedido.nombre(), pedido.telefono(), pedido.email(),
                pedido.motivo(), pedido.sitioWeb())));
    }

    private void frenarAbuso(String ip) {
        Instant haceUnaHora = Instant.now().minusSeconds(3600);
        Deque<Instant> recientes = reservasPorIp.computeIfAbsent(ip == null ? "?" : ip, k -> new ArrayDeque<>());
        synchronized (recientes) {
            while (!recientes.isEmpty() && recientes.peekFirst().isBefore(haceUnaHora)) {
                recientes.pollFirst();
            }
            if (recientes.size() >= RESERVAS_POR_HORA_POR_IP) {
                throw new ConflictException("Demasiadas citas seguidas desde esta conexión. Intente más tarde o llame a la clínica.");
            }
            recientes.addLast(Instant.now());
        }
        if (reservasPorIp.size() > 10_000) {
            reservasPorIp.clear();
        }
    }

    // ------------------------------------------ publico: enlace del paciente

    @GetMapping("/api/v1/publico/citas/{token}")
    public AgendaEnLineaService.CitaDelPaciente cita(@PathVariable String token) {
        return service.citaDelPaciente(token);
    }

    @PostMapping("/api/v1/publico/citas/{token}/confirmar")
    public AgendaEnLineaService.CitaDelPaciente confirmar(@PathVariable String token) {
        return service.confirmar(token);
    }

    @PostMapping("/api/v1/publico/citas/{token}/cancelar")
    public AgendaEnLineaService.CitaDelPaciente cancelar(@PathVariable String token) {
        return service.cancelar(token);
    }
}
