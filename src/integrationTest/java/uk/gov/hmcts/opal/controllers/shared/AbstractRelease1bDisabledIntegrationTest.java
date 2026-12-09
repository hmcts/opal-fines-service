package uk.gov.hmcts.opal.controllers.shared;

import uk.gov.hmcts.opal.release.Release1AEnabled;

/**
 * Shared Spring test context configuration for integration tests that require Release 1B to be disabled.
 */
public abstract class AbstractRelease1bDisabledIntegrationTest extends AbstractFeatureToggleIntegrationTest
    implements Release1AEnabled {
}
