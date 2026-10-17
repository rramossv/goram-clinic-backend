package com.goram.clinic.consulta;

import com.goram.clinic.common.NotFoundException;
import com.goram.clinic.security.JwtPrincipal;
import com.goram.clinic.tenancy.TenantContext;
import com.goram.clinic.tenant.TenantRepository;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/plantillas-consulta")
@RequiredArgsConstructor
public class PlantillaConsultaController {

    private final PlantillaConsultaRepository plantillaRepository;
    private final TenantRepository tenantRepository;

    public record PlantillaRequest(@NotBlank @Size(max = 120) String nombre, @NotNull @Valid PlantillaConsultaDatos datos) {
    }

    public record PlantillaResponse(UUID id, String nombre, PlantillaConsultaDatos datos) {
        static PlantillaResponse from(PlantillaConsulta p) {
            return new PlantillaResponse(p.getId(), p.getNombre(), p.getDatos());
        }
    }

    @GetMapping
    @Transactional(readOnly = true)
    public List<PlantillaResponse> listar(@AuthenticationPrincipal JwtPrincipal principal) {
        ConsultaService.exigirAccesoClinico(principal.rol());
        return plantillaRepository.findAllByOrderByNombreAsc().stream().map(PlantillaResponse::from).toList();
    }

    @PostMapping
    @Transactional
    public ResponseEntity<PlantillaResponse> crear(@Valid @RequestBody PlantillaRequest request,
                                                   @AuthenticationPrincipal JwtPrincipal principal) {
        ConsultaService.exigirAccesoClinico(principal.rol());
        PlantillaConsulta plantilla = PlantillaConsulta.builder()
                .tenant(tenantRepository.getReferenceById(TenantContext.getTenantId()))
                .nombre(request.nombre().trim())
                .datos(request.datos())
                .build();
        return ResponseEntity.status(HttpStatus.CREATED).body(PlantillaResponse.from(plantillaRepository.save(plantilla)));
    }

    @DeleteMapping("/{id}")
    @Transactional
    public ResponseEntity<Void> eliminar(@PathVariable UUID id, @AuthenticationPrincipal JwtPrincipal principal) {
        ConsultaService.exigirAccesoClinico(principal.rol());
        PlantillaConsulta plantilla = plantillaRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Plantilla no encontrada: " + id));
        plantillaRepository.delete(plantilla);
        return ResponseEntity.noContent().build();
    }
}
