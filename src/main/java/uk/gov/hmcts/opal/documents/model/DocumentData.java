package uk.gov.hmcts.opal.documents.model;

import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DocumentData {

    private Header header;

    private Account account;

    private Debtor debtor;

    private Defendant defendant;

    private List<DocumentImposition> impositions;

    private Document document;
}
