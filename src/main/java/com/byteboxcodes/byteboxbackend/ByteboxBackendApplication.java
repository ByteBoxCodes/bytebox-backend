package com.byteboxcodes.byteboxbackend;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableAsync;

@SpringBootApplication
@EnableAsync
public class ByteboxBackendApplication {

	public static void main(String[] args) {
		SpringApplication.run(ByteboxBackendApplication.class, args);
	}
}
