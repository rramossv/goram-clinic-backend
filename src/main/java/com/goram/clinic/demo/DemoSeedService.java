package com.goram.clinic.demo;

import com.goram.clinic.agenda.DisponibilidadService;
import com.goram.clinic.cita.Cita;
import com.goram.clinic.cita.CitaRepository;
import com.goram.clinic.cita.EstadoCita;
import com.goram.clinic.consulta.Consulta;
import com.goram.clinic.consulta.ConsultaRepository;
import com.goram.clinic.consulta.ConsultaService;
import com.goram.clinic.consulta.DiagnosticoItem;
import com.goram.clinic.consulta.RecetaItem;
import com.goram.clinic.paciente.Paciente;
import com.goram.clinic.paciente.PacienteRepository;
import com.goram.clinic.servicio.Servicio;
import com.goram.clinic.servicio.ServicioRepository;
import com.goram.clinic.suscripcion.EstadoSuscripcion;
import com.goram.clinic.suscripcion.SuscripcionRepository;
import com.goram.clinic.tenant.RegistroClinicaRequest;
import com.goram.clinic.tenant.RegistroClinicaResponse;
import com.goram.clinic.tenant.RegistroClinicaService;
import com.goram.clinic.tenant.Tenant;
import com.goram.clinic.tenant.TenantRepository;
import com.goram.clinic.tenant.TipoPractica;
import com.goram.clinic.usuario.Usuario;
import com.goram.clinic.usuario.UsuarioRepository;
import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Cuenta de demostracion del servidor publicado: un consultorio con
 * pacientes ficticios, consultas pasadas y citas para las proximas dos
 * semanas. Todos los datos son inventados. Se crea una sola vez.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class DemoSeedService {

    public static final String EMAIL = "consultorio.demo@goram.sv";

    private final RegistroClinicaService registroClinicaService;
    private final UsuarioRepository usuarioRepository;
    private final TenantRepository tenantRepository;
    private final SuscripcionRepository suscripcionRepository;
    private final ServicioRepository servicioRepository;
    private final PacienteRepository pacienteRepository;
    private final CitaRepository citaRepository;
    private final ConsultaRepository consultaRepository;

    private record Pac(String nombre, String doc, String nacimiento, String sexo, String tel, String alergias, String antecedentes,
                       String sangre, String medicamentos) {
    }

    @Transactional
    public boolean sembrar(String password) {
        if (usuarioRepository.existsByEmail(EMAIL)) {
            return false;
        }
        RegistroClinicaResponse registro = registroClinicaService.registrar(new RegistroClinicaRequest(
                "Consultorio Dra. Demo", "0000-000000-000-1", null, "Servicios médicos",
                "Dra. Andrea Demo", EMAIL, password, "CONSULTORIO", TipoPractica.INDIVIDUAL, true, null, null, null, null, null));

        Tenant tenant = tenantRepository.findById(registro.tenantId()).orElseThrow();
        tenant.setTelefono("2222-3333");
        tenant.setDireccion("San Salvador");
        suscripcionRepository.findByTenantId(tenant.getId()).ifPresent(s -> {
            s.setEstado(EstadoSuscripcion.ACTIVA);
            s.setProximaFechaCobro(Instant.now().plus(365, ChronoUnit.DAYS));
        });
        Usuario dra = usuarioRepository.findById(registro.usuarioAdminId()).orElseThrow();
        dra.setEspecialidad("Medicina general");
        dra.setJvpm("00000");

        servicioRepository.saveAll(List.of(
                Servicio.builder().tenant(tenant).nombre("Consulta general").precio(new BigDecimal("35.00")).build(),
                Servicio.builder().tenant(tenant).nombre("Control de seguimiento").precio(new BigDecimal("25.00")).build(),
                Servicio.builder().tenant(tenant).nombre("Electrocardiograma").precio(new BigDecimal("30.00")).build()));

        List<Paciente> pacientes = new ArrayList<>();
        for (Pac p : List.of(
                new Pac("Gabriela Morales Fuentes", "04587219-3", "1987-05-12", "F", "7645-2290", "Ninguna conocida",
                        "Madre con hipotiroidismo y abuela materna con diabetes tipo 2. Dos partos por vía vaginal. Sin cirugías.", "A+",
                        "Levotiroxina 75 mcg en ayunas. Vitamina D3 1,000 UI al día."),
                new Pac("Ana Martínez", "03215487-6", "1972-03-18", "F", "7890-1122", "Penicilina (urticaria)",
                        "Hipertensión arterial desde 2024. Madre con diabetes tipo 2.", "O+", "Losartán 50 mg, 1 vez al día"),
                new Pac("Carlos Rivas", "05123698-2", "1985-11-02", "M", "7555-4433", "Ninguna", "Lumbalgia mecánica recurrente.", "B+", null),
                new Pac("María López", "06325874-1", "1994-07-25", "F", "7012-3456", "Sulfas", null, "O-", null),
                new Pac("José Hernández", "02547896-3", "1968-01-30", "M", "7123-9876", "Ninguna",
                        "Diabetes tipo 2 desde 2019. Exfumador.", "A-", "Metformina 850 mg cada 12 horas"),
                new Pac("Rosa Pérez", "04785214-9", "1990-09-14", "F", "7777-1234", "Ninguna", null, "AB+", null))) {
            pacientes.add(pacienteRepository.save(Paciente.builder().tenant(tenant).nombre(p.nombre()).documentoIdentidad(p.doc())
                    .fechaNacimiento(LocalDate.parse(p.nacimiento())).sexo(p.sexo()).telefono(p.tel()).alergias(p.alergias())
                    .antecedentes(p.antecedentes()).tipoSangre(p.sangre()).medicamentosActuales(p.medicamentos())
                    .creadoEn(Instant.now().minus(120, ChronoUnit.DAYS)).build()));
        }
        Paciente gabriela = pacientes.get(0);
        Paciente ana = pacientes.get(1);

        // historia de Gabriela: hipotiroidismo de Hashimoto que se compensa
        historia(tenant, dra, gabriela, 100, "Primera consulta: cansancio y aumento de peso",
                "Cansancio todo el día, aumento de peso y caída del cabello desde hace unos 6 meses.",
                "Fatiga progresiva, intolerancia al frío, estreñimiento y piel reseca. Aumento de 6 kg en 6 meses. Laboratorio: TSH 8.9 mUI/L, T4 libre 0.7 ng/dL, anti-TPO 412 UI/mL, vitamina D 18 ng/mL.",
                "Tiroides aumentada de tamaño en forma difusa (bocio grado I), no dolorosa, sin nódulos. Piel seca. Reflejos con relajación lenta.",
                118, 76, 58, "72.4", List.of(new DiagnosticoItem("E03.9", "Hipotiroidismo, no especificado"),
                        new DiagnosticoItem("E55.9", "Deficiencia de vitamina D, no especificada")),
                List.of(new RecetaItem("Levotiroxina 50 mcg tabletas", "1 tableta", "cada 24 horas", "uso continuo", "En ayunas, 30 minutos antes del desayuno"),
                        new RecetaItem("Vitamina D3 2,000 UI cápsulas", "1 cápsula", "cada 24 horas", "por 3 meses", "Con el almuerzo")),
                "No tomar la levotiroxina con café, leche, calcio ni hierro: separarlos 4 horas. TSH y T4 libre en 6 semanas.", 42);
        historia(tenant, dra, gabriela, 58, "Control de tiroides",
                "Control de hipotiroidismo con resultados de laboratorio.",
                "Mejoría parcial del cansancio. TSH 5.4 mUI/L, T4 libre 0.9 ng/dL. Ultrasonido compatible con tiroiditis crónica, sin nódulos.",
                "Bocio grado I sin cambios. Piel menos reseca.",
                116, 74, 64, "71.0", List.of(new DiagnosticoItem("E03.9", "Hipotiroidismo, no especificado")),
                List.of(new RecetaItem("Levotiroxina 75 mcg tabletas", "1 tableta", "cada 24 horas", "uso continuo", "En ayunas. Suspender la de 50 mcg")),
                "Se ajusta la dosis a 75 mcg. TSH, T4 libre y vitamina D en 8 semanas.", 44);
        historia(tenant, dra, gabriela, 14, "Control de tiroides",
                "Control de hipotiroidismo. Se siente con más energía.",
                "Mejoría franca: sin somnolencia diurna, el cabello dejó de caerse. TSH 2.1 mUI/L, T4 libre 1.2 ng/dL, vitamina D 34 ng/mL.",
                "Bocio grado I sin cambios, no doloroso. Sin hallazgos nuevos.",
                114, 72, 70, "68.9", List.of(new DiagnosticoItem("E03.9", "Hipotiroidismo, no especificado")),
                List.of(new RecetaItem("Levotiroxina 75 mcg tabletas", "1 tableta", "cada 24 horas", "uso continuo", "En ayunas, 30 minutos antes del desayuno"),
                        new RecetaItem("Vitamina D3 1,000 UI cápsulas", "1 cápsula", "cada 24 horas", "uso continuo", "Con el almuerzo")),
                "Continuar el mismo tratamiento. TSH y T4 libre en 3 meses.", 90);
        // Ana: hipertension en control
        historia(tenant, dra, ana, 95, "Control de presión arterial",
                "Control de presión arterial.", "Refiere cefalea ocasional por la tarde. Toma losartán de forma irregular.",
                "Ruidos cardíacos rítmicos, sin soplos. Pulsos periféricos presentes.",
                148, 94, 82, "71.2", List.of(new DiagnosticoItem("I10", "Hipertensión esencial (primaria)")),
                List.of(new RecetaItem("Losartán 50 mg tabletas", "1 tableta", "cada 24 horas", "uso continuo", "Tomar por la mañana")),
                "Dieta baja en sal. Caminar 30 minutos diarios. Tomarse la presión en casa y anotarla.", 45);
        historia(tenant, dra, ana, 50, "Control de hipertensión",
                "Control de hipertensión.", "Mejor adherencia al tratamiento. Registros en casa entre 130/85 y 138/88.",
                "Sin hallazgos nuevos.",
                136, 88, 76, "69.8", List.of(new DiagnosticoItem("I10", "Hipertensión esencial (primaria)")),
                List.of(new RecetaItem("Losartán 50 mg tabletas", "1 tableta", "cada 24 horas", "uso continuo", "Tomar por la mañana")),
                "Continuar con dieta baja en sal y ejercicio.", 60);

        // agenda viva: citas por venir las proximas dos semanas, de lunes a viernes
        String[] motivos = {"Control de presión", "Control de tiroides", "Primera consulta", "Resultados de laboratorio", "Control de glucosa", "Dolor lumbar"};
        LocalTime[] horas = {LocalTime.of(8, 30), LocalTime.of(10, 0), LocalTime.of(14, 0), LocalTime.of(15, 30)};
        LocalDate dia = LocalDate.now(DisponibilidadService.ZONA);
        int n = 0;
        for (int d = 0; d < 15; d++, dia = dia.plusDays(1)) {
            if (dia.getDayOfWeek() == DayOfWeek.SATURDAY || dia.getDayOfWeek() == DayOfWeek.SUNDAY) {
                continue;
            }
            for (LocalTime h : horas) {
                Instant cuando = dia.atTime(h).atZone(DisponibilidadService.ZONA).toInstant();
                if (cuando.isBefore(Instant.now())) {
                    continue;
                }
                citaRepository.save(Cita.builder().tenant(tenant).paciente(pacientes.get(n % pacientes.size())).doctor(dra)
                        .fechaHora(cuando).duracionMinutos(30).motivo(motivos[n % motivos.length])
                        .estado(n % 3 == 0 ? EstadoCita.CONFIRMADA : EstadoCita.PROGRAMADA).build());
                n++;
            }
        }
        log.info("Cuenta de demostración creada: {} ({} citas por venir)", EMAIL, n);
        return true;
    }

    private void historia(Tenant tenant, Usuario dra, Paciente paciente, int haceDias, String motivoCita, String motivo, String notas,
                          String examen, int pas, int pad, int fc, String peso, List<DiagnosticoItem> dx, List<RecetaItem> rx,
                          String indicaciones, int controlEnDias) {
        Instant cuando = LocalDate.now(DisponibilidadService.ZONA).minusDays(haceDias).atTime(9, 30)
                .atZone(DisponibilidadService.ZONA).toInstant();
        Cita cita = citaRepository.save(Cita.builder().tenant(tenant).paciente(paciente).doctor(dra).fechaHora(cuando)
                .duracionMinutos(30).motivo(motivoCita).estado(EstadoCita.COMPLETADA)
                .llegadaEn(cuando.minus(10, ChronoUnit.MINUTES)).creadoEn(cuando.minus(10, ChronoUnit.DAYS)).build());
        consultaRepository.save(Consulta.builder().tenant(tenant).cita(cita).motivoConsulta(motivo).notas(notas).examenFisico(examen)
                .presionSistolica((short) pas).presionDiastolica((short) pad).frecuenciaCardiaca((short) fc)
                .frecuenciaRespiratoria((short) 16).temperatura(new BigDecimal("36.5")).saturacionO2((short) 98)
                .pesoKg(new BigDecimal(peso)).tallaCm(new BigDecimal("160")).diagnosticos(new ArrayList<>(dx))
                .recetaItems(new ArrayList<>(rx)).indicaciones(indicaciones)
                .proximoControl(LocalDate.now(DisponibilidadService.ZONA).minusDays(haceDias).plusDays(controlEnDias))
                .codigoVerificacion(ConsultaService.nuevoCodigoVerificacion())
                .creadoEn(cuando.plus(40, ChronoUnit.MINUTES)).build());
    }
}
