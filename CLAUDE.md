# CLAUDE.md

This file provides guidance to Claude Code and other coding agents when working in this repository.

## Project Overview

`artemis-feature-model` is a standalone MVP for an interactive Artemis feature model. It turns a functional feature catalog into a constraint-aware exploration and configuration tool.

## Tech Stack

- Server: Spring Boot 4.0.x, Java 25
- Client: Angular 21, TypeScript 5.9, SCSS
- Build: Gradle wrapper, npm/Node 24
- Testing: JUnit via Spring Boot test support, Vitest for Angular tests
- Current styling baseline: Bootstrap-compatible SCSS
- Runtime model: classpath JSON resource

This MVP does not use a database, Liquibase, authentication, authorization, Helm, or the Artemis runtime.

## Current Project State

- The backend exposes `GET /api/feature-model`,
  `POST /api/feature-model/validate`, `GET /api/feature-model/guided-workflow`,
  safe read-only runtime provenance at `GET /api/feature-model/provenance`, deployment
  profile endpoints (`GET /api/deployment-profiles`,
  `GET /api/deployment-profiles/{id}`), profile-aware availability
  (`GET /api/feature-model/profile-availability`), Level 1 configuration
  artifact download (`POST /api/feature-model/artifacts/download`), and local
  runtime deployment package endpoints
  (`POST /api/feature-model/deployment-package/preview` and `/download`).
- The Explorer route is read-only and supports tree/list inspection,
  filtering, expansion controls, and feature details.
- The Configurator route is a guided workflow. It supports use-case templates,
  guided decision cards, immediate validation, detailed violation and warning
  feedback, review summaries, a first-run tutorial, and an in-configurator
  tree view.
- The regular guided workflow should use user-facing outcome, recommendation,
  availability, and things-to-know text. Keep technical capability ids and
  artifact mappings in the advanced tree view.
- Deployment Profiles are JSON files; the bundled `default-artemis-profile`
  (profile version 3.0.0) declares no `providedCapabilities` and provides the
  union of the capabilities the active model requires, so it drives
  feature/option availability without naming ids. Capability ids are derived on
  model features from their deployment inputs as `<feature>-service` and
  `<feature>-secret`. The regular Configurator does not expose a profile
  selector; capability gating is a latent safety net for maintainer local
  overrides, whose explicit `providedCapabilities` list stays authoritative.
  Keep raw capability ids and missing-capability details in advanced tree/debug
  views.
- Custom configuration starts from backend-derived `defaultSelectedFeatureIds`;
  default-on guided options should be reflected as selected in the UI.
- The in-configurator tree reflects guided selections in real time and can
  directly update the selection.
- Artifact and deployment-package generation are implemented. A valid selection
  yields a downloadable ZIP: a Spring configuration overlay
  (`application-feature-model.yml`), an `.env.example`, selected-feature and
  deployment-profile metadata, and a generation report (Phase 5 Level 1); the
  deployment package adds local-checkout and self-contained remote-image Docker
  Compose stacks, helper scripts, a package manifest, and runtime checks for
  local validation. The
  review page generates and downloads directly; there is no preview step.
  Generation is DEMO-mode only and never writes plaintext secrets — secret
  values appear solely as `${VARIABLE}` placeholders.
- The deployment package supports an export-time deployment-mode axis (D1+D2):
  `ArtifactGenerationRequest` takes an optional `deploymentMode` (stable string
  ids in `DeploymentModes`: `local-docker`, `dev-ide`, `remote-ansible`); an
  omitted mode selects local Docker without recording a deployment mode in the
  package manifest, while an explicitly chosen mode is recorded. Package
  generation is deterministic for the same active model, catalog, profile, and
  request.
  Profiles may declare `supportedDeploymentModes` (absent = all; unknown
  entries warn, never fail loading), and an unsupported or unknown mode yields
  a controlled 400. `DeploymentPackageService` composes packages per mode from
  shared artifacts; the `dev-ide` mode emits the Level 1 overlay files plus a
  deterministic IntelliJ run configuration whose `ACTIVE_PROFILES` are derived
  from technical mapping tokens when present, with the original
  programming/hyperion rule retained only as the curated-model fallback, and a
  developer README. The
  profile order mirrors the run configurations Artemis ships and is semantic
  (buildagent must precede core, or the buildagent config excludes the
  JPA/DataSource auto-configuration and startup fails); an extra
  `feature-model` profile makes Spring load the overlay directly once it is
  copied under its original name into the checkout's config directory, with
  the developer's `application-local.yml` keeping final precedence. A
  `feature-model-demo` profile loads generated demo defaults for the overlay's
  `${VARIABLE}` placeholders — the dev-ide counterpart of `env/.env.demo` —
  so a DEMO run starts without manual environment setup; real environment
  variables override the dummies. The review page offers a deployment-target picker;
  the guided workflow itself has no deployment decisions. Artifact mappings
  only reach the overlay when they target `application-feature-model.yml`.
