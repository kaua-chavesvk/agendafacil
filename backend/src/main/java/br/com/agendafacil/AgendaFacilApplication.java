package br.com.agendafacil;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.security.servlet.UserDetailsServiceAutoConfiguration;

@SpringBootApplication(exclude = UserDetailsServiceAutoConfiguration.class)
public class AgendaFacilApplication {
    public static void main(String[] args) {
        SpringApplication.run(AgendaFacilApplication.class, args);
    }
}
