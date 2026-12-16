# OpenAPI Guidelines

This document defines how OpenAPI source files and component names are organised
in `opal-fines-service`. Follow it before adding, moving, or renaming an
endpoint or schema.

## Source and generated artefacts

The service contracts are the top-level YAML files under
[`src/main/resources/openapi`](../src/main/resources/openapi/).
[`OpenApiBundler`](../src/openApi/java/uk/gov/hmcts/opal/openapi/OpenApiBundler.java)
combines them into `build/openapi-bundled.yaml`. OpenAPI Generator produces
Spring interfaces and models under `build/generated/openapi`. Make changes in
the source YAML or maintained generator configuration and leave generated
output out of version control.

The `hmrc/` and `filehandler/` subdirectories contain external API specs.
The Gradle task `generateFeignClients` generates those clients separately
from the server interface. Preserve downstream wire names and compatibility.

Use relative component references between source files:

```yaml
$ref: './types.yaml#/components/schemas/BusinessUnitId'
```

## File ownership

Use the narrowest ownership that reflects the schema's meaning and lifecycle.

| File | Purpose |
| --- | --- |
| `common.yaml` | Service-wide technical components such as `ProblemDetail` and `ETag`. |
| `types.yaml` | Shared primitives, identifiers, and monetary value types. |
| `CommonStrict.yaml` | Existing shared Fines definitions, including defendant party and payment terms components. |
| Resource YAML | Paths, operations, and resource-owned request, response and projection schemas. |

Keep operation-specific objects with their resource. Move a schema into a
shared file when its semantics, required fields and lifecycle match the
existing uses. Inspect bundled and generated names before moving a component.

## Bundled and generated names

Fines normally appends the file stem to a component name, with the first
letter capitalised. If the declared name already starts or ends with that
stem, the bundler keeps it. This applies to shared files too.

| Source | Declared name | Bundled name |
| --- | --- | --- |
| `Tills.yaml` | `TillsCreateRequest` | `TillsCreateRequest` |
| `common.yaml` | `ProblemDetail` | `ProblemDetailCommon` |
| `types.yaml` | `BusinessUnitId` | `BusinessUnitIdTypes` |

The bundler rewrites supported component references and fails on duplicate
component names. Check consumers before changing a file stem, schema,
operation ID, or generator rule. Existing file names and operation IDs form
part of the generation baseline.

## Request and response ownership

When using a logical specification, derive property names and constraints
from its JSON paths and mandatory, optional and conditional columns. Scope
any legacy requirement to its documented mode. Verify media types against
the contract, including multipart uploads, binary downloads and header-only
responses. Resolve ambiguous requirements before modelling the affected fields.

Referencing a component from a response is sufficient for OpenAPI Generator to
create its Java model. A component does not need to appear in a request.

Do not expose server-generated identifiers, timestamps, snapshots, timelines,
status history, or authenticated-user data in a request merely to reuse a
response schema. For an isolated response-only property, consider `readOnly`.
Create separate request and response schemas when their shapes or validation
rules become materially different.

Operation-specific requiredness or conditional rules belong in the operation
contract or an explicitly named operation-specific schema. Keep the canonical
common object neutral enough for every API that legitimately shares it.

Use kebab-case for API-defined HTTP headers and snake_case for JSON
request/response properties. Preserve existing standard and downstream names.
Generated and handwritten Java may use the usual Java naming conventions.

For PostgreSQL-backed numeric values, trace the type through the entity,
OpenAPI, generated Java, DTO and mapper:

| PostgreSQL | OpenAPI | Java |
| --- | --- | --- |
| `smallint` | `integer` with `int16` | `Short` |
| `integer` | `integer` with `int32` | `Integer` |
| `bigint` | `integer` with `int64` | `Long` |

Verify the generated type. Preserve the external string shape of legacy
`version` values, which can carry hash-like values. Record any other
compatibility exception in the PR.

## Verification

For changes to the Fines service contract, run the applicable commands:

```bash
./gradlew bundleOpenApi openApiGenerate compileJava
./gradlew integration --tests 'fully.qualified.AffectedContractTest'
./gradlew build
```

For HMRC or File Handler spec changes, run
`./gradlew generateFeignClients compileJava` and the affected client tests.
Inspect the bundle for paths, names and resolved references, and the generated
interfaces and model types for changed signatures. Use the affected contract
tests to exercise actual routes, headers, validation, and response shape in
each supported mode. Check `/v3/api-docs` and Swagger UI when the change affects
the exposed description. The [publication workflow](../.github/workflows/publish-openapi.yaml)
publishes the runtime specification from `master`.
