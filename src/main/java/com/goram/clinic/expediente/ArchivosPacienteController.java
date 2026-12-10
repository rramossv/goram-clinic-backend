package com.goram.clinic.expediente;

import com.goram.clinic.common.BadRequestException;
import com.goram.clinic.common.NotFoundException;
import com.goram.clinic.consulta.ConsultaService;
import com.goram.clinic.paciente.Paciente;
import com.goram.clinic.paciente.PacienteRepository;
import com.goram.clinic.security.JwtPrincipal;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

/**
 * Fotos y archivos del expediente: resultados de laboratorio, imagenes y
 * documentos. Las fotos llegan comprimidas desde el navegador; aqui solo se
 * valida el tipo real (por sus primeros bytes) y el peso. Datos de salud: la
 * recepcion puede subir (p. ej. el resultado que trae el paciente) pero no
 * ver, descargar ni eliminar, igual que no lee las notas clinicas.
 */
@RestController
@RequestMapping("/api/v1/pacientes/{pacienteId}/archivos")
@RequiredArgsConstructor
public class ArchivosPacienteController {

    /** Una foto comprimida pesa ~100-250 KB; 1 MB deja margen sin desperdiciar disco. */
    static final int MAX_FOTO = 1024 * 1024;
    static final int MAX_PDF = 5 * 1024 * 1024;
    static final int MAX_POR_PACIENTE = 300;

    private final ArchivoPacienteRepository archivoRepository;
    private final PacienteRepository pacienteRepository;

    public record ArchivoResponse(UUID id, String descripcion, String nombreArchivo, String tipoContenido,
                                  int tamanoBytes, Instant creadoEn, String subidoPor) {
        static ArchivoResponse from(ArchivoPacienteRepository.Resumen r) {
            return new ArchivoResponse(r.getId(), r.getDescripcion(), r.getNombreArchivo(), r.getTipoContenido(),
                    r.getTamanoBytes(), r.getCreadoEn(), r.getSubidoPorNombre());
        }
    }