- Hyperion and Deimos each configure their own Artemis language model: the
  overlay writes `artemis.llm.endpoints.<feature>` (base URL and secret API key
  as placeholders), `artemis.llm.presets.<feature>` (constant endpoint name and
  `responses` API, model as placeholder), and the module's preset
  assignment (`artemis.hyperion.llm-presets.default`,
  `artemis.deimos.llm-preset`). Artemis refuses to start an enabled module
  without that assignment. Local Docker and IDE packages carry these keys;
  remote packages bind the same per-feature endpoint and preset through the
  collection's `artemis_llm` and `artemis_llm_assignments` variables, with
  `artemis_hyperion_enabled` and `deimos` switching the modules on.
- The classpath model and generated snapshots now share the technical subtree
  and drive both package modes. `dev-ide`
  applies the selected CI profile family while recording its developer-managed
  database choice and generating actionable MySQL or PostgreSQL instructions.
  `local-docker` generates an extends-based Compose stack for the selected
  database and CI provider plus a self-contained stack using the
  `ghcr.io/ls1intum/artemis:sha-<commit>` image of the active model's
  `sourceCommitSha` (pulled only when missing; generation fails closed without a
  full commit). `start-demo.sh` uses the local checkout when given a path and the
  remote image without an argument. A `sha256:` digest resolved strictly from
  active snapshot metadata or the classpath runtime properties pins a different
  image; the configured value `latest` pins none. The local checkout path runs
  the image its own Compose file selects (usually the newest `latest`), which the
  package README spells out. Packages carry no separate source-commit field; the
  image tag names the model commit, and the static
  config validation report names the commit the overlay keys were verified
  against. Both stacks retain selection-consistency runtime checks.
  Its integrated-code-lifecycle stack points LocalVC at the containerized
  Artemis server and supplies the host Docker socket group through a
  platform-aware `FM_DOCKER_GID`.
  Jenkins configuration keys are mapping-driven and secret-safe. Its local
  Docker package also points LocalVC at the containerized Artemis server and
  declares the build-agent Git credentials that the production image does not
  supply through `application-localvc.yml`. A local-docker Jenkins package
  deliberately has no Jenkins service yet, so it carries a prominent warning
  and a failing `jenkins-stack-available` check. The classpath defaults are
  MySQL, integrated code lifecycle, and LocalVC.
