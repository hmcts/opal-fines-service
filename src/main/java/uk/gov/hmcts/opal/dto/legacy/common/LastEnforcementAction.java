package uk.gov.hmcts.opal.dto.legacy.common;

import jakarta.xml.bind.annotation.XmlAccessType;
import jakarta.xml.bind.annotation.XmlAccessorType;
import jakarta.xml.bind.annotation.XmlElement;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@XmlAccessorType(XmlAccessType.FIELD)
public class LastEnforcementAction {

    @XmlElement(name = "last_enforcement_action_id")
    private String lastEnforcementActionId;

    @XmlElement(name = "last_enforcement_action_title")
    private String lastEnforcementActionTitle;
}
