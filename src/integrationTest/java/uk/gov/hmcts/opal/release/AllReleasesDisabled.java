package uk.gov.hmcts.opal.release;

import org.springframework.test.context.TestPropertySource;

/** Shared feature-flag defaults for the AllReleasesDisabled integration-test configuration. */
@TestPropertySource(properties = {
    "launchdarkly.enabled=false",
    "launchdarkly.default-flag-values.release-1a=false",
    "launchdarkly.default-flag-values.release-1b=false",
    "launchdarkly.default-flag-values.release-1b-1-1=false",
    "launchdarkly.default-flag-values.release-1-b-1-2=false",
    "launchdarkly.default-flag-values.release-1c=false",
    "launchdarkly.default-flag-values.release-1c-payment=false",
    "launchdarkly.default-flag-values.release-1c-write-off=false",
    "launchdarkly.default-flag-values.release-1c-suspense=false",
    "launchdarkly.default-flag-values.release-1c-enforcement-operational-reporting=false",
    "launchdarkly.default-flag-values.release-1c-auto-enforcement-config=false",
    "launchdarkly.default-flag-values.release-1c-banking-interfaces=false"
})
public interface AllReleasesDisabled {
}
