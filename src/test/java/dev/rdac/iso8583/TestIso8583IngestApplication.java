package dev.rdac.iso8583;

import org.springframework.boot.SpringApplication;

public class TestIso8583IngestApplication {

	public static void main(String[] args) {
		SpringApplication.from(Iso8583IngestApplication::main).with(TestcontainersConfiguration.class).run(args);
	}

}
