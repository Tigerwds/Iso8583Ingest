package dev.rdac.iso8583t;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
class Iso8583IngestApplicationTests {

	@Test
	void contextLoads() {
	}

}
