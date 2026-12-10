package uk.gov.hmcts.opal.util;

import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.IOException;
import java.io.StringReader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;
import javax.xml.XMLConstants;
import javax.xml.transform.stream.StreamSource;
import javax.xml.validation.Schema;
import javax.xml.validation.SchemaFactory;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.core.io.ClassPathResource;
import org.xml.sax.SAXException;

class LegacyXmlSchemaTest {

    private static final String UPDATE_DEFENDANT_RESPONSE =
        "updateDefendantAccount/update_defendant_account_response.xsd";
    private static final String CONSOLIDATED_ACCOUNTS_RESPONSE =
        "getDefendantAccountConsolidatedAccounts/get_defendant_account_consolidated_accounts_response.xsd";
    private static final String MINOR_CREDITOR_RESPONSE = "getMinorCreditor/get_minor_creditor_account_response.xsd";
    private static final String UPDATE_MINOR_CREDITOR_RESPONSE =
        "updateMinorCreditor/update_minor_creditor_account_response.xsd";

    @ParameterizedTest
    @MethodSource("schemaPaths")
    void compilesWithBundledDependencies(String schemaPath) throws IOException, SAXException {
        compile(schemaPath);
    }

    @ParameterizedTest
    @ValueSource(strings = {"instalment", "installment"})
    void acceptsSupportedPaymentTermsSpellingAndAccountVersion(String spelling) throws IOException, SAXException {
        validate("getDefendantAccountPaymentTerms/get_defendant_account_payment_terms_response.xsd", """
            <response>
              <version>9223372036854775808</version>
              <payment_terms>
                <payment_terms_type><payment_terms_type_code>I</payment_terms_type_code></payment_terms_type>
                <%1$s_period><%1$s_period_code>M</%1$s_period_code></%1$s_period>
                <%1$s_amount>45.00</%1$s_amount>
              </payment_terms>
            </response>
            """.formatted(spelling));
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "<note_text>Example</note_text>",
        "<note_details><note_text>Example</note_text></note_details>"
    })
    void acceptsFlatAndNestedDefendantHistoryNotes(String details) throws IOException, SAXException {
        validate("getDefendantAccountHistory/get_defendant_account_history_response.xsd", """
            <response>
              <history_items>
                <history_items_element>
                  <posted_details><posted_date>2026-01-01T09:00:00</posted_date></posted_details>
                  <type>Note</type>
                  <details>%s</details>
                </history_items_element>
              </history_items>
            </response>
            """.formatted(details));
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "getMajorCreditorAccountHistory/get_major_creditor_account_history_response.xsd",
        "getMinorCreditorAccountHistory/get_minor_creditor_account_history_response.xsd"
    })
    void acceptsDateOnlyCreditorHistoryStatus(String schemaPath) throws IOException, SAXException {
        validate(schemaPath, """
            <response>
              <history_items>
                <history_items_element>
                  <posted_details><posted_date>2026-01-01T09:00:00</posted_date></posted_details>
                  <type>Financial</type>
                  <details>
                    <transaction_type>
                      <transaction_type>PAYMNT</transaction_type>
                      <transaction_type_display_name>Payment</transaction_type_display_name>
                    </transaction_type>
                    <status_date>2026-01-02</status_date>
                  </details>
                </history_items_element>
              </history_items>
            </response>
            """);
    }

    @ParameterizedTest
    @MethodSource("successfulResponses")
    void acceptsSupportedResponse(String schemaPath, String xml) throws IOException, SAXException {
        validate(schemaPath, xml);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        UPDATE_DEFENDANT_RESPONSE, CONSOLIDATED_ACCOUNTS_RESPONSE, MINOR_CREDITOR_RESPONSE,
        UPDATE_MINOR_CREDITOR_RESPONSE
    })
    void acceptsGatewayErrorEnvelope(String schemaPath) throws IOException, SAXException {
        validate(schemaPath, """
            <response>
              <error_response>
                <error_code>NOT_FOUND</error_code>
                <error_message>Account not found</error_message>
              </error_response>
            </response>
            """);
    }

    @ParameterizedTest
    @MethodSource("invalidPayloads")
    void rejectsInvalidPayload(String schemaPath, String xml) throws IOException, SAXException {
        var validator = compile(schemaPath).newValidator();
        assertThrows(SAXException.class, () -> validator.validate(new StreamSource(new StringReader(xml))));
    }

    private static List<String> schemaPaths() throws IOException {
        Path root = new ClassPathResource("xsd/legacy").getFile().toPath();
        try (Stream<Path> paths = Files.walk(root)) {
            return paths.filter(path -> path.toString().endsWith(".xsd"))
                .map(path -> root.relativize(path).toString())
                .sorted()
                .toList();
        }
    }

    private static Stream<Arguments> successfulResponses() {
        String minorCreditor = """
            <response>
              <account_version>9223372036854775808</account_version>
              <creditor_account_id>1</creditor_account_id>
              <party_details>
                <organisation_flag>true</organisation_flag>
                <organisation_details><organisation_name>Test Creditor</organisation_name></organisation_details>
              </party_details>
              <address><address_line_1>Test address</address_line_1></address>
              <payment><pay_by_bacs>false</pay_by_bacs><hold_payment>true</hold_payment></payment>
            </response>
            """;
        return Stream.of(
            Arguments.of(MINOR_CREDITOR_RESPONSE, minorCreditor),
            Arguments.of(UPDATE_MINOR_CREDITOR_RESPONSE, minorCreditor),
            Arguments.of(UPDATE_DEFENDANT_RESPONSE, """
                <response><defendant_account_id>1</defendant_account_id><version>2</version></response>
                """),
            Arguments.of(CONSOLIDATED_ACCOUNTS_RESPONSE, """
                <response>
                  <version>2</version>
                  <consolidatedAccounts>
                    <consolidatedAccounts_element>
                      <accountId>1</accountId>
                      <accountNumber>12345678</accountNumber>
                      <dateImposed>2026-01-01</dateImposed>
                    </consolidatedAccounts_element>
                  </consolidatedAccounts>
                </response>
                """),
            Arguments.of(CONSOLIDATED_ACCOUNTS_RESPONSE, """
                <response><version>2</version><consolidatedAccounts/></response>
                """),
            Arguments.of("getDefendantAccountImpositions/get_defendant_account_impositions_response.xsd", """
                <response>
                  <version>9223372036854775808</version>
                  <impositions>
                    <impositions_element>
                      <posted_details><posted_date>2026-01-01T09:00:00</posted_date></posted_details>
                      <result><result_id>FO</result_id><result_title>Fine</result_title></result>
                      <creditor>
                        <creditor_account_type><creditor_account_type>CF</creditor_account_type></creditor_account_type>
                        <creditor_account_id>1</creditor_account_id>
                      </creditor>
                      <imposed_amount>-250.00</imposed_amount>
                      <paid_amount>0.00</paid_amount>
                      <balance>-250.00</balance>
                      <date_imposed>2026-01-01</date_imposed>
                      <offence><offence_id>1</offence_id><offence_title>Test offence</offence_title></offence>
                      <imposition_id>1</imposition_id>
                    </impositions_element>
                  </impositions>
                </response>
                """)
        );
    }

    private static Stream<Arguments> invalidPayloads() {
        return Stream.of(
            Arguments.of(UPDATE_DEFENDANT_RESPONSE, """
                <request><defendant_account_id>1</defendant_account_id><version>2</version></request>
                """),
            Arguments.of("addDefendantAccountPaymentCard/add_defendant_account_payment_card_request.xsd", """
                <request>
                  <business_unit_id>1</business_unit_id>
                  <business_unit_user_id>Operator</business_unit_user_id>
                  <version>2</version>
                </request>
                """)
        );
    }

    private static Schema compile(String schemaPath) throws IOException, SAXException {
        var factory = SchemaFactory.newInstance(XMLConstants.W3C_XML_SCHEMA_NS_URI);
        factory.setProperty(XMLConstants.ACCESS_EXTERNAL_DTD, "");
        factory.setProperty(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "file");
        return factory.newSchema(new ClassPathResource("xsd/legacy/" + schemaPath).getURL());
    }

    private static void validate(String schemaPath, String xml) throws IOException, SAXException {
        compile(schemaPath).newValidator().validate(new StreamSource(new StringReader(xml)));
    }
}
