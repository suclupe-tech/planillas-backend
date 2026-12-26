package com.planillapro.backend;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
public class BackendApplication {

	public static void main(String[] args) {
		ZonaHoraria.fijar(); // antes de arrancar Spring: todo lo que use la hora ya la ve en hora de Perú
		SpringApplication.run(BackendApplication.class, args);
	}

}