- The `remote-ansible` mode generates an admin-consumable Ansible deployment
  package: a self-contained mini values repository (pinned collection
  `requirements.yml`, minimal `ansible.cfg` with `hash_behaviour = merge`,
  playbook, inventory membership wiring and group values, preflight script)
  plus remote metadata (`remote-readiness.json`, `env-references.json`).
  Values come from the curated Ansible binding catalog
  (`src/main/resources/deployment-bindings/artemis-ansible-binding-catalog.yml`, catalog v6),
  a YAML catalog using literal content blocks, stripped `#:` annotations,
  and derived group filenames and environment references. It is an
  application resource in both source modes, versioned by its collection
  pin (a commit of the `JTNing/artemis-ansible-collection` fork branch
  `feature-model/module-toggles`, pinned at
  `65509d267ff719494d4760001a891298924bddc1`) — never part of a model snapshot. Every
  selectable feature must be classified `bound`/`no-op`/`unsupported`;
  unclassified or inexpressible selections (MySQL or Jenkins) fail closed with a
  controlled 400 naming the catalog identity or missing variable. This collection
  pin supports PostgreSQL only: upstream removed MySQL deployment support and
  hardcodes PostgreSQL JDBC and compose selection. The classpath default remains
  MySQL+ICL; users must switch to PostgreSQL in the advanced tree before remote
  export. Local Docker and IDE MySQL support are unchanged. The existing
  `artemis_rate_limit` values now bind correctly on the collection's Docker path
  through the upstream environment-name fixes. Module
  reduction is expressible: the seven module features are deselection-gated
  bound bindings (`gating: deselected`) that emit one
  `artemistests_without_<key>` group per switched-off module through the
  pinned fork's `artemis_modules` off-switches. The atlas integration is
  deselection-gated for the same reason: its image-shipped default is enabled,
  so deselection emits an explicit `atlas.enabled: false` group
  (`artemistests_without_atlas`) while selection emits nothing. The package
  deploys the Artemis image of the active model's `sourceCommitSha` (the
  validation pin in classpath mode): the planner replaces the catalog's
  `@ARTEMIS_IMAGE_TAG@` token in `artemis_version` with `sha-<commit>`, the
  per-commit tag Artemis CI pushes, records it as `artemisRuntime.imageTag` in
  the manifest, and fails closed with a controlled 400 when the model names no
  full commit; Compose files still follow the `develop` branch head, because
  the collection checks out branch names only. The golden fixture keeps the
  token and its test derives the tag from the loaded model. The package
  bakes no environment value at all: every identity and secret value is
  emitted as a `lookup('ansible.builtin.env', '<NAME>')` expression over the
  user-provisioned environment-variable names (8 identity plus 15
  secret-class names; a mapping-conformance test pins the catalog's name set
  to them verbatim), the target-group section of `inventory/hosts` stays
  empty (the connection line is execution-environment-owned), and the
  shipped `preflight.sh` fails closed on any unset or empty referenced
  variable before the syntax check. The `remoteEnvironment` request
  component reduces to an optional `targetName` naming the inventory target
  group; supplying the component on a non-remote mode is a controlled 400.
  The catalog's `environment` section describes every referenced variable for
  administrators, and loading fails unless it describes exactly the referenced
  names; each `env-references.json` entry carries its `kind` and
  `description`, and the package README lists the package's variables in a
  table that says whether each is a GitHub Environment secret or variable.
  Fixtures split into two classes: structural files stay identical to a
  hand-written reference inventory that was deployed successfully,
  value-bearing files are package-own expectations (see the fixture
  `PROVENANCE.md`). The review page offers "Remote server
  (Ansible)" as a third deployment target sending
  `deploymentMode: "remote-ansible"` plus the target name of its **Target
  name** field.
