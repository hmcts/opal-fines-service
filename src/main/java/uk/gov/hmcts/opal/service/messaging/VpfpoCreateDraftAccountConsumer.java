package uk.gov.hmcts.opal.service.messaging;

import java.util.Optional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ObjectNode;
import uk.gov.hmcts.opal.common.user.authentication.service.SystemUserAuthenticationService;
import uk.gov.hmcts.opal.common.user.authentication.service.SystemUserEnum;
import uk.gov.hmcts.opal.common.util.SecurityUtil;
import uk.gov.hmcts.opal.dto.AddDraftAccountRequestDto;
import uk.gov.hmcts.opal.dto.DraftAccountMapping;
import uk.gov.hmcts.opal.repository.DraftAccountRepository;
import uk.gov.hmcts.opal.repository.OpalLocalJusticeAreaRepository;
import uk.gov.hmcts.opal.service.DraftAccountService;

@Component
@RequiredArgsConstructor
@Slf4j(topic = "opal.VpfopCreateDraftAccountConsumer")
public class VpfpoCreateDraftAccountConsumer implements QueueConsumerInterface {

    private final ObjectMapper objectMapper;
    private final DraftAccountService draftAccountService;
    private final DraftAccountRepository draftAccountRepository;
    private final OpalLocalJusticeAreaRepository localJusticeAreaRepository;
    private final SystemUserAuthenticationService systemUserAuthenticationService;

    @Override
    public void consume(String payload) {
        parse(payload).ifPresent(this::processRequest);
    }

    private Optional<VpfpoCreateDraftAccountMessage> parse(String payload) {
        if (payload == null || payload.isBlank()) {
            log.info("VPFPO draft account message payload is null or blank");
            return Optional.empty();
        }

        try {
            return Optional.of(objectMapper.readValue(payload, VpfpoCreateDraftAccountMessage.class));
        } catch (JacksonException exc) {
            log.info("VPFPO draft account message payload could not be parsed");
            return  Optional.empty();
        }
    }

    private void processRequest(VpfpoCreateDraftAccountMessage request) {
        if (draftAccountRepository.existsBySourceAndSourceReference(request.source(), request.sourceReference())) {
            log.info("This message was not processed: duplicate source={}, source_reference={}",
                request.source(), request.sourceReference());

            return;
        }

        Optional<DraftAccountMapping> mapping = localJusticeAreaRepository.findDraftAccountMappingByLjaCode(
            request.ljaCode());

        if (mapping.isEmpty()) {
            log.info("Account mapping could not be found for the given lja: {}", request.ljaCode());
            return;
        }

        AddDraftAccountRequestDto converted = convertRequest(request, mapping.get());

        try {
            systemUserAuthenticationService.setupAsSystemUser(SystemUserEnum.OPAL_SYSTEM_USER);
            draftAccountService.submitDraftAccount(converted);
        } finally {
            SecurityUtil.clearSecurityContext();
        }

        log.info("Draft account submitted: {}", converted.getDraftAccountId());
    }

    private AddDraftAccountRequestDto convertRequest(VpfpoCreateDraftAccountMessage request,
        DraftAccountMapping mapping) {
        String snapshot = request.accountSnapshot() == null ? null :
            objectMapper.writeValueAsString(request.accountSnapshot());

        ObjectNode account = request.account().deepCopy();

        account.put("enforcement_court_id", mapping.enforcingCourtId());

        return AddDraftAccountRequestDto.builder()
            .draftAccountId(request.draftAccountId())
            .createdDate(request.createdDate())
            .validatedDate(request.validatedDate())
            .businessUnitId(mapping.businessUnitId())
            .account(account.toString())
            .accountSnapshot(snapshot)
            .accountType(request.accountType())
            .accountStatus(request.accountStatus())
            .statusMessage(request.statusMessage())
            .timelineData(request.timelineData())
            .source(request.source())
            .sourceReference(request.sourceReference())
            .build();
    }
}
