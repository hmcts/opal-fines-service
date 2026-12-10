package uk.gov.hmcts.opal.config.task;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@ConditionalOnExpression(
    "'${opal.automated-task}'.equals('AllPayOutFileGenerationJob') or ${opal.testing-support-endpoints.enabled}"
)
@Slf4j(topic = "opal.AutomatedAllPayOutFileGenerationJob")

public class AutomatedAllPayOutFileGenerationJob  implements TaskConfiguration {

    @Override
    public void run() {
        log.info("Starting Allpay File Generation Job - service call here.");

        log.info("Completed Allpay File Generation Job - service call completion.");
    }
}
