package io.luck.AghsLabs.config;

import io.luck.AghsLabs.service.DbService;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

import java.text.ParseException;

@Configuration
@Profile({"prod","dev","local"})
public class ApplicationConfig {
    private final DbService dbService;

    public ApplicationConfig(DbService dbService) {
        this.dbService = dbService;
    }

    @Bean
    public boolean instantiateDatabase() throws ParseException {
        dbService.seedEmptyTables();
        return true;
    }

}
