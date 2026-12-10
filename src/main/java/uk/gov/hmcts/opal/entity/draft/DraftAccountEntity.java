package uk.gov.hmcts.opal.entity.draft;

import static uk.gov.hmcts.opal.entity.draft.StoredProcedureNames.BUSINESS_UNIT_ID;
import static uk.gov.hmcts.opal.entity.draft.StoredProcedureNames.DB_PROC_NAME;
import static uk.gov.hmcts.opal.entity.draft.StoredProcedureNames.DEF_ACC_ID;
import static uk.gov.hmcts.opal.entity.draft.StoredProcedureNames.DEF_ACC_NO;
import static uk.gov.hmcts.opal.entity.draft.StoredProcedureNames.DOCUMENT_INSTANCE_IDS;
import static uk.gov.hmcts.opal.entity.draft.StoredProcedureNames.DRAFT_ACC_ID;
import static uk.gov.hmcts.opal.entity.draft.StoredProcedureNames.JPA_PROC_NAME;
import static uk.gov.hmcts.opal.entity.draft.StoredProcedureNames.POSTED_BY;
import static uk.gov.hmcts.opal.entity.draft.StoredProcedureNames.POSTED_BY_NAME;

import com.fasterxml.jackson.annotation.JsonIdentityInfo;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonRawValue;
import com.fasterxml.jackson.annotation.ObjectIdGenerators;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.NamedStoredProcedureQuery;
import jakarta.persistence.ParameterMode;
import jakarta.persistence.SequenceGenerator;
import jakarta.persistence.StoredProcedureParameter;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.math.BigInteger;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Optional;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.ColumnTransformer;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import uk.gov.hmcts.opal.entity.businessunit.BusinessUnitEntity;
import uk.gov.hmcts.opal.entity.converter.DraftAccountTypeConverter;
import uk.gov.hmcts.opal.util.Versioned;

@Entity
@Table(name = "draft_accounts")
@Getter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@JsonIgnoreProperties({"hibernateLazyInitializer", "handler"})
@JsonIdentityInfo(generator = ObjectIdGenerators.PropertyGenerator.class, property = "draftAccountId")
@NamedStoredProcedureQuery(name = JPA_PROC_NAME, procedureName = DB_PROC_NAME, parameters = {
    @StoredProcedureParameter(mode = ParameterMode.IN, name = DRAFT_ACC_ID, type = Long.class),
    @StoredProcedureParameter(mode = ParameterMode.IN, name = BUSINESS_UNIT_ID, type = Short.class),
    @StoredProcedureParameter(mode = ParameterMode.IN, name = POSTED_BY, type = String.class),
    @StoredProcedureParameter(mode = ParameterMode.IN, name = POSTED_BY_NAME, type = String.class),
    @StoredProcedureParameter(mode = ParameterMode.OUT, name = DEF_ACC_NO, type = String.class),
    @StoredProcedureParameter(mode = ParameterMode.OUT, name = DEF_ACC_ID, type = Long.class),
    @StoredProcedureParameter(mode = ParameterMode.OUT, name = DOCUMENT_INSTANCE_IDS, type = Long[].class)
})
public class DraftAccountEntity implements Versioned {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "draft_account_id_seq_generator")
    @SequenceGenerator(name = "draft_account_id_seq_generator", sequenceName = "draft_account_id_seq",
        allocationSize = 1)
    @Column(name = "draft_account_id", nullable = false)
    @Setter
    private Long draftAccountId;

    @ManyToOne
    @JoinColumn(name = "business_unit_id", nullable = false)
    private BusinessUnitEntity businessUnit;

    @Column(name = "created_date", nullable = false)
    private LocalDateTime createdDate;

    @Setter
    @Column(name = "submitted_by", length = 20, nullable = false)
    private String submittedBy;

    @Setter
    @Column(name = "submitted_by_name", length = 100, nullable = false)
    private String submittedByName;

    @Setter
    @Column(name = "validated_date")
    private LocalDateTime validatedDate;

    @Setter
    @Column(name = "validated_by", length = 20)
    private String validatedBy;

    @Setter
    @Column(name = "validated_by_name", length = 100)
    private String validatedByName;

    @Setter
    @Column(name = "account", columnDefinition = "json", nullable = false)
    @ColumnTransformer(write = "?::jsonb")
    @JsonRawValue
    private String account;

    @Setter
    @Column(name = "account_type", length = 30, nullable = false, columnDefinition = "t_da_account_type_enum")
    @ColumnTransformer(write = "?::t_da_account_type_enum")
    @Convert(converter = DraftAccountTypeConverter.class)
    private DraftAccountType accountType;

    @Setter
    @Column(name = "account_id")
    private Long accountId;

    @Setter
    @Column(name = "account_snapshot", columnDefinition = "json", nullable = false)
    @ColumnTransformer(write = "?::jsonb")
    @JsonRawValue
    private String accountSnapshot;

    @Column(name = "account_status", length = 30, nullable = false, columnDefinition = "t_dra_account_status_enum")
    @ColumnTransformer(write = "?::t_dra_account_status_enum")
    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    private DraftAccountStatus accountStatus; // change via changeStatus() (do not add setter method)

    @Column(name = "account_status_date", nullable = false)
    private LocalDateTime accountStatusDate;

    @Setter
    @Column(name = "status_message")
    private String statusMessage;

    @Setter
    @Column(name = "timeline_data", columnDefinition = "json")
    @ColumnTransformer(write = "?::jsonb")
    @JsonRawValue
    private String timelineData;

    @Setter
    @Column(name = "account_number", length = 25)
    private String accountNumber;

    @Column(name = "source", nullable = false, columnDefinition =  "t_dra_source_enum")
    @ColumnTransformer(write = "?::t_dra_source_enum")
    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    private DraftAccountSource source;

    @Column(name = "source_reference")
    private Long sourceReference;

    @Setter
    @Column(name = "version_number")
    @Version
    private Long versionNumber;

    @Override
    public BigInteger getVersion() {
        return Optional.ofNullable(versionNumber).map(BigInteger::valueOf).orElse(null);
    }

    public void changeStatus(DraftAccountStatus newStatus, Clock clock) {
        // accountStatus is nullable in the db, but this is incorrect. New draft accounts are SUBMITTED, and while
        // waiting for Legacy the service uses LEGACY_PENDING, so no need for a null check here.
        if (!accountStatus.canUpdateTo(newStatus)) {
            throw new IllegalArgumentException("Cannot update from " + accountStatus + " to " + newStatus);
        }
        accountStatus = newStatus;
        accountStatusDate = LocalDateTime.now(clock);
    }
}
