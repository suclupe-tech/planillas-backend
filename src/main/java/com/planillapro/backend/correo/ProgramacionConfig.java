package com.planillapro.backend.correo;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/** Activa las tareas programadas (por ahora, la revisión de avisos de suscripción). */
@Configuration
@EnableScheduling
public class ProgramacionConfig {
}
