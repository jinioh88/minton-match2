package com.minton.match;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class MatchApiApplication {

	public static void main(String[] args) {
		SpringApplication.run(MatchApiApplication.class, args);
	}

}
