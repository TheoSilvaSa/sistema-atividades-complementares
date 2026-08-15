package br.edu.tcc.atividades;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class AtividadesComplementaresApplication {

	public static void main(String[] args) {
		SpringApplication.run(AtividadesComplementaresApplication.class, args);
	}

}
