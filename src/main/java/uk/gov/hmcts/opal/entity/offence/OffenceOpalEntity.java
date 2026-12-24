package uk.gov.hmcts.opal.entity.offence;

import com.fasterxml.jackson.annotation.JsonIdentityInfo;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.ObjectIdGenerators;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.NamedEntityGraph;
import jakarta.persistence.Table;
import jakarta.xml.bind.annotation.XmlAccessType;
import jakarta.xml.bind.annotation.XmlAccessorType;
import jakarta.xml.bind.annotation.XmlRootElement;
import jakarta.xml.bind.annotation.XmlType;
import jakarta.xml.bind.annotation.adapters.XmlJavaTypeAdapter;
import java.time.LocalDateTime;
import lombok.AllArgsConstructor;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.ToString;
import lombok.experimental.SuperBuilder;
import uk.gov.hmcts.opal.util.LocalDateTimeAdapter;

@Getter
@Setter
@SuperBuilder
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode
@ToString
@JsonIgnoreProperties({"hibernateLazyInitializer", "handler"})
@JsonIdentityInfo(generator = ObjectIdGenerators.PropertyGenerator.class, property = "cjsCode")
@XmlRootElement
@XmlAccessorType(XmlAccessType.FIELD)
@XmlType(name = "OpalOffence")
@Entity
@Table(name = "offences")
@NamedEntityGraph(name = OffenceOpalEntity.ENTITY_GRAPH_LITE)
public class OffenceOpalEntity {

    public static final String ENTITY_GRAPH_LITE = "OffenceOpalEntity.lite";

    @Id
    @Column(name = "cjs_code", length = 10, nullable = false)
    private String cjsCode;

    @Column(name = "offence_title", length = 120, nullable = false)
    private String offenceTitle;

    @Column(name = "offence_title_cy", length = 120)
    private String offenceTitleCy;

    @Column(name = "date_used_from", nullable = false)
    @XmlJavaTypeAdapter(LocalDateTimeAdapter.class)
    private LocalDateTime dateUsedFrom;

    @Column(name = "date_used_to")
    @XmlJavaTypeAdapter(LocalDateTimeAdapter.class)
    private LocalDateTime dateUsedTo;

    @Column(name = "offence_oas")
    private String offenceOas;

    @Column(name = "offence_oas_cy")
    private String offenceOasCy;
}
