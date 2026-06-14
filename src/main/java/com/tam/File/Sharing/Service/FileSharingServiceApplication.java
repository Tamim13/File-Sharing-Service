package com.tam.File.Sharing.Service;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class FileSharingServiceApplication {

	public static void main(String[] args) {
		SpringApplication.run(FileSharingServiceApplication.class, args);
	}

}
