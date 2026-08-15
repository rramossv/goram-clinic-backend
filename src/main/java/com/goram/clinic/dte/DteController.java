package com.goram.clinic.dte;

import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/facturas/{facturaId}/dte")
@RequiredArgsConstructor
public class DteController {

    private final DteService dteService;

    @PostMapping("/emitir")
    public DocumentoDteResponse emitir(@PathVariable UUID facturaId) {
        return dteService.emitir(facturaId);
    }

    @GetMapping
    public DocumentoDteResponse obtener(@PathVariable UUID facturaId) {
        return dteService.obtenerPorFactura(facturaId);
    }
}
