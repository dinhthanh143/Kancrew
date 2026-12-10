package com.kancrew;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class KancrewApplication {

    public static void main(String[] args) {
        SpringApplication.run(KancrewApplication.class, args);
    }
}
