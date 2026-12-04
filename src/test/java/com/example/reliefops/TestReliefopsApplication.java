package com.example.reliefops;

import org.springframework.boot.SpringApplication;

public class TestReliefopsApplication {

	public static void main(String[] args) {
		SpringApplication.from(ReliefopsApplication::main).with(TestcontainersConfiguration.class).run(args);
	}

}
