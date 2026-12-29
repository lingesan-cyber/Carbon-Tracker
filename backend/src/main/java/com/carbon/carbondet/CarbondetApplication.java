package com.carbon.carbondet;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableAsync
@EnableScheduling
public class CarbondetApplication {

    public static void main(String[] args) {
        SpringApplication.run(CarbondetApplication.class, args);
    }
}