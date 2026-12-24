package uk.gov.hmcts.opal.annotation;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

@Target(ElementType.PARAMETER)
@Retention(RetentionPolicy.RUNTIME)
public @interface JsonSchemaValidated {
    String schemaPath(); // Relative to jsonSchemas, or a classpath location with an optional schema fragment.

    /** Use generic validation errors for request bodies containing sensitive data. */
    boolean sensitiveRequest() default false;
}
