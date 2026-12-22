package she.she_instagram_web;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
@org.springframework.scheduling.annotation.EnableScheduling
public class SheInstagramWebApplication {

	public static void main(String[] args) {
		SpringApplication.run(SheInstagramWebApplication.class, args);
	}

}
