package com.tuitionmanagement.app;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.data.jpa.repository.config.EnableJpaAuditing;
import org.springframework.scheduling.annotation.EnableScheduling;

@EnableScheduling
@EnableJpaAuditing
@SpringBootApplication
public class TuitionManagementApplication {

    public static void main(String[] args) {
        SpringApplication.run(TuitionManagementApplication.class, args);
    }
}
