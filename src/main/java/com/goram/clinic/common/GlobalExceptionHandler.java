package com.goram.clinic.common;

import jakarta.servlet.http.HttpServletRequest;
import java.time.Instant;
import java.util.stream.Collectors;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class GlobalExceptionHandler {

    // los mensajes de validacion salen en espanol (spring.web.locale=es); el
    // nombre del campo tambien, para que el usuario entienda que corregir
    private static final java.util.Map<String, String> CAMPOS = java.util.Map.ofEntries(
            java.util.Map.entry("fechaHora", "Fecha y hora"),
            java.util.Map.entry("duracionMinutos", "Duración"),
            java.util.Map.entry("nombre", "Nombre"),
            java.util.Map.entry("email", "Correo"),
            java.util.Map.entry("password", "Contraseña"),
            java.util.Map.entry("passwordNueva", "Contraseña nueva"),
            java.util.Map.entry("telefono", "Teléfono"),
            java.util.Map.entry("documentoIdentidad", "Documento"),
            java.util.Map.entry("presionSistolica", "Presión sistólica"),
            java.util.Map.entry("presionDiastolica", "Presión diastólica"),
            java.util.Map.entry("frecuenciaCardiaca", "Frecuencia cardíaca"),
            java.util.Map.entry("frecuenciaRespiratoria", "Frecuencia respiratoria"),
            java.util.Map.entry("temperatura", "Temperatura"),
            java.util.Map.entry("saturacionO2", "Saturación de oxígeno"),
            java.util.Map.entry("pesoKg", "Peso"),
            java.util.Map.entry("tallaCm", "Talla"),
            java.util.Map.entry("glucosaMgDl", "Glucosa"),
            java.util.Map.entry("precio", "Precio"),
            java.util.Map.entry("nit", "NIT"));

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiError> handleValidation(MethodArgumentNotValidException ex, HttpServletRequest request) {
        String mensaje = ex.getBindingResult().getFieldErrors().stream()
                .map(fe -> CAMPOS.getOrDefault(fe.getField(), fe.getField()) + ": " + fe.getDefaultMessage())
                .collect(Collectors.joining("; "));
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(new ApiError(Instant.now(), 400, "Bad Request", mensaje, request.getRequestURI()));
    }

    // codigo propio para que la interfaz pregunte "agendar igual?" y reenvie
    @ExceptionHandler(com.goram.clinic.agenda.FueraDeHorarioException.class)
    public ResponseEntity<ApiError> handleFueraDeHorario(com.goram.clinic.agenda.FueraDeHorarioException ex, HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(new ApiError(Instant.now(), 409, "FUERA_DE_HORARIO", ex.getMessage(), request.getRequestURI()));
    }

    @ExceptionHandler(ConflictException.class)
    public ResponseEntity<ApiError> handleConflict(ConflictException ex, HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(new ApiError(Instant.now(), 409, "Conflict", ex.getMessage(), request.getRequestURI()));
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ApiError> handleDataIntegrity(DataIntegrityViolationException ex, HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(new ApiError(Instant.now(), 409, "Conflict",
                        "El recurso ya existe o viola una restricción de datos.", request.getRequestURI()));
    }

    @ExceptionHandler(UnauthorizedException.class)
    public ResponseEntity<ApiError> handleUnauthorized(UnauthorizedException ex, HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                .body(new ApiError(Instant.now(), 401, "Unauthorized", ex.getMessage(), request.getRequestURI()));
    }

    @ExceptionHandler(NotFoundException.class)
    public ResponseEntity<ApiError> handleNotFound(NotFoundException ex, HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(new ApiError(Instant.now(), 404, "Not Found", ex.getMessage(), request.getRequestURI()));
    }

    @ExceptionHandler(BadRequestException.class)
    public ResponseEntity<ApiError> handleBadRequest(BadRequestException ex, HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(new ApiError(Instant.now(), 400, "Bad Request", ex.getMessage(), request.getRequestURI()));
    }

    @ExceptionHandler(ForbiddenException.class)
    public ResponseEntity<ApiError> handleForbidden(ForbiddenException ex, HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.FORBIDDEN)
                .body(new ApiError(Instant.now(), 403, "Forbidden", ex.getMessage(), request.getRequestURI()));
    }
}