- Deployment repository publishing commits the generated remote-ansible
  package to a Git deployment repository chosen on the review page:
  `POST /api/feature-model/deployment-package/publish` takes
  `{ request, repositoryUrl }`, generates through the exact same service path
  as the download (byte parity is test-guarded), and pushes
  `deployments/<target>/package/**` wholesale to the configured branch via
  JGit — fresh shallow single-branch clone, no commit when the tree is
  unchanged, never a force push, up to three retries from a fresh clone when
  the remote advances concurrently. A blank `repositoryUrl` falls back to the
  configured `repository-url`. Every effective URL, including the default,
  must pass `DeploymentRepositoryUrlPolicy`: trimmed, no whitespace, `?`, `#`,
  `..` segment, or HTTP(S) user information, and a prefix from
  `allowed-repository-url-prefixes` (default: all of GitHub over HTTPS and
  SSH; `file://` only when an operator adds it). The cloned branch must hold a
  root `deployment-repository.json` marker whose `packageContract` equals the
  major of `REMOTE_ANSIBLE_PACKAGE_VERSION`; otherwise nothing is pushed. The
  target name must match `^[a-z0-9][a-z0-9-]{0,62}$`, because it is both the
  package directory and the GitHub Environment name; the download keeps its
  looser check. `GET /api/feature-model/deployment-package/publish-target`
  reports `configured` (enabled and at least one usable transport),
  `defaultRepositoryUrl`, the branch, and the directory root. Configuration
  lives under `artemis.feature-model.deployment-repository`; the committed
  `application.yml` enables publishing with the project's deployment
  repository as the default URL. HTTPS uses the token from
  `FM_DEPLOYMENT_REPO_TOKEN`; SSH URLs use a repository deploy key and strict
  host-key checking through the files named by
  `FM_DEPLOYMENT_REPO_SSH_KEY_PATH` and
  `FM_DEPLOYMENT_REPO_KNOWN_HOSTS_PATH`; the credential of the effective URL's
  transport is checked per publish. JGit's Apache MINA transport is
  configured per publish attempt and Bouncy Castle supplies Ed25519 support.
  Credentials are never logged or serialized, and a declared
  `expected-visibility` is verified against the GitHub API once per
  repository URL and process lifetime. Controlled errors use the `PUBLISH_*`
  code family. The review page's remote target shows a target name field
  (always) and a deployment repository field (when publishing is
  configured), both kept in `localStorage`, a "Deploy to <target>"
  publish-and-download action, and the destination including the GitHub
  Environment; repository publish failures still fall back to downloading.
  Unsupported remote selections return structured
  `featureId` and `reason` fields alongside the stable error code and message.
  The review page shows one actionable error card with a readable feature name,
  an Advanced tree shortcut, and a collapsed technical explanation; it does not
  retry downloading a package that publishing already refused as unsupported.
  Administrators create deployment repositories from the public template
  `ls1intum/artemis-feature-model-deployment-template`, whose workflow deploys
  each target in the GitHub Environment of the same name, reads the variable
  list from `env-references.json`, passes package secrets by name (GitHub
  holds workflows that read the whole secrets context), and lists missing
  values with their descriptions before connecting to the VM. A new catalog
  secret name therefore needs a template update, and a change to the package
  paths or fields the workflow reads needs a joint bump of the package major
  version and the template's `packageContract`.
- The generated overlay is statically validated against a curated Artemis config
  key catalog (`src/main/resources/feature-model/artemis-config-key-catalog.json`):
  unknown keys, value-type mismatches, and values outside an enum key's
  accepted values are reported without booting Artemis.
  The verdict ships as `metadata/static-config-validation.json`, a
  `static-config-keys` runtime check, and a `validate-package.sh` gate, and runs
  as a branch-scoped CI workflow. A drift-guard test fails when a model mapping
  path is missing from the catalog, so the catalog must be refreshed when
  Artemis config keys change.
- Extraction runs as four composable commands plus one aggregate:
  `extractFeatureCandidates` (the only one that reads Artemis sources),
  `assembleFeatureModel`, `prepareGuidedWorkflow`, `packageFeatureModelSnapshot`,
  and `buildFeatureModelSnapshot`; `featureModelManifestPreflight` prints the
  derived source revision and manifest digest, and `extractFeatureModel` is a
  deprecated alias of the aggregate. Every command resolves the Artemis
  checkout, requires a clean git work tree, derives the run identity from
  checkout HEAD, and optionally verifies it against `-PexpectedArtemisSha`
  (the CI validation pin or a dispatch input). Each command owns one directory
  of
  `build/feature-extraction/<derived-revision>/{scan,model,workflow,report,snapshot}`
  and consumes upstream artifacts only through digest-verified envelopes, so a
  stale or foreign intermediate artifact is rejected instead of composed. The
  model envelope covers both the generated feature model and generated config-key
  catalog; packaging never reads either as an unverified side file.
  Configuration enters through `FeatureExtractionInputs`. Each command reads
  the manifest once — through the two-mode `featureManifestSource` strategy
  (`repository` committed default; `checkout` reads
  `supportingFiles/feature-model/artemis-feature-manifest.yml` inside the
  checkout, and repository mode fails on a diverging co-located copy) — and
  binds its parsed content, byte digest, derived revision, and revision-scoped
  layout in `ExtractionRunContext`; the local checkout resolves from
  `-PartemisPath` (or user-level `gradle.properties`), then `ARTEMIS_PATH`,
  and no developer path is committed. Override the relocatable repository-mode
  manifest input with `-PfeatureManifestPath=<manifest.yml>`. Outputs are
  deterministic apart from scan-metadata timestamps; the drift report replaces
  the discovery step of the manual weekly consistency audit.
