package com.goram.clinic.asistente;

import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Component;

// Ventana deslizante por clave (IP o usuario) para que nadie use el asistente
// como chat gratuito.
@Component
public class LimiteAsistente {

    private static final int MAX_POR_VENTANA = 40;
    private static final long VENTANA_SEGUNDOS = 15 * 60;

    private final Map<String, Deque<Instant>> uso = new ConcurrentHashMap<>();

    public boolean permitido(String clave) {
        Instant ahora = Instant.now();
        Deque<Instant> marcas = uso.computeIfAbsent(clave, k -> new ArrayDeque<>());
        synchronized (marcas) {
            while (!marcas.isEmpty() && marcas.peekFirst().isBefore(ahora.minusSeconds(VENTANA_SEGUNDOS))) {
                marcas.pollFirst();
            }
            if (marcas.size() >= MAX_POR_VENTANA) {
                return false;
            }
            marcas.addLast(ahora);
        }
        if (uso.size() > 10_000) {
            uso.entrySet().removeIf(e -> e.getValue().isEmpty());
        }
        return true;
    }
}
