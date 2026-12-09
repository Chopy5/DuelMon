package gal.usc.etse.es.servicios;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class DuelMon {

    public static void main(String[] args) {
        SpringApplication.run(DuelMon.class, args);
    }

}