- The scope manifest is schema version 5 and carries modeling judgments only:
  a `features` entry keyed by the Artemis module id declares the membership,
  placement, and prose of a functional feature (its anchor is implied as
  `module:<id>`), `technical` entries declare the maintainer-only members with
  their `infra:` or `profile:` anchor and an optional `profiles` token list,
  `notModeled` entries record the deliberate feature-shaped exclusions, and
  `conceptualNodes`, `constraints`, and `ignoredRelations` shape the hierarchy.
  Every entry is a block mapping separated from the next by a blank line, and
  each section opens with a comment on its role.
  Everything else is derived at run time: the `artemis` root when no root node
  is declared, the pairwise `excludes` constraints of every `alternative` group
  (`<a>-excludes-<b>`; a declared duplicate warns
  `MANIFEST_CONSTRAINT_REDUNDANT` and is dropped), the compose mapping of an
  infrastructure anchor from its base compose file, the `SPRING_PROFILES_ACTIVE`
  mapping from the profile name or `profiles` list, the environment mappings of
  functional and profile members from guarded configuration injection sites,
  `@ConfigurationProperties` prefixes, and enabled-key namespaces (functional
  members through their condition class, technical members through their
  `@Profile` constant), and the required capabilities from the emitted
  deployment inputs. `configuration` entries on either entry kind confirm, add,
  or reject keys and take precedence over derivation, and an entry with a
  `value` emits that constant instead of a deployment input; the outcome is persisted
  as `model/config-derivation.json`. The retired sections and fields
  (`include`, `exclude`, `provisional`, `renames`, `anchor` and
  `artifactMappings` on entries, `requiresCapabilities`, `providesCapabilities`,
  `kind`/`category` on technical entries, `artemisCommitSha`,
  `artemisImageDigest`) are rejected with migration messages; the source
  revision is derived from the verified checkout HEAD and the runtime image
  reference lives in `delivery/artemis-runtime-image.json`. The scan verifies
  before reading any file that the checkout is a clean git work tree and matches
  the expected revision when one is supplied. Curation is fail-closed and
  tiered: a module candidate Artemis itself enumerates or displays as a feature
  blocks the run when no manifest entry decides about it
  (`UNDECLARED_CANDIDATE`), other undecided candidates are listed as
  `UNMODELED_ANCHOR` information; a relation between included features without
  a declared or derived constraint or an `ignoredRelations` entry, an orphan or
  ambiguous anchor, a colliding decision, an underivable technical mapping, or a
  failed extractor blocks the run, which writes diagnostics and exits non-zero
  without assembling a model. Exclusion reasons are optional: an omitted reason
  is normalized to `unspecified` and reported as a non-blocking warning. Missing
  rationale on an excluded runtime toggle also warns, while an included runtime
  toggle without rationale remains a blocking curation conflict.
- The extraction run additionally assembles a complete generated feature model
  from the manifest's member entries and conceptual nodes — including the
  first technical subtree (`database` mysql/postgresql and `ci-provider`
  integrated-code-lifecycle/jenkins as maintainer-only xor groups plus the
  mandatory `localvc` baseline, enforced through `alternative` group relations
  and their derived `excludes` constraints) — regenerates the Artemis config-key catalog
  from the scanned YAML defaults and the configuration bindings of the Artemis
  sources (`@Value` placeholders, including same-file string constants, and the
  keys `@ConfigurationProperties` types bind, with a map key as a `*` segment,
  and the constants of a same-file enum as a key's accepted values, which a
  manifest constant must name),
  so keys Artemis ships without a default, such as `artemis.llm`, stay
  provable; validates model and bundled workflow through
  the shared loader/integrity/diagnostics code paths, and independently compares
  the emitted model with the resolved manifest contract, including membership,
  names/descriptions, kind/category/defaults, hierarchy and group semantics,
  required capabilities, artifact mappings, constraints, and relation ordering.
  Any mismatch is a blocking conformance finding in JSON and HTML. It also
  emits a complete deterministic `snapshot/` folder. The manifest-driven generated
  model is canonical for delivery and is independent of the curated classpath
  development fixture. Runtime selects the complete classpath or snapshot bundle
  explicitly, and `StaticConfigValidationService` always consumes the catalog from
  that same validated bundle.
