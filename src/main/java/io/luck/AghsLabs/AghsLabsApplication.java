package io.luck.AghsLabs;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class AghsLabsApplication {

	static void main(String[] args) {
		SpringApplication.run(AghsLabsApplication.class, args);
	}

}
