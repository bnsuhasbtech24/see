package com.securestorage;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableAsync;

@SpringBootApplication
@EnableAsync
public class SecureStorageApp {
    public static void main(String[] args) {
        SpringApplication.run(SecureStorageApp.class, args);
    }
}
