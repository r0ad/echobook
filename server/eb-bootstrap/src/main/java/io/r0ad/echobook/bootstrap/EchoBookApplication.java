package io.r0ad.echobook.bootstrap;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication(scanBasePackages = "io.r0ad.echobook")
@EnableScheduling
public class EchoBookApplication {

  public static void main(String[] args) {
    SpringApplication.run(EchoBookApplication.class, args);
  }
}
