package com.example.clinic2;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class Clinic2Application {

    public static void main(String[] args) {
        SpringApplication.run(Clinic2Application.class, args);
    }

}
