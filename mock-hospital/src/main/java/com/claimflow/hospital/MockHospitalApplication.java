package com.claimflow.hospital;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class MockHospitalApplication {

    public static void main(String[] args) {
        SpringApplication.run(MockHospitalApplication.class, args);
    }
}
