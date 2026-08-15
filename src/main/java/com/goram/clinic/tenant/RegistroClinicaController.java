package com.goram.clinic.tenant;

import com.goram.clinic.tenancy.TenantContext;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/clinicas")
@RequiredArgsConstructor
public class RegistroClinicaController {

    private final RegistroClinicaService registroClinicaService;

    @PostMapping("/registro")
    public ResponseEntity<RegistroClinicaResponse> registrar(@Valid @RequestBody RegistroClinicaRequest request) {
        // Bootstrap: crear una clinica nueva implica insertar su primer usuario
        // sin que exista todavia un "tenant actual" (el request llega sin JWT).
        // Se fija ANTES de llamar al servicio porque el proxy @Transactional
        // obtiene la conexion al entrar al metodo, no en su primera linea.
        TenantContext.set(null, true);
        try {
            RegistroClinicaResponse response = registroClinicaService.registrar(request);
            return ResponseEntity.status(HttpStatus.CREATED).body(response);
        } finally {
            TenantContext.clear();
        }
    }
}
