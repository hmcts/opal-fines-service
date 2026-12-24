package uk.gov.hmcts.opal.mapper.document;

import java.math.BigDecimal;
import java.util.Optional;
import uk.gov.hmcts.opal.documents.model.LocalisedText;

public interface DocumentElementMapperSupport {

    default BigDecimal toBigDecimalOrZero(BigDecimal value) {
        return Optional.ofNullable(value).orElse(BigDecimal.ZERO);
    }

    default LocalisedText toLocalisedText(String en) {
        return toLocalisedText(en, null);
    }

    default LocalisedText toLocalisedText(String en, String cy) {
        return LocalisedText.builder()
            .en(en)
            .cy(Optional.ofNullable(cy).orElse(en))
            .build();
    }
}
