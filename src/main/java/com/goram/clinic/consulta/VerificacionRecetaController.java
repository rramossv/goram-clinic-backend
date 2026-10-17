package com.goram.clinic.consulta;

import com.goram.clinic.tenancy.TenantContext;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

// Publico (sin token): es lo que abre el QR impreso en la receta.
@RestController
@RequestMapping("/api/v1/publico/recetas")
@RequiredArgsConstructor
public class VerificacionRecetaController {

    private final ConsultaService consultaService;

    @GetMapping("/{codigo}")
    public VerificacionRecetaResponse verificar(@PathVariable String codigo) {
        // El contexto se fija antes de la transaccion: la conexion toma las
        // variables de RLS al salir del pool (ver TenantAwareDataSource).
        TenantContext.set(null, true);
        try {
            return consultaService.verificar(codigo);
        } finally {
            TenantContext.clear();
        }
    }
}
