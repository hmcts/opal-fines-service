package uk.gov.hmcts.opal.service.opal.till;

import static uk.gov.hmcts.opal.common.util.SecurityUtil.getOpalJwtAuthenticationTokenForCurrentUser;
import static uk.gov.hmcts.opal.util.PermissionUtil.getRequiredBusinessUnitUser;

import jakarta.persistence.EntityNotFoundException;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;
import uk.gov.hmcts.opal.authorisation.model.FinesPermission;
import uk.gov.hmcts.opal.common.user.authorisation.exception.PermissionNotAllowedException;
import uk.gov.hmcts.opal.common.user.authorisation.model.UserStateV2;
import uk.gov.hmcts.opal.entity.AssociatedRecordType;
import uk.gov.hmcts.opal.entity.CourtFeeEntity;
import uk.gov.hmcts.opal.entity.MiscellaneousAccountEntity;
import uk.gov.hmcts.opal.entity.PaymentInEntity;
import uk.gov.hmcts.opal.entity.TillEntity;
import uk.gov.hmcts.opal.entity.businessunit.BusinessUnitEntity;
import uk.gov.hmcts.opal.entity.defendantaccount.DefendantAccountEntity;
import uk.gov.hmcts.opal.generated.model.TillsCreateAdditionalInformation;
import uk.gov.hmcts.opal.generated.model.TillsCreatePaymentDetails;
import uk.gov.hmcts.opal.generated.model.TillsCreatePaymentIn;
import uk.gov.hmcts.opal.generated.model.TillsCreateRequest;
import uk.gov.hmcts.opal.mapper.till.CreateTillMapper;
import uk.gov.hmcts.opal.repository.BusinessUnitRepository;
import uk.gov.hmcts.opal.repository.CourtFeeRepository;
import uk.gov.hmcts.opal.repository.DefendantAccountRepository;
import uk.gov.hmcts.opal.repository.PaymentInRepository;
import uk.gov.hmcts.opal.repository.TillRepository;
import uk.gov.hmcts.opal.service.UserStateService;
import uk.gov.hmcts.opal.service.report.PreAllocatedCashTillService;

@Service
@RequiredArgsConstructor
public class CreateTillService {

    private final TillRepository tillRepository;
    private final PaymentInRepository paymentInRepository;
    private final BusinessUnitRepository businessUnitRepository;
    private final PreAllocatedCashTillService preAllocatedCashTillService;
    private final UserStateService userStateService;
    private final CreateTillMapper createTillMapper;
    private final ObjectMapper objectMapper;
    private final Clock clock;
    private final DefendantAccountRepository defendantAccountRepository;
    private final CreateTillPayerService createTillPayerService;
    private final CourtFeeRepository courtFeeRepository;

    @Transactional
    public void createTill(TillsCreateRequest request) {
        Short businessUnitId = request.getBusinessUnitId();
        checkPermission(businessUnitId);
        List<TillsCreatePaymentIn> requestPayments = request.getPaymentsIn();
        validatePaymentCount(requestPayments.size());
        CreateTillValidator.validate(request);

        TillCreationContext context = resolveCreationContext(businessUnitId);
        validateDefendantAccounts(requestPayments, businessUnitId);
        List<TillPayment> tillPayments = preparePayments(requestPayments, context.businessUnit());
        int paymentCount = requestPayments.size() + (int) tillPayments.stream().filter(TillPayment::hasExcess).count();
        validatePaymentCount(paymentCount);

        TillEntity till = buildTill(requestPayments, (short) paymentCount, context);
        List<PaymentInEntity> payments = tillPayments.stream()
            .flatMap(payment -> toPaymentInRows(payment, till, context.createdDate()))
            .toList();
        tillRepository.save(till);
        paymentInRepository.saveAll(payments);
        createPreAllocatedReport(till, context.userState());
    }

    private void checkPermission(Short businessUnitId) {
        if (!getOpalJwtAuthenticationTokenForCurrentUser()
            .hasPermissionInBusinessUnit(FinesPermission.PROCESS_AND_ALLOCATE_PAYMENTS, businessUnitId)) {
            throw new PermissionNotAllowedException(businessUnitId, FinesPermission.PROCESS_AND_ALLOCATE_PAYMENTS);
        }
    }

