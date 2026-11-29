package pe.edu.upc.avisum.shared.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;

/** Activa @Async (se usa para enviar correos sin bloquear la respuesta HTTP). */
@Configuration
@EnableAsync
public class AsyncConfig {
}