package edu.fast.crfms;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class CrfmsApplication {
    public static void main(String[] args) {
        SpringApplication.run(CrfmsApplication.class, args);
    }
}
