package com.eduoliva.portfolioapi;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

import java.util.TimeZone;

@SpringBootApplication
@EnableScheduling
public class PortfolioApiApplication {

    /**
     * Zona horaria de la aplicacion: la de quien la usa, no la del servidor (UTC). Asi "hoy" (LocalDate.now()) y la
     * generacion de recurrentes de las 00:05 van con la hora de España. Se puede cambiar con la variable APP_TIME_ZONE.
     */
    static final String TIME_ZONE = System.getenv().getOrDefault("APP_TIME_ZONE", "Europe/Madrid");

    public static void main(String[] args) {
        TimeZone.setDefault(TimeZone.getTimeZone(TIME_ZONE));
        SpringApplication.run(PortfolioApiApplication.class, args);
    }

}
