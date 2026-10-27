package com.goram.clinic.demo;

import com.goram.clinic.tenancy.TenantContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

// Solo con demo.sembrar=true (DEMO_SEED en el servidor publicado). El
// contexto de super admin se fija antes de llamar al servicio: la
// transaccion toma la conexion al entrar al metodo.
@Component
@ConditionalOnProperty(name = "demo.sembrar", havingValue = "true")
@RequiredArgsConstructor
@Slf4j
public class DemoSeedRunner implements ApplicationRunner {

    private final DemoSeedService demoSeedService;

    @Value("${demo.password:Demo12345}")
    private String password;

    @Override
    public void run(ApplicationArguments args) {
        TenantContext.set(null, true);
        try {
            if (!demoSeedService.sembrar(password)) {
                log.info("La cuenta de demostración ya existe; no se toca");
            }
        } catch (RuntimeException e) {
            log.error("No se pudo crear la cuenta de demostración", e);
        } finally {
            TenantContext.clear();
        }
    }
}
