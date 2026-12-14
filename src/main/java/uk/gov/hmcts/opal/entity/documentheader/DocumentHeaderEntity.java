package uk.gov.hmcts.opal.entity.documentheader;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.ToString;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import uk.gov.hmcts.opal.entity.businessunit.BusinessUnitEntity;

@Entity
@Table(name = "document_headers")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode(exclude = "businessUnit")
@ToString(exclude = "businessUnit")
@JsonIgnoreProperties({"hibernateLazyInitializer", "handler"})
public class DocumentHeaderEntity {

    @Id
    @Column(name = "business_unit_id", nullable = false)
    private Short businessUnitId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "business_unit_id", insertable = false, updatable = false, nullable = false,
        foreignKey = @ForeignKey(name = "dh_business_unit_id_fk"))
    private BusinessUnitEntity businessUnit;

    @Column(name = "name_en", length = 100, nullable = false)
    private String nameEn;

    @Column(name = "name_cy", length = 100)
    private String nameCy;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "address_en", columnDefinition = "json", nullable = false)
    private DocumentHeaderAddress addressEn;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "address_cy", columnDefinition = "json")
    private DocumentHeaderAddress addressCy;

    @Column(name = "postcode", length = 10, nullable = false)
    private String postcode;

    @Column(name = "telephone_1", length = 35, nullable = false)
    private String telephone1;

    @Column(name = "telephone_2", length = 35, nullable = false)
    private String telephone2;

    @Column(name = "email_address", length = 80, nullable = false)
    private String emailAddress;
}
