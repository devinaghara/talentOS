package com.talentOS.talentos;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.context.annotation.Import;
import com.talentOS.talentos.support.TestcontainersConfiguration;

@SpringBootTest
@Import(TestcontainersConfiguration.class) // real PostgreSQL in Docker, shared by all tests
@ActiveProfiles("test")
class TalentosApplicationTests {

	@Test
	void contextLoads() {
	}

}