- Enabled configuration keys are not standalone feature candidates and therefore
  need no manifest membership entries. Their constants, YAML defaults, and usage
  remain evidence on the owning module candidate and inputs to artifact mappings
  and the generated config-key catalog; new enabled-property anchors still surface
  through their module candidates and remain fail-closed.
- The authored `guided-workflow.json` is lean: decision structure and teacher
  prose only. Model-owned wiring — option `requiresCapabilities` and
  `artifactImpacts`, the workflow's feature model pin, and review group
  members (now referenced by `groupNodeId`) — is derived at serve time by
  `GuidedWorkflowAssembler`, so the served DTO shape is unchanged and
  capabilities are single-source on model features.
  `GuidedWorkflowDiagnosticsService` surfaces coverage, capability-validity,
  template-consistency, and stub-prose findings as logged warnings in the app
  and as `guided-workflow-validation.json` (with an automation `status`) in
  the extraction output; hard reference errors still fail hard.
  `./gradlew syncGuidedWorkflowScaffold` is a deliberate maintainer task that
  stubs newly included features with TODO prose, flags orphans without
  deleting, and leaves an already-covered workflow byte-identical; the
  `featureModelManifestPreflight` task prints the manifest digest with the
  feature, technical, notModeled, and derived-constraint counts.
- Successful and controlled failed extraction runs write a dependency-free
  `report/index.html` plus raw conformance, extraction, workflow, and release-delta
  JSON. Successful runs publish seven checksummed snapshot files: model, workflow,
  generated config-key catalog, generation report, deterministic provenance,
  metadata, and `checksums.txt`. `./gradlew validateFeatureModelSnapshot
  -PsnapshotPath=<snapshot>` validates the complete snapshot read-only; generation
  invokes the same validator before exposing a snapshot. Metadata validation is
  fail-closed for generated lifecycle status, extractor identity, and immutable
  image identity as well as payload names and cross-artifact provenance.
- GitHub delivery reuses one read-only validation workflow for pull requests,
  development-branch pushes, and publication. PR CI checks out Artemis at the
  committed `delivery/artemis-validation-pin` and validates deterministically;
  publication runs supply an explicitly resolved immutable SHA. Publication
  (`publish-snapshot-image.yml`, `image-publish` Environment) tags the
  content-addressed snapshot id, short-circuits on an already-published
  identity, attests build provenance, and records the registry digest.
  Promotion (`promote-image.yml`, `image-promote` Environment) retags a
  published digest as `verified` without rebuilding and appends to the
  `delivery/verified-images.json` ledger via an automated PR; rollback is
  promotion of a prior ledger entry. The scheduled poller
  (`poll-artemis-delivery.yml`) resolves the Artemis tracking ref, requires
  the `ghcr.io/ls1intum/artemis:sha-<commit>` image of that commit (a
  scheduled run without it short-circuits, an explicit SHA without it fails),
  publishes, and opens the delivery auto-PR (fixture refresh, validation-pin
  bump, coverage summary). No workflow publishes `latest` or deploys the image;
  deployment remains deferred. The cutover to the Artemis-hosted manifest is
  documented in the Maintainer Guide
  (`documentation/docs/maintainer/tasks/manifest-cutover.mdx`) and not
  executed.
