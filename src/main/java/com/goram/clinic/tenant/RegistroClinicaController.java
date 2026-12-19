package com.goram.clinic.tenant;

import com.goram.clinic.meta.MetaConversionsService;
import com.goram.clinic.tenancy.TenantContext;
import jakarta.servlet.http.HttpServletRequest;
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
    private final MetaConversionsService meta;

    @PostMapping("/registro")
    public ResponseEntity<RegistroClinicaResponse> registrar(@Valid @RequestBody RegistroClinicaRequest request,
                                                             HttpServletRequest http) {
        RegistroClinicaService.Navegador navegador = new RegistroClinicaService.Navegador(
                MetaConversionsService.ipDe(http), http.getHeader("User-Agent"));
        // Bootstrap: crear una clinica nueva implica insertar su primer usuario
        // sin que exista todavia un "tenant actual" (el request llega sin JWT).
        // Se fija ANTES de llamar al servicio porque el proxy @Transactional
        // obtiene la conexion al entrar al metodo, no en su primera linea.
        TenantContext.set(null, true);
        try {
            RegistroClinicaResponse response = registroClinicaService.registrar(request, navegador);
            // ya guardada la clinica: la prueba iniciada tambien se avisa a Meta desde el servidor
            if (Boolean.TRUE.equals(request.prueba())) {
                meta.pruebaIniciada(response.tenantId(), request.metaEventId());
            }
            return ResponseEntity.status(HttpStatus.CREATED).body(response);
        } finally {
            TenantContext.clear();
        }
    }
}
