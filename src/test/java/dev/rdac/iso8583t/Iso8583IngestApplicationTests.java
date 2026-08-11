package dev.rdac.iso8583t;

import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
@Disabled("re-enable when Spring config is wired")
class Iso8583IngestApplicationTests {

	@Test
	void contextLoads() {
	}

}
