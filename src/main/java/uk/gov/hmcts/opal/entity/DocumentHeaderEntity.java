package uk.gov.hmcts.opal.entity;

import com.fasterxml.jackson.databind.JsonNode;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "document_headers")
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class DocumentHeaderEntity {

    @Id
    @Column(name = "business_unit_id", nullable = false)
    private Short businessUnitId;

    @Column(name = "name_en", length = 100, nullable = false)
    private String nameEn;

    @Column(name = "name_cy", length = 100)
    private String nameCy;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "address_en", columnDefinition = "json", nullable = false)
    private JsonNode addressEn;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "address_cy", columnDefinition = "json")
    private JsonNode addressCy;

    @Column(name = "postcode", length = 10, nullable = false)
    private String postcode;

    @Column(name = "telephone_1", length = 35, nullable = false)
    private String telephone1;

    @Column(name = "telephone_2", length = 35)
    private String telephone2;

    @Column(name = "email_address", length = 80, nullable = false)
    private String emailAddress;
}
