package com.goram.clinic.admin;

import com.goram.clinic.common.NotFoundException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Gastos de operar GoRam (servidor, dominio...), para la ganancia del panel del dueno. */
@Service
@RequiredArgsConstructor
public class GastoService {

    public enum Frecuencia { MENSUAL, ANUAL }

    public record Gasto(UUID id, String concepto, BigDecimal monto, Frecuencia frecuencia, BigDecimal alMes, Instant creadoEn) {
    }

    private final JdbcTemplate jdbc;

    @Transactional(readOnly = true)
    public List<Gasto> listar() {
        return jdbc.query("select id, concepto, monto, frecuencia, creado_en from gastos_sistema order by creado_en",
                (rs, i) -> {
                    Frecuencia f = Frecuencia.valueOf(rs.getString("frecuencia"));
                    BigDecimal monto = rs.getBigDecimal("monto");
                    return new Gasto(rs.getObject("id", UUID.class), rs.getString("concepto"), monto, f, alMes(monto, f),
                            rs.getTimestamp("creado_en").toInstant());
                });
    }

    /** Lo que cuestan al mes todos los gastos (los anuales repartidos en 12). */
    @Transactional(readOnly = true)
    public BigDecimal totalMensual() {
        return listar().stream().map(Gasto::alMes).reduce(BigDecimal.ZERO, BigDecimal::add).setScale(2, RoundingMode.HALF_UP);
    }

    @Transactional
    public Gasto crear(String concepto, BigDecimal monto, Frecuencia frecuencia) {
        UUID id = jdbc.queryForObject("insert into gastos_sistema (concepto, monto, frecuencia) values (?, ?, ?) returning id",
                UUID.class, concepto.trim(), monto, frecuencia.name());
        return listar().stream().filter(g -> g.id().equals(id)).findFirst().orElseThrow();
    }

    @Transactional
    public Gasto actualizar(UUID id, String concepto, BigDecimal monto, Frecuencia frecuencia) {
        if (jdbc.update("update gastos_sistema set concepto = ?, monto = ?, frecuencia = ? where id = ?",
                concepto.trim(), monto, frecuencia.name(), id) == 0) {
            throw new NotFoundException("Ese gasto ya no existe");
        }
        return listar().stream().filter(g -> g.id().equals(id)).findFirst().orElseThrow();
    }

    @Transactional
    public void borrar(UUID id) {
        if (jdbc.update("delete from gastos_sistema where id = ?", id) == 0) {
            throw new NotFoundException("Ese gasto ya no existe");
        }
    }

    static BigDecimal alMes(BigDecimal monto, Frecuencia f) {
        return f == Frecuencia.ANUAL ? monto.divide(BigDecimal.valueOf(12), 2, RoundingMode.HALF_UP) : monto;
    }
}
