package com.goram.clinic.tenant;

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
        RegistroClinicaResponse response = registroClinicaService.registrar(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }
}
