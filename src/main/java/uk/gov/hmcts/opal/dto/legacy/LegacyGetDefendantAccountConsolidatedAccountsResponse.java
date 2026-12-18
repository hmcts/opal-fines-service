package uk.gov.hmcts.opal.dto.legacy;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.xml.bind.annotation.XmlAccessType;
import jakarta.xml.bind.annotation.XmlAccessorType;
import jakarta.xml.bind.annotation.XmlElement;
import jakarta.xml.bind.annotation.XmlElementWrapper;
import jakarta.xml.bind.annotation.XmlRootElement;
import java.math.BigInteger;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import uk.gov.hmcts.opal.common.legacy.model.ErrorResponse;
import uk.gov.hmcts.opal.common.legacy.model.HasErrorResponse;
import uk.gov.hmcts.opal.dto.ToXmlString;

@Builder
@Data
@AllArgsConstructor
@NoArgsConstructor
@XmlRootElement(name = "response")
@XmlAccessorType(XmlAccessType.FIELD)
public class LegacyGetDefendantAccountConsolidatedAccountsResponse implements ToXmlString, HasErrorResponse {

    @XmlElement(name = "error_response")
    private ErrorResponse errorResponse;

    @JsonProperty("version")
    @XmlElement(name = "version")
    private BigInteger version;

    @JsonProperty("consolidated_accounts")
    @XmlElementWrapper(name = "consolidated_accounts")
    @XmlElement(name = "consolidated_accounts_element")
    private List<LegacyConsolidatedAccount> consolidatedAccounts;

}
