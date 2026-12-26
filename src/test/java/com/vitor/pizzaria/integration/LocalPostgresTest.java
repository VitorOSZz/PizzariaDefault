package com.vitor.pizzaria.integration;

import org.junit.jupiter.api.Tag;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.ContextConfiguration;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Tag("postgres-local")
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test-postgres-local")
@ContextConfiguration(initializers = LocalPostgresSafetyInitializer.class)
public @interface LocalPostgresTest {
}
