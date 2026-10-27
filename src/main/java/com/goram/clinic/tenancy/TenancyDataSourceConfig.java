package com.goram.clinic.tenancy;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.flyway.FlywayDataSource;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import com.zaxxer.hikari.HikariDataSource;
import javax.sql.DataSource;
import org.springframework.boot.autoconfigure.jdbc.DataSourceProperties;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;

// Envuelve el DataSource de Spring Boot en TenantAwareDataSource, preservando
// el binding normal de spring.datasource.* y spring.datasource.hikari.*.
@Configuration
public class TenancyDataSourceConfig {

    @Bean
    @ConfigurationProperties("spring.datasource")
    public DataSourceProperties dataSourceProperties() {
        return new DataSourceProperties();
    }

    @Bean
    @ConfigurationProperties("spring.datasource.hikari")
    public HikariDataSource hikariDataSource(DataSourceProperties dataSourceProperties) {
        return dataSourceProperties.initializeDataSourceBuilder().type(HikariDataSource.class).build();
    }

    @Bean
    @Primary
    public DataSource dataSource(HikariDataSource hikariDataSource) {
        return new TenantAwareDataSource(hikariDataSource);
    }

    // Produccion: las migraciones corren con el dueno de la base
    // (SPRING_FLYWAY_USER) y la app con un rol sin privilegios, para que RLS
    // siempre aplique (ver V22). Spring no sabe derivar esta conexion de
    // TenantAwareDataSource, asi que se arma aqui, sin pool: Flyway la usa
    // una vez al arrancar.
    @Bean
    @FlywayDataSource
    @ConditionalOnProperty(name = "spring.flyway.user")
    public DataSource flywayDataSource(DataSourceProperties dataSourceProperties,
                                       @Value("${spring.flyway.user}") String usuario,
                                       @Value("${spring.flyway.password:}") String clave) {
        return new DriverManagerDataSource(dataSourceProperties.determineUrl(), usuario, clave);
    }
}
