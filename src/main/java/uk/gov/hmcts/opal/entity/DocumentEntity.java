package uk.gov.hmcts.opal.entity;

import com.fasterxml.jackson.annotation.JsonIdentityInfo;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonRawValue;
import com.fasterxml.jackson.annotation.ObjectIdGenerators;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import jakarta.xml.bind.annotation.XmlAccessType;
import jakarta.xml.bind.annotation.XmlAccessorType;
import jakarta.xml.bind.annotation.XmlRootElement;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.ColumnTransformer;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import uk.gov.hmcts.opal.entity.report.SupportedFileType;

@Entity
@Table(name = "documents")
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
@JsonIgnoreProperties({"hibernateLazyInitializer", "handler"})
@JsonIdentityInfo(generator = ObjectIdGenerators.PropertyGenerator.class, property = "documentId")
@XmlRootElement
@XmlAccessorType(XmlAccessType.FIELD)
public class DocumentEntity {

    @Id
    @Column(name = "document_id", length = 10, nullable = false)
    private String documentId;

    @Column(name = "document_language", length = 2, nullable = false)
    @Enumerated(EnumType.STRING)
    private DocumentLanguage documentLanguage;

    @Column(name = "document_parameters", columnDefinition = "json")
    @ColumnTransformer(write = "?::jsonb")
    @JsonRawValue
    private String documentParameters;

    @Column(name = "template_name", length = 100)
    private String templateName;

    @Column(name = "document_name", length = 100, nullable = false)
    private String documentName;

    @JdbcTypeCode(SqlTypes.ARRAY)
    @Column(name = "document_elements", columnDefinition = "t_document_element_enum[]")
    private List<DocumentElement> documentElements;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    @Column(name = "document_type", nullable = false, columnDefinition = "t_document_type_enum")
    private DocumentType documentType;

    @JdbcTypeCode(SqlTypes.ARRAY)
    @Column(name = "supported_file_types", columnDefinition = "r_supported_file_type_enum[]")
    private List<SupportedFileType> supportedFileTypes;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    @Column(name = "document_subject", nullable = false, columnDefinition = "t_document_subject_enum")
    private DocumentSubject documentSubject;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    @Column(name = "document_category", nullable = false, columnDefinition = "t_document_category_enum")
    private DocumentCategory documentCategory;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    @Column(name = "document_group", nullable = false, columnDefinition = "t_document_group_enum")
    private DocumentGroup documentGroup;

    @Column(name = "version_number")
    @Version
    private Long versionNumber;
}
