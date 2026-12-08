package dev.rolland.ledger;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;
@SpringBootApplication
@EnableScheduling
public class LedgerApplication { public static void main(String[] a) { SpringApplication.run(LedgerApplication.class, a); } }
