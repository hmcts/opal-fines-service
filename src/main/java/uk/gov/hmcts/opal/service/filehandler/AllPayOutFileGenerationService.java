package uk.gov.hmcts.opal.service.filehandler;
/*
Please note as at 25/11/2026 - this is a simple dummy implementation for testing
purposes only
 */
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
public class AllPayOutFileGenerationService {

    private static final String DATA_FILE_EXTENSION = ".dat";

    public void run() {

        log.info("{} invoked successfully", this.getClass().getName());
    }
}