    @GetMapping
    @Transactional(readOnly = true)
    public List<ArchivoResponse> listar(@PathVariable UUID pacienteId, @AuthenticationPrincipal JwtPrincipal principal) {
        ConsultaService.exigirAccesoClinico(principal.rol());
        paciente(pacienteId);
        return archivoRepository.resumenes(pacienteId).stream().map(ArchivoResponse::from).toList();
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Transactional
    public ResponseEntity<ArchivoResponse> subir(@PathVariable UUID pacienteId,
                                                 @RequestParam("archivo") MultipartFile archivo,
                                                 @RequestParam(value = "descripcion", required = false) String descripcion,
                                                 @AuthenticationPrincipal JwtPrincipal principal) {
        Paciente p = paciente(pacienteId);
        byte[] contenido;
        try {
            contenido = archivo.getBytes();
        } catch (IOException e) {
            throw new BadRequestException("No se pudo leer el archivo");
        }
        if (contenido.length == 0) {
            throw new BadRequestException("El archivo está vacío");
        }
        String tipo = tipoReal(contenido);
        if (tipo == null) {
            throw new BadRequestException("Solo se aceptan fotos (JPG, PNG, WebP) y documentos PDF.");
        }
        if (tipo.equals("application/pdf") ? contenido.length > MAX_PDF : contenido.length > MAX_FOTO) {
            throw new BadRequestException(tipo.equals("application/pdf")
                    ? "El PDF pesa más de 5 MB."
                    : "La foto pesa más de 1 MB. Súbala desde el sistema para que se optimice sola.");
        }
        if (archivoRepository.countByPacienteId(pacienteId) >= MAX_POR_PACIENTE) {
            throw new BadRequestException("Este paciente ya tiene " + MAX_POR_PACIENTE + " archivos. Elimine los que ya no necesite.");
        }
        String desc = descripcion == null || descripcion.isBlank() ? null : descripcion.trim();
        if (desc != null && desc.length() > 200) {
            desc = desc.substring(0, 200);
        }
        ArchivoPaciente a = archivoRepository.save(ArchivoPaciente.builder()
                .tenant(p.getTenant())
                .paciente(p)
                .descripcion(desc)
                .nombreArchivo(nombreSeguro(archivo.getOriginalFilename(), tipo))
                .tipoContenido(tipo)
                .tamanoBytes(contenido.length)
                .contenido(contenido)
                .subidoPor(principal.usuarioId())
                .build());
        // solo los datos de lo que esta persona acaba de subir
        ArchivoResponse r = archivoRepository.resumenes(pacienteId).stream()
                .filter(x -> x.getId().equals(a.getId())).findFirst().map(ArchivoResponse::from).orElseThrow();
        return ResponseEntity.status(HttpStatus.CREATED).body(r);
    }

    @GetMapping("/{id}")
    @Transactional(readOnly = true)
    public ResponseEntity<byte[]> ver(@PathVariable UUID pacienteId, @PathVariable UUID id,
                                      @AuthenticationPrincipal JwtPrincipal principal) {
        ConsultaService.exigirAccesoClinico(principal.rol());
        ArchivoPaciente a = archivo(pacienteId, id);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(a.getTipoContenido()))
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.inline().filename(a.getNombreArchivo(), StandardCharsets.UTF_8).build().toString())
                .header("X-Content-Type-Options", "nosniff")
                .header(HttpHeaders.CACHE_CONTROL, "private, no-store")
                .body(a.getContenido());
    }

    @DeleteMapping("/{id}")
    @Transactional
    public ResponseEntity<Void> eliminar(@PathVariable UUID pacienteId, @PathVariable UUID id,
                                         @AuthenticationPrincipal JwtPrincipal principal) {
        ConsultaService.exigirAccesoClinico(principal.rol());
        archivoRepository.delete(archivo(pacienteId, id));
        return ResponseEntity.noContent().build();
    }

    private Paciente paciente(UUID id) {
        return pacienteRepository.findById(id).orElseThrow(() -> new NotFoundException("Paciente no encontrado: " + id));
    }

    private ArchivoPaciente archivo(UUID pacienteId, UUID id) {
        return archivoRepository.findById(id).filter(a -> a.getPaciente().getId().equals(pacienteId))
                .orElseThrow(() -> new NotFoundException("Archivo no encontrado"));
    }

    /** El tipo se decide por los primeros bytes, no por lo que dice el navegador. */
    static String tipoReal(byte[] b) {
        if (empieza(b, 0, "%PDF".getBytes(StandardCharsets.US_ASCII))) return "application/pdf";
        if (empieza(b, 0, new byte[] {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF})) return "image/jpeg";
        if (empieza(b, 0, new byte[] {(byte) 0x89, 'P', 'N', 'G'})) return "image/png";
        if (empieza(b, 0, "RIFF".getBytes(StandardCharsets.US_ASCII)) && empieza(b, 8, "WEBP".getBytes(StandardCharsets.US_ASCII))) {
            return "image/webp";
        }
        return null;
    }

    private static boolean empieza(byte[] b, int desde, byte[] firma) {
        if (b.length < desde + firma.length) return false;
        return Arrays.equals(Arrays.copyOfRange(b, desde, desde + firma.length), firma);
    }

    private static String nombreSeguro(String nombre, String tipo) {
        String ext = switch (tipo) {
            case "application/pdf" -> "pdf";
            case "image/png" -> "png";
            case "image/webp" -> "webp";
            default -> "jpg";
        };
        String limpio = nombre == null ? "" : nombre.replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]", "").trim();
        if (limpio.isEmpty()) {
            limpio = "archivo." + ext;
        }
        return limpio.length() > 200 ? limpio.substring(limpio.length() - 200) : limpio;
    }
}
