package com.goram.clinic.plan;

import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

// Publico a proposito: una clinica que aun no se registra necesita ver los
// planes para elegir uno durante el signup.
@RestController
@RequestMapping("/api/v1/planes")
@RequiredArgsConstructor
public class PlanController {

    private final PlanRepository planRepository;

    @GetMapping
    public List<PlanResponse> listar() {
        return planRepository.findByActivoTrueOrderByPrecioMensualAsc().stream()
                .map(PlanResponse::from)
                .toList();
    }
}
