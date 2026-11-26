package uk.gov.hmcts.opal.config.task;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.stereotype.Component;
import uk.gov.hmcts.opal.service.filehandler.AllPayOutFileGenerationService

@Component
@RequiredArgsConstructor
@ConditionalOnExpression(
    "'${opal.automated-task}'.equals('AllPayOutFileGenerationJob”') or ${opal.testing-support-endpoints.enabled}"
)
@Slf4j

public class AutomatedAllPayOutFileGenerationJob  implements TaskConfiguration{

    private final AllPayOutFileGenerationService fileProcessorService;

    @Override
    public void run() {
        log.info("Starting Allpay File Generation Job");

        fileProcessorService.run();

        log.info("Completed Allpay File Generation Job");
    }

}
