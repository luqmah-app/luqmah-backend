package com.halalsnap.halalsnap_backend;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class HalalsnapBackendApplication {

	public static void main(String[] args) {
		SpringApplication.run(HalalsnapBackendApplication.class, args);
	}

}