- Runtime source mode is explicit under `artemis.feature-model.source-mode`.
  Local development defaults to `classpath`, which loads and validates the
  hand-maintained model, workflow, and config-key catalog as one bundle and
  rejects an active snapshot id. Production-like execution uses `snapshot`,
  requires `data-root` plus `active-snapshot-id`, validates the complete v2
  snapshot during startup, and never falls back to classpath artifacts. The
  legacy `/api/feature-model/snapshots/**` administration resource is absent by
  default and can only be enabled explicitly in classpath mode. A controlled
  Docker named-context task stages one revalidated snapshot; the production
  image embeds it read-only, selects snapshot mode explicitly, runs as uid
  10001 without a model volume, and records snapshot/source OCI labels.

## Build and Development Commands

Run commands from the repository root:

```bash
./gradlew test                    # server tests
./gradlew bootRun                 # server on http://localhost:8090

npm install                       # install client dependencies
npm run start                     # Angular dev server on http://localhost:9090
npm run build                     # Angular build into build/webapp
npm run test                      # Angular unit tests with Vitest
```

The Angular dev server proxies `/api/**` to `http://localhost:8090`. The local ports deliberately avoid the Artemis dev defaults (8080/9000) so both applications can run side by side.

## Documentation

The documentation site lives in `documentation/`: a self-contained Docusaurus
project with its own `package.json`, published to GitHub Pages at
`https://ls1intum.github.io/artemis-feature-model/` when `documentation/**`
changes on `develop`. It has two guides: the Developer Guide
(`documentation/docs/developer/`) for code changes and the Maintainer Guide
(`documentation/docs/maintainer/`) for extraction, delivery, and maintenance
tasks. A page appears only when `sidebar-developer.ts` or
`sidebar-maintainer.ts` lists it.

Run the site commands in `documentation/`:

```bash
npm ci                            # install site dependencies
npm run start                     # preview on http://localhost:3000/artemis-feature-model/
npm run typecheck                 # type check
npm run build                     # static build; fails on broken links and anchors
```

Docs as code: a change that alters behavior a page describes updates that page
in the same pull request. Follow
[Writing Documentation](documentation/docs/developer/guidelines/documentation.mdx)
for page rules.

## Project Structure

```text
build.gradle
settings.gradle
gradle.properties
gradlew
gradlew.bat
package.json
package-lock.json
angular.json
tsconfig.json
tsconfig.app.json
tsconfig.spec.json
proxy.conf.json
src/main/java/de/tum/cit/aet/artemis/featuremodel/
src/main/resources/
src/main/webapp/
src/test/java/de/tum/cit/aet/artemis/featuremodel/
documentation/
```

Server package areas:

- `catalog` owns the feature model catalog, source model records, storage boundary, JSON-backed store, and model metadata.
- `validation` owns model and selection validation.
- `visualization` owns derived tree/read-model structures.
- `selection` owns user selection concepts and future selection sessions.
- `snapshot` owns the legacy, explicit-development-only local snapshot listing,
  import, and export surface.
- `deployment` owns deployment profiles, profile loading, and capability resolution.
- `export` owns Level 1 configuration artifact generation, the Level 2 local
  runtime deployment package, and static overlay validation against the Artemis
  config key catalog.
- `extraction` owns the manifest-driven staged pipeline. `extraction.source`
  owns upstream source conventions, verified location, and shared parse/scan
  results; `extraction.domain` owns persisted scan, envelope, and
  snapshot-bundle contracts; `extraction.pipeline` owns shared stage
  infrastructure — run context, verified input loading, manifest loading and
  preflight, the digest-verified artifact store, and controlled-failure
  reporting; `extraction.scan` owns the source scanners and candidate assembly
  behind the scan stage; `extraction.model` owns curation, conformance, and
  model/catalog generation behind the model stage; `extraction.workflow` owns
  extraction-time workflow validation and scaffold authoring;
  `extraction.report` owns report assembly and HTML rendering and depends only
  on `extraction.domain`; `extraction.snapshot` owns snapshot publication,
  validation, and Docker context staging behind the package stage;
  `extraction.artifact` owns deterministic JSON bytes, SHA-256 calculation,
  and artifact-directory lifecycle operations.
- `shared` is only for truly shared exceptions, constants, and small utilities.

Client areas:

