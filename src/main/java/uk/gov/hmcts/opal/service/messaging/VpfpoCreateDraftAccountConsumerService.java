package uk.gov.hmcts.opal.service.messaging;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ObjectNode;
import uk.gov.hmcts.opal.dto.AddDraftAccountRequestDto;
import uk.gov.hmcts.opal.repository.LocalJusticeAreaRepository;
import uk.gov.hmcts.opal.service.DraftAccountService;

@Component
@RequiredArgsConstructor
@Slf4j(topic = "opal.VpfopCreateDraftAccountConsumer")
public class VpfpoCreateDraftAccountConsumerService implements QueueConsumerInterface {

    private ObjectMapper objectMapper;
    private DraftAccountService draftAccountService;
    private LocalJusticeAreaRepository localJusticeAreaRepository;

    @Override
    public void consume(String payload) {
        log.info("VPFPO draft account message received: {}", payload);

        VpfpoCreateDraftAccountMessage request = parse(payload);
        AddDraftAccountRequestDto converted = convertRequest(request);

        draftAccountService.submitDraftAccount(converted);

        log.info("Draft account submitted: {}", converted.getDraftAccountId());
    }

    private VpfpoCreateDraftAccountMessage parse(String payload) {
        if (payload == null || payload.isBlank()) {
            throw new IllegalArgumentException("VPFPO draft account message payload is null or blank");
        }

        try {
            return objectMapper.readValue(payload, VpfpoCreateDraftAccountMessage.class);
        } catch (JacksonException exc) {
            throw new IllegalArgumentException("VPFPO draft account message payload could not be parsed", exc);
        }
    }

    private AddDraftAccountRequestDto convertRequest(VpfpoCreateDraftAccountMessage request) {
        return localJusticeAreaRepository.findDraftAccountMappingByLjaCode(request.ljaCode())
            .map(mapping -> {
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
            })
            .orElseThrow(() -> new IllegalArgumentException("VPFPO draft account message could not be converted"));
    }
}
