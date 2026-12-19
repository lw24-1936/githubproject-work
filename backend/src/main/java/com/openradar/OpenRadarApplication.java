package com.openradar;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@MapperScan("com.openradar.repository.mapper")
@ConfigurationPropertiesScan
@EnableScheduling
@EnableAsync
public class OpenRadarApplication {
    public static void main(String[] args) {
        SpringApplication.run(OpenRadarApplication.class, args);
    }
}

