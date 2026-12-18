package uk.gov.hmcts.opal.config.task;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@ConditionalOnExpression(
    "'${opal.automated-task}'.equals('AntCsvFileGenerationJob') or ${opal.testing-support-endpoints.enabled}"
)
@Slf4j(topic = "opal.AutomatedAntCsvFileGenerationJob")

public class AutomatedAntCsvFileGenerationJob implements TaskConfiguration {

    @Override
    public void run() {
        log.info("Starting Ant Csv File Generation Job - service call here.");

        log.info("Completed Ant Csv File Generation Job - service call completion.");
    }
}
