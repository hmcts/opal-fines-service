package uk.gov.hmcts.opal.entity;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonRawValue;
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
import jakarta.persistence.SequenceGenerator;
import jakarta.persistence.Table;
import jakarta.xml.bind.annotation.XmlAccessType;
import jakarta.xml.bind.annotation.XmlAccessorType;
import jakarta.xml.bind.annotation.XmlRootElement;
import jakarta.xml.bind.annotation.adapters.XmlJavaTypeAdapter;
import java.time.LocalDateTime;
import java.util.UUID;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.ColumnDefault;
import org.hibernate.annotations.ColumnTransformer;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import uk.gov.hmcts.opal.entity.businessunit.BusinessUnitEntity;
import uk.gov.hmcts.opal.entity.converter.AssociatedRecordTypeConverter;
import uk.gov.hmcts.opal.entity.converter.DocumentEntityStatusConverter;
import uk.gov.hmcts.opal.entity.document.DocumentEntityStatus;
import uk.gov.hmcts.opal.util.LocalDateTimeAdapter;

@Entity
@Table(name = "document_instances")
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
@JsonIgnoreProperties({"hibernateLazyInitializer", "handler"})
@XmlRootElement
@XmlAccessorType(XmlAccessType.FIELD)
public class DocumentInstanceEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "document_instance_id_seq_generator")
    @SequenceGenerator(name = "document_instance_id_seq_generator", sequenceName = "document_instance_id_seq",
        allocationSize = 1)
    @Column(name = "document_instance_id", nullable = false)
    private Long documentInstanceId;

    @ManyToOne
    @JoinColumn(name = "document_id", nullable = false)
    private DocumentEntity document;

    @ManyToOne
    @JoinColumn(name = "business_unit_id", nullable = false)
    private BusinessUnitEntity businessUnit;

    @Column(name = "requested_at", nullable = false)
    @XmlJavaTypeAdapter(LocalDateTimeAdapter.class)
    private LocalDateTime requestedAt;

    @Column(name = "requested_by", length = 20, nullable = false)
    private String requestedBy;

    @Column(name = "requested_by_name", length = 100, nullable = false)
    private String requestedByName;

    @Column(name = "generated_at")
    @XmlJavaTypeAdapter(LocalDateTimeAdapter.class)
    private LocalDateTime generatedAt;

    @Column(name = "downloaded_by", length = 20)
    private String downloadedBy;

    @Column(name = "downloaded_by_name", length = 100)
    private String downloadedByName;

    @Convert(converter = AssociatedRecordTypeConverter.class)
    @ColumnTransformer(write = "?::t_associated_record_type_enum")
    @Column(name = "associated_record_type", length = 30, columnDefinition = "t_associated_record_type_enum")
    private AssociatedRecordType associatedRecordType;

    @Column(name = "associated_record_id", nullable = false)
    private Long associatedRecordId;

    @Convert(converter = DocumentEntityStatusConverter.class)
    @ColumnTransformer(write = "?::t_di_status_enum")
    @Column(name = "status", length = 20, nullable = false, columnDefinition = "t_di_status_enum")
    private DocumentEntityStatus status;

    @Column(name = "downloaded_at")
    @XmlJavaTypeAdapter(LocalDateTimeAdapter.class)
    private LocalDateTime downloadedAt;

    @Column(name = "template_name", length = 100, nullable = false)
    private String templateName;

    @Column(name = "location_uuid")
    private UUID locationUUID;

    @Column(name = "document_parameters_values", columnDefinition = "json")
    @ColumnTransformer(write = "?::jsonb")
    @JsonRawValue
    private String documentParametersValues;

    @Column(name = "pdpl_json", columnDefinition = "json")
    @ColumnTransformer(write = "?::jsonb")
    @JsonRawValue
    private String pdplJson;

    @Column(name = "document_subject_account_id", nullable = false)
    private Long documentSubjectAccountId;

    @Column(name = "batch_number", nullable = false)
    private Long batchNumber;

    @Column(name = "source", nullable = false, columnDefinition = "t_di_source_enum")
    @ColumnDefault("'NOT_ENFORCEMENT'")
    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    private DocumentInstanceSource source;

}
