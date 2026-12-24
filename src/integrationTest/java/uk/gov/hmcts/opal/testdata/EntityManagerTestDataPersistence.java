package uk.gov.hmcts.opal.testdata;

import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;
import org.springframework.test.context.transaction.TestTransaction;
import uk.gov.hmcts.opal.entity.businessunit.BusinessUnitEntity;
import uk.gov.hmcts.opal.entity.court.CourtLegacyEntity;
import uk.gov.hmcts.opal.entity.creditoraccount.CreditorAccountEntity;
import uk.gov.hmcts.opal.entity.imposition.ImpositionEntity;
import uk.gov.hmcts.opal.entity.majorcreditor.MajorCreditorEntity;
import uk.gov.hmcts.opal.entity.offence.OffenceLegacyEntity;
import uk.gov.hmcts.opal.entity.result.ResultLegacyEntity;

/**
 * Persists account, party, document and reference entities within the test transaction.
 */
public final class EntityManagerTestDataPersistence implements TestDataPersistence {

    private final EntityManager entityManager;

    public EntityManagerTestDataPersistence(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    @Override
    public <T> T save(T entity) {
        if (!TestTransaction.isActive() || !TestTransaction.isFlaggedForRollback()) {
            throw new IllegalStateException("Test data inserts require an active rollback-enabled test transaction");
        }
        if (entity instanceof BusinessUnitEntity businessUnit) {
            entityManager.flush();
            insertBusinessUnit(businessUnit);
        } else if (entity instanceof CreditorAccountEntity creditor) {
            entityManager.flush();
            creditor.setCreditorAccountId(insertCreditor(creditor));
        } else if (entity instanceof ImpositionEntity imposition) {
            entityManager.flush();
            imposition.setImpositionId(insertImposition(imposition));
        } else if (entity instanceof CourtLegacyEntity court) {
            entityManager.flush();
            court.setCourtId(insertCourt(court));
        } else if (entity instanceof MajorCreditorEntity major) {
            entityManager.flush();
            major.setMajorCreditorId(insertMajorCreditor(major));
        } else if (entity instanceof OffenceLegacyEntity offence) {
            entityManager.flush();
            offence.setOffenceId(insertOffence(offence));
        } else if (entity instanceof ResultLegacyEntity result) {
            entityManager.flush();
            insertResult(result);
        } else {
            entityManager.persist(entity);
        }
        return entity;
    }

    public void flushAndClear() {
        entityManager.flush();
        entityManager.clear();
    }

    private void insertBusinessUnit(BusinessUnitEntity entity) {
        execute("""
                INSERT INTO business_units
                    (business_unit_id, business_unit_name, business_unit_code, business_unit_type,
                     account_number_prefix, account_number_suffix, opal_domain, welsh_language, parent_business_unit_id)
                VALUES (?1, ?2, ?3, CAST(?4 AS t_business_unit_type_enum), ?5, ?6, ?7, ?8, ?9)
                """, entity.getBusinessUnitId(), entity.getBusinessUnitName(), entity.getBusinessUnitCode(),
            entity.getBusinessUnitType() == null ? null : entity.getBusinessUnitType().getLabel(),
            entity.getAccountNumberPrefix(), entity.getAccountNumberSuffix(), entity.getOpalDomain(),
            entity.getWelshLanguage(), entity.getParentBusinessUnit() == null
                ? null : entity.getParentBusinessUnit().getBusinessUnitId());
    }

    // Paired reference rows use negative IDs to avoid independent current-table sequence allocations.
    private long insertCourt(CourtLegacyEntity entity) {
        long id = insert("""
                INSERT INTO courts_legacy
                    (court_id, business_unit_id, court_code, name, address_line_1, postcode, court_type, division)
                VALUES (-nextval('legacy_court_id_seq'), ?1, ?2, ?3, ?4, ?5, ?6, ?7)
                RETURNING court_id
                """, entity.getBusinessUnitId(), entity.getCourtCode(), entity.getName(), entity.getAddressLine1(),
            entity.getPostcode(), entity.getCourtType(), entity.getDivision());
        execute("""
            INSERT INTO courts
                (court_id, business_unit_id, court_code, name, address_line_1, postcode, court_type, division)
            SELECT court_id, business_unit_id, court_code, name, address_line_1, postcode, court_type, division
            FROM courts_legacy WHERE court_id = ?1
            """, id);
        return id;
    }

    private long insertMajorCreditor(MajorCreditorEntity entity) {
        long id = insert("""
                INSERT INTO major_creditors
                    (major_creditor_id, business_unit_id, major_creditor_code, name,
                     address_line_1, address_line_2, address_line_3, address_line_4, address_line_5, postcode)
                VALUES (-nextval('major_creditor_id_seq'), ?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8, ?9)
                RETURNING major_creditor_id
                """, entity.getBusinessUnitId(), entity.getMajorCreditorCode(), entity.getName(),
            entity.getAddressLine1(),
            entity.getAddressLine2(), entity.getAddressLine3(), entity.getAddressLine4(), entity.getAddressLine5(),
            entity.getPostcode());
        execute("""
            INSERT INTO major_creditors_legacy
                (major_creditor_id, business_unit_id, major_creditor_code, name,
                 address_line_1, address_line_2, address_line_3, postcode)
            SELECT major_creditor_id, business_unit_id, major_creditor_code, name,
                   address_line_1, address_line_2, address_line_3, postcode
            FROM major_creditors WHERE major_creditor_id = ?1
            """, id);
        return id;
    }

    private long insertOffence(OffenceLegacyEntity entity) {
        long id = insert("""
                INSERT INTO offences_legacy
                    (offence_id, business_unit_id, cjs_code, offence_title, offence_title_cy, date_used_from)
                VALUES (?1, ?2, ?3, ?4, ?5, ?6)
                RETURNING offence_id
                """, AssignedTestDataKeys.offenceId(), entity.getBusinessUnitId(), entity.getCjsCode(),
            entity.getOffenceTitle(),
            entity.getOffenceTitleCy(),
            entity.getDateUsedFrom());
        execute("""
            INSERT INTO offences
                (offence_id, business_unit_id, cjs_code, offence_title, offence_title_cy, date_used_from)
            SELECT offence_id, business_unit_id, cjs_code, offence_title, offence_title_cy, date_used_from
            FROM offences_legacy WHERE offence_id = ?1
            """, id);
        return id;
    }

    private void insertResult(ResultLegacyEntity entity) {
        execute("""
                INSERT INTO results_legacy
                    (result_id, result_title, result_title_cy, result_type, active, imposition, imposition_accruing,
                     enforcement, enforcement_override, further_enforcement_warn, further_enforcement_disallow,
                     enforcement_hold, requires_enforcer, generates_hearing, generates_warrant, collection_order,
                     extend_ttp_disallow, extend_ttp_preserve_last_enf, prevent_payment_card, lists_monies,
                     manual_enforcement)
                VALUES (?1, ?2, ?3, CAST(?4 AS t_result_type_enum), ?5, ?6, ?7,
                        ?8, ?9, ?10, ?11, ?12, ?13, ?14, ?15, ?16, ?17, ?18, ?19, ?20, ?21)
                """, entity.getResultId(), entity.getResultTitle(), entity.getResultTitleCy(),
            entity.getResultType().getLabel(),
            entity.isActive(), entity.isImposition(), entity.getImpositionAccruing(), entity.isEnforcement(),
            entity.isEnforcementOverride(), entity.isFurtherEnforcementWarn(), entity.isFurtherEnforcementDisallow(),
            entity.isEnforcementHold(), entity.isRequiresEnforcer(), entity.isGeneratesHearing(),
            entity.isGeneratesWarrant(),
            entity.isCollectionOrder(), entity.isExtendTtpDisallow(), entity.isExtendTtpPreserveLastEnf(),
            entity.isPreventPaymentCard(), entity.isListsMonies(), entity.isManualEnforcement());
        execute("""
            INSERT INTO results
                (result_id, result_title, result_title_cy, result_type, active, imposition, imposition_accruing,
                 enforcement, enforcement_override, further_enforcement_warn, further_enforcement_disallow,
                 enforcement_hold, requires_enforcer, generates_hearing, generates_warrant, collection_order,
                 extend_ttp_disallow, extend_ttp_preserve_last_enf, prevent_payment_card, lists_monies,
                 manual_enforcement)
            SELECT result_id, result_title, result_title_cy, result_type, active, imposition, imposition_accruing,
                   enforcement, enforcement_override, further_enforcement_warn, further_enforcement_disallow,
                   enforcement_hold, requires_enforcer, generates_hearing, generates_warrant, collection_order,
                   extend_ttp_disallow, extend_ttp_preserve_last_enf, prevent_payment_card, lists_monies,
                   manual_enforcement
            FROM results_legacy WHERE result_id = ?1
            """, entity.getResultId());
    }

    private long insertCreditor(CreditorAccountEntity entity) {
        return insert("""
                INSERT INTO creditor_accounts
                    (creditor_account_id, business_unit_id, account_number, creditor_account_type, prosecution_service,
                     major_creditor_id, minor_creditor_party_id, repayment, hold_payout, pay_by_bacs,
                     bank_sort_code, bank_account_number, bank_account_reference, version_number)
                VALUES (nextval('creditor_account_id_seq'), ?1, ?2, CAST(?3 AS t_creditor_account_type_enum),
                        ?4, ?5, ?6, ?7, ?8, ?9,
                        ?10, ?11, ?12, 0)
                RETURNING creditor_account_id
                """, entity.getBusinessUnitId(), entity.getAccountNumber(), entity.getCreditorAccountType().name(),
            entity.isProsecutionService(), entity.getMajorCreditorId(), entity.getMinorCreditorPartyId(),
            entity.isRepayment(), entity.isHoldPayout(), entity.isPayByBacs(), entity.getBankSortCode(),
            entity.getBankAccountNumber(), entity.getBankAccountReference());
    }

    private long insertImposition(ImpositionEntity entity) {
        return insert("""
                INSERT INTO impositions
                    (imposition_id, defendant_account_id, creditor_account_id, result_id, imposing_court_id,
                     posted_date, imposed_date, imposed_amount, paid_amount, offence_id, offence_code, offence_title)
                VALUES (nextval('imposition_id_seq'), ?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8, ?9, ?10, ?11)
                RETURNING imposition_id
                """, entity.getDefendantAccountId(), entity.getCreditorAccountId(), entity.getResultId(),
            entity.getImposingCourtId(), entity.getPostedDate(), entity.getImposedDate(), entity.getImposedAmount(),
            entity.getPaidAmount(), entity.getOffenceId(), entity.getOffenceCode(), entity.getOffenceTitle());
    }

    private void execute(String sql, Object... parameters) {
        query(sql, parameters).executeUpdate();
    }

    private long insert(String sql, Object... parameters) {
        return ((Number) query(sql, parameters).getSingleResult()).longValue();
    }

    private Query query(String sql, Object... parameters) {
        Query query = entityManager.createNativeQuery(sql);
        for (int index = 0; index < parameters.length; index++) {
            query.setParameter(index + 1, parameters[index]);
        }
        return query;
    }
}