    private TillCreationContext resolveCreationContext(Short businessUnitId) {
        BusinessUnitEntity businessUnit = businessUnitRepository.findById(businessUnitId)
            .orElseThrow(() -> new EntityNotFoundException("Business unit not found: " + businessUnitId));

        UserStateV2 userState = userStateService.getUserStateFromSecurityContext();
        if (userState.getName() == null || userState.getName().isBlank()) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR,
                "Authenticated user name is missing or blank");
        }
        return new TillCreationContext(businessUnit, userState, LocalDateTime.now(clock));
    }

    private String resolveOwnedBy(UserStateV2 userState, Short businessUnitId) {
        String businessUnitUserId = getRequiredBusinessUnitUser(userState, businessUnitId).getBusinessUnitUserId();
        if (StringUtils.isBlank(businessUnitUserId)) {
            throw new AccessDeniedException("Business unit user ID is required to create a till");
        }
        return businessUnitUserId;
    }

    private TillEntity buildTill(List<TillsCreatePaymentIn> requestPayments, short paymentCount,
                                 TillCreationContext context) {
        return createTillMapper.toTillEntity(
            context.businessUnit(),
            resolveOwnedBy(context.userState(), context.businessUnit().getBusinessUnitId()),
            context.userState().getName(),
            nextTillNumber(context.businessUnit().getBusinessUnitId()),
            calculateTotalPaymentAmount(requestPayments),
            paymentCount,
            context.createdDate());
    }

    private void createPreAllocatedReport(TillEntity till, UserStateV2 userState) {
        preAllocatedCashTillService.createPreAllocatedReportInstance(till.getTillId(), userState.getUserId(),
            userState.getName());
    }

    private Short nextTillNumber(Short businessUnitId) {
        Long tillNumber = tillRepository.getNextTillNumber(businessUnitId);

        if (tillNumber < Short.MIN_VALUE || tillNumber > Short.MAX_VALUE) {
            throw new IllegalStateException("Till number exceeds supported range for business unit " + businessUnitId);
        }
        return tillNumber.shortValue();
    }

    private static BigDecimal calculateTotalPaymentAmount(List<TillsCreatePaymentIn> payments) {
        return payments.stream()
            .map(payment -> payment.getPaymentDetails().getAmount())
            .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private List<TillPayment> preparePayments(List<TillsCreatePaymentIn> payments, BusinessUnitEntity businessUnit) {
        Set<String> courtFeeCodes = payments.stream()
            .map(payment -> payment.getAdditionalInformation().getCourtFeeCode())
            .filter(Objects::nonNull)
            .collect(Collectors.toSet());
        Map<String, List<CourtFeeEntity>> courtFees = courtFeeCodes.isEmpty() ? Map.of()
            : courtFeeRepository.findAllByBusinessUnitAndCourtFeeCodeIn(businessUnit, courtFeeCodes).stream()
                .collect(Collectors.groupingBy(CourtFeeEntity::getCourtFeeCode));

        return payments.stream()
            .map(payment -> new TillPayment(payment, calculateCourtFeeExcess(payment, courtFees,
                businessUnit.getBusinessUnitId())))
            .toList();
    }

    private static BigDecimal calculateCourtFeeExcess(TillsCreatePaymentIn payment,
                                                      Map<String, List<CourtFeeEntity>> courtFees,
                                                      Short businessUnitId) {
        TillsCreateAdditionalInformation information = payment.getAdditionalInformation();
        String code = information.getCourtFeeCode();
        if (code == null) {
            return BigDecimal.ZERO;
        }
        List<CourtFeeEntity> matches = courtFees.getOrDefault(code, List.of());
        if (matches.size() != 1) {
            throw badRequest("court_fee_code " + code
                + " must identify exactly one Court Fee in business_unit_id " + businessUnitId);
        }
        BigDecimal unitFee = matches.getFirst().getAmount();
        if (unitFee.signum() <= 0) {
            throw badRequest("Court Fee " + code + " must have a positive configured amount");
        }
        BigDecimal feeAmount = unitFee.multiply(BigDecimal.valueOf(information.getNumberOfItems()));
        return payment.getPaymentDetails().getAmount().subtract(feeAmount).max(BigDecimal.ZERO);
    }

    private Stream<PaymentInEntity> toPaymentInRows(TillPayment tillPayment, TillEntity till,
                                                  LocalDateTime paymentDate) {
        TillsCreatePaymentIn requestPayment = tillPayment.request();
        TillsCreateAdditionalInformation information = requestPayment.getAdditionalInformation();
        AssociatedRecordType type = null;
        String id = null;
        if (requestPayment.getPaymentDetails().getDestinationType()
            == TillsCreatePaymentDetails.DestinationTypeEnum.F) {
            type = AssociatedRecordType.DEFENDANT_ACCOUNTS;
            id = requestPayment.getDefendantAccountId().toString();
        } else {
            MiscellaneousAccountEntity account = createTillPayerService.createPayerAccount(
                information, till.getBusinessUnit());
            if (account != null) {
                type = AssociatedRecordType.MISCELLANEOUS_ACCOUNTS;
                id = account.getMiscellaneousAccountId().toString();
            }
        }
        PaymentInEntity firstPayment = createTillMapper.toPaymentIn(requestPayment, till, paymentDate,
            serializeAdditionalInformation(information, information.getNumberOfItems()), type, id);
        if (!tillPayment.hasExcess()) {
            return Stream.of(firstPayment);
        }

        PaymentInEntity excess = createTillMapper.toPaymentIn(requestPayment, till, paymentDate,
            serializeAdditionalInformation(information, (short) 0), type, id);
        firstPayment.setPaymentAmount(firstPayment.getPaymentAmount().subtract(tillPayment.excessAmount()));
        excess.setPaymentAmount(tillPayment.excessAmount());
        // Allocation processes Payment In IDs in order and matches the excess to the preceding fee.
        return Stream.of(firstPayment, excess);
    }

    private void validateDefendantAccounts(List<TillsCreatePaymentIn> payments, Short businessUnitId) {
        Set<Long> ids = payments.stream().map(TillsCreatePaymentIn::getDefendantAccountId)
            .filter(Objects::nonNull).collect(Collectors.toSet());
        if (ids.isEmpty()) {
            return;
        }
        Map<Long, DefendantAccountEntity> accounts = defendantAccountRepository.findAllById(ids).stream()
            .collect(Collectors.toMap(DefendantAccountEntity::getDefendantAccountId, Function.identity()));
        for (Long id : ids) {
            DefendantAccountEntity account = accounts.get(id);
            if (account == null || !businessUnitId.equals(account.getBusinessUnit().getBusinessUnitId())) {
                throw badRequest("defendant_account_id " + id
                    + " must identify an existing account in business_unit_id "
                    + businessUnitId);
            }
        }
    }

    private static void validatePaymentCount(int paymentsCount) {
        if (paymentsCount > Short.MAX_VALUE) {
            throw badRequest("A till cannot contain more than " + Short.MAX_VALUE + " payments");
        }
    }

    private static ResponseStatusException badRequest(String reason) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, reason);
    }

    private String serializeAdditionalInformation(TillsCreateAdditionalInformation information, Short numberOfItems) {
        Map<String, Object> metadata = new LinkedHashMap<>();
        metadata.put("payment_received_from", information.getPaymentReceivedFrom().getValue());
        putIfSupplied(metadata, "payment_reference", information.getPaymentReference());
        putIfSupplied(metadata, "transfer_source",
            information.getTransferSource() == null ? null : information.getTransferSource().getValue());
        putIfSupplied(metadata, "court_fee_code", information.getCourtFeeCode());
        putIfSupplied(metadata, "number_of_items", numberOfItems);
        putIfSupplied(metadata, "suspense_reason_code",
            information.getSuspenseReasonCode() == null ? null : information.getSuspenseReasonCode().getValue());
        putIfSupplied(metadata, "suspense_reason_detail", information.getSuspenseReasonDetail());
        putIfSupplied(metadata, "suspense_note", information.getSuspenseNote());
        try {
            return objectMapper.writeValueAsString(metadata);
        } catch (JacksonException e) {
            throw new IllegalArgumentException("Unable to store payment additional information", e);
        }
    }

    private static void putIfSupplied(Map<String, Object> metadata, String field, Object value) {
        if (value != null) {
            metadata.put(field, value);
        }
    }

    private record TillCreationContext(BusinessUnitEntity businessUnit, UserStateV2 userState,
                                       LocalDateTime createdDate) {
    }

    private record TillPayment(TillsCreatePaymentIn request, BigDecimal excessAmount) {
        boolean hasExcess() {
            return excessAmount.signum() > 0;
        }
    }
}
