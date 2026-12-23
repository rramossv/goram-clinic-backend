package com.goram.clinic.admin;

import com.goram.clinic.common.ForbiddenException;
import com.goram.clinic.security.JwtPrincipal;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import jakarta.validation.constraints.NotBlank;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

// Solo el dueño de GoRam (SUPER_ADMIN).
@RestController
@RequestMapping("/api/v1/admin")
@RequiredArgsConstructor
public class AdminController {

    private final AdminService adminService;
    private final GastoService gastoService;
    private final com.goram.clinic.embudo.EmbudoRegistroService embudo;

    /** Embudo del registro: en que paso se va la gente, errores y registros recientes. */
    @GetMapping("/embudo-registro")
    public com.goram.clinic.embudo.EmbudoRegistroService.Embudo embudo(
            @org.springframework.web.bind.annotation.RequestParam(defaultValue = "7") int dias,
            @AuthenticationPrincipal JwtPrincipal p) {
        exigirSuperAdmin(p);
        return embudo.embudo(Math.max(1, Math.min(dias, 90)));
    }

    public record PagoManual(@Min(1) @Max(12) int meses, @Size(max = 200) String referencia) {
    }

    public record CambioEstado(boolean activa) {
    }

    public record PremioReferido(@NotNull @DecimalMin("0.00") @DecimalMax("100.00") BigDecimal monto) {
    }

    private static void exigirSuperAdmin(JwtPrincipal p) {
        if (p == null || !"SUPER_ADMIN".equals(p.rol())) {
            throw new ForbiddenException("Solo la administración de GoRam");
        }
    }

    @GetMapping("/resumen")
    public AdminService.Resumen resumen(@AuthenticationPrincipal JwtPrincipal p) {
        exigirSuperAdmin(p);
        return adminService.resumen();
    }

    @GetMapping("/clinicas")
    public List<AdminService.Clinica> clinicas(@AuthenticationPrincipal JwtPrincipal p) {
        exigirSuperAdmin(p);
        return adminService.clinicas();
    }

    @GetMapping("/clinicas/{id}/pagos")
    public List<AdminService.PagoAdmin> pagos(@PathVariable UUID id, @AuthenticationPrincipal JwtPrincipal p) {
        exigirSuperAdmin(p);
        return adminService.pagos(id);
    }

    @PostMapping("/clinicas/{id}/pago-manual")
    public AdminService.Clinica pagoManual(@PathVariable UUID id, @Valid @RequestBody PagoManual pago, @AuthenticationPrincipal JwtPrincipal p) {
        exigirSuperAdmin(p);
        return adminService.registrarPagoManual(id, pago.meses(), pago.referencia());
    }

    @PostMapping("/clinicas/{id}/premio-referido")
    public AdminService.Clinica premioReferido(@PathVariable UUID id, @Valid @RequestBody PremioReferido premio, @AuthenticationPrincipal JwtPrincipal p) {
        exigirSuperAdmin(p);
        return adminService.cambiarPremioReferido(id, premio.monto());
    }

    /** monto null o vacio = vuelve al precio del plan */
    public record PrecioEspecial(@DecimalMin("0") @DecimalMax("1000") BigDecimal monto) {
    }

    @PostMapping("/clinicas/{id}/precio-especial")
    public AdminService.Clinica precioEspecial(@PathVariable UUID id, @Valid @RequestBody PrecioEspecial precio, @AuthenticationPrincipal JwtPrincipal p) {
        exigirSuperAdmin(p);
        return adminService.cambiarPrecioEspecial(id, precio.monto());
    }

    public record GastoPedido(@NotBlank @Size(max = 120) String concepto,
                              @NotNull @DecimalMin("0") @DecimalMax("100000") BigDecimal monto,
                              @NotNull GastoService.Frecuencia frecuencia) {
    }

    @GetMapping("/gastos")
    public List<GastoService.Gasto> gastos(@AuthenticationPrincipal JwtPrincipal p) {
        exigirSuperAdmin(p);
        return gastoService.listar();
    }

    @PostMapping("/gastos")
    @ResponseStatus(HttpStatus.CREATED)
    public GastoService.Gasto crearGasto(@Valid @RequestBody GastoPedido g, @AuthenticationPrincipal JwtPrincipal p) {
        exigirSuperAdmin(p);
        return gastoService.crear(g.concepto(), g.monto(), g.frecuencia());
    }

    @PutMapping("/gastos/{id}")
    public GastoService.Gasto actualizarGasto(@PathVariable UUID id, @Valid @RequestBody GastoPedido g, @AuthenticationPrincipal JwtPrincipal p) {
        exigirSuperAdmin(p);
        return gastoService.actualizar(id, g.concepto(), g.monto(), g.frecuencia());
    }

    @DeleteMapping("/gastos/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void borrarGasto(@PathVariable UUID id, @AuthenticationPrincipal JwtPrincipal p) {
        exigirSuperAdmin(p);
        gastoService.borrar(id);
    }

    @PostMapping("/clinicas/{id}/estado")
    public AdminService.Clinica estado(@PathVariable UUID id, @RequestBody CambioEstado cambio, @AuthenticationPrincipal JwtPrincipal p) {
        exigirSuperAdmin(p);
        return adminService.cambiarEstado(id, cambio.activa());
    }
}
