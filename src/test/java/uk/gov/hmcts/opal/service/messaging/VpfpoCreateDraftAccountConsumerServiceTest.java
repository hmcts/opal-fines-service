package uk.gov.hmcts.opal.service.messaging;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import tools.jackson.databind.ObjectMapper;
import uk.gov.hmcts.opal.repository.DraftAccountRepository;
import uk.gov.hmcts.opal.repository.OpalLocalJusticeAreaRepository;
import uk.gov.hmcts.opal.service.DraftAccountService;

@ExtendWith(MockitoExtension.class)
public class VpfpoCreateDraftAccountConsumerServiceTest {

    @Spy
    private final ObjectMapper objectMapper = new ObjectMapper();

    @Mock
    private DraftAccountService draftAccountService;

    @Mock
    private DraftAccountRepository draftAccountRepository;

    @Mock
    private OpalLocalJusticeAreaRepository repository;

    @InjectMocks
    private VpfpoCreateDraftAccountConsumerService service;

    @Test
    void test1() {
    }
}