- `src/main/webapp/app/app.*` contains the application shell and routes.
- `src/main/webapp/app/feature-model/core` is for shared feature-model interfaces and pure helpers.
- `src/main/webapp/app/feature-model/api` is for Angular API services.
- `src/main/webapp/app/feature-model/explorer` is for the read-only explorer route.
- `src/main/webapp/app/feature-model/configurator` is for the interactive configurator route.
  - `guided/` contains the guided workflow UI.
  - `guided/tutorial/` contains the tutorial panel UI.
  - `tree/` contains the in-configurator tree view.
  - `shared/` contains configurator-local types and selection helpers.
- `src/main/webapp/app/feature-model/validation` is for validation status and violation UI.

## Source Model Rules

- Runtime resource: `src/main/resources/feature-model/functional-feature-model.json`

Do not duplicate the feature model in client code. The server loads the runtime classpath copy and exposes it through APIs.

## Behavioral Guidelines

**Tradeoff:** These guidelines bias toward caution over speed. For trivial tasks, use judgment.

### 1. Think Before Coding

**Don't assume. Don't hide confusion. Surface tradeoffs.**

Before implementing:
- State your assumptions explicitly. If uncertain, ask.
- If multiple interpretations exist, present them - don't pick silently.
- If a simpler approach exists, say so. Push back when warranted.
- If something is unclear, stop. Name what's confusing. Ask.

### 2. Simplicity First

**Minimum code that solves the problem. Nothing speculative.**

- No features beyond what was asked.
- No abstractions for single-use code.
- No "flexibility" or "configurability" that wasn't requested.
- No error handling for impossible scenarios.
- If you write 200 lines and it could be 50, rewrite it.

Ask yourself: "Would a senior engineer say this is overcomplicated?" If yes, simplify.

### 3. Surgical Changes

**Touch only what you must. Clean up only your own mess.**

When editing existing code:
- Don't "improve" adjacent code, comments, or formatting.
- Don't refactor things that aren't broken.
- Match existing style, even if you'd do it differently.
- If you notice unrelated dead code, mention it - don't delete it.

When your changes create orphans:
- Remove imports/variables/functions that YOUR changes made unused.
- Don't remove pre-existing dead code unless asked.

The test: Every changed line should trace directly to the user's request.

### 4. Goal-Driven Execution

**Define success criteria. Loop until verified.**

Transform tasks into verifiable goals:
- "Add validation" → "Write tests for invalid inputs, then make them pass"
- "Fix the bug" → "Write a test that reproduces it, then make it pass"
- "Refactor X" → "Ensure tests pass before and after"

For multi-step tasks, state a brief plan:
```
1. [Step] → verify: [check]
2. [Step] → verify: [check]
3. [Step] → verify: [check]
```

## Guidelines and Conventions

Detailed project guidelines are maintained in the Developer Guide of the
documentation site, under `documentation/docs/developer/guidelines/`. Treat those
files as the source of truth and avoid duplicating their contents here.

- [Java Conventions](documentation/docs/developer/guidelines/java.mdx)
- [TypeScript and Angular Conventions](documentation/docs/developer/guidelines/typescript-angular.mdx)
- [Client Styling and Theming](documentation/docs/developer/guidelines/client-styling-theming.mdx)
- [API and Server Design Conventions](documentation/docs/developer/guidelines/server-design.mdx)
- [Testing Guidelines](documentation/docs/developer/guidelines/testing.mdx)
- [Writing Documentation](documentation/docs/developer/guidelines/documentation.mdx)

When a change touches one of these areas, read the corresponding guideline
before editing code. Update the guideline page itself when a convention
changes; keep `CLAUDE.md` as the project overview and navigation entry point.

### Version Control

- Use `feature/...` branches for implementation phases.
- Keep commits small and reviewable.
- Use concise imperative commit messages, scoped where useful.
- Commit Gradle wrapper files and npm lock files.
- Do not hand-edit `package-lock.json` unless resolving a targeted lockfile issue.
- Do not commit generated build outputs, `node_modules`, `.angular`, or local IDE files.
- Do not revert user changes unless the user explicitly asks.

Recommended commit message examples:

```text
chore: add server feature model store
test: cover mandatory feature validation
docs: add phase 3 server api plan
```
