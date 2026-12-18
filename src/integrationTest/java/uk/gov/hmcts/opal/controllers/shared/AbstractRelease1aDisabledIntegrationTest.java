package uk.gov.hmcts.opal.controllers.shared;

import uk.gov.hmcts.opal.release.AllReleasesDisabled;

/**
 * Shared Spring test context configuration for integration tests that require Release 1A to be disabled.
 */
public abstract class AbstractRelease1aDisabledIntegrationTest extends AbstractFeatureToggleIntegrationTest
    implements AllReleasesDisabled {
}
