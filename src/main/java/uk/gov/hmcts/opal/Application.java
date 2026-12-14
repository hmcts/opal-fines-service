package uk.gov.hmcts.opal;

import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.boot.persistence.autoconfigure.EntityScan;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cloud.openfeign.EnableFeignClients;
import org.springframework.context.annotation.Import;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import uk.gov.hmcts.common.exceptions.StandardExceptionHandler;
import uk.gov.hmcts.opal.common.controllers.advice.OpalGlobalExceptionHandler;
import uk.gov.hmcts.opal.config.FeignConfiguration;
import uk.gov.hmcts.opal.util.TaskRunnerUtil;

@SpringBootApplication(
    scanBasePackages = {
        "uk.gov.hmcts.common",
        "uk.gov.hmcts.opal.logging",
        "uk.gov.hmcts.opal",
    }
)
@EnableJpaRepositories("uk.gov.hmcts.opal.*")
@EnableFeignClients(basePackages = "uk.gov.hmcts.opal.*", defaultConfiguration = FeignConfiguration.class)
@EntityScan("uk.gov.hmcts.opal.*")
@EnableCaching
@Import({StandardExceptionHandler.class, OpalGlobalExceptionHandler.class})
@Slf4j
@ConfigurationPropertiesScan
@SuppressWarnings("HideUtilityClassConstructor") // Spring needs a constructor, its not a utility class
public class Application {

    static final String AUTOMATED_TASK_PROPERTY = "opal.automated-task";

    public static void main(final String[] args) {
        if (TaskRunnerUtil.isAutomatedTask(args)) {
            System.exit(TaskRunnerUtil.runAutomatedTaskWithSpring(args));
        }

        SpringApplication.run(Application.class, args);
    }

}
