package uk.gov.hmcts.opal.release;

import org.springframework.test.context.TestPropertySource;

/** Shared feature-flag defaults for the Release1CEnabled integration-test configuration. */
@TestPropertySource(properties = {
    "launchdarkly.enabled=false",
    "launchdarkly.default-flag-values.release-1a=true",
    "launchdarkly.default-flag-values.release-1b=true",
    "launchdarkly.default-flag-values.release-1b-1-1=true",
    "launchdarkly.default-flag-values.release-1-b-1-2=true",
    "launchdarkly.default-flag-values.release-1c=true",
    "launchdarkly.default-flag-values.release-1c-payment=true",
    "launchdarkly.default-flag-values.release-1c-write-off=true",
    "launchdarkly.default-flag-values.release-1c-suspense=true",
    "launchdarkly.default-flag-values.release-1c-enforcement-operational-reporting=true",
    "launchdarkly.default-flag-values.release-1c-auto-enforcement-config=true",
    "launchdarkly.default-flag-values.release-1c-banking-interfaces=true"
})
public interface Release1CEnabled {
}
