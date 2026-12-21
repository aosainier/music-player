package com.example.firstspringboot;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.annotation.DirtiesContext;

@SpringBootTest(properties = {"lyric.generation.enabled=false", "minio.enabled=false"})
@DirtiesContext
class FirstSpringbootApplicationTests {

	@Test
	void contextLoads() {
	}

}
