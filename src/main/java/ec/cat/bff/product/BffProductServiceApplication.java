package ec.cat.bff.product;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.openfeign.EnableFeignClients;

@SpringBootApplication
@EnableFeignClients
public class BffProductServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(BffProductServiceApplication.class, args);
    }

}
