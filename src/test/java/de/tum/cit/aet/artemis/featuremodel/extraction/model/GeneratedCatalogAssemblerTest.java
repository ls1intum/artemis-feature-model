package de.tum.cit.aet.artemis.featuremodel.extraction.model;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import de.tum.cit.aet.artemis.featuremodel.catalog.domain.ArtifactMapping;
import de.tum.cit.aet.artemis.featuremodel.catalog.domain.FeatureModel;
import de.tum.cit.aet.artemis.featuremodel.catalog.domain.FeatureNode;
import de.tum.cit.aet.artemis.featuremodel.catalog.domain.ModelMetadata;
import de.tum.cit.aet.artemis.featuremodel.export.domain.ArtemisConfigKeyCatalog;
import de.tum.cit.aet.artemis.featuremodel.extraction.domain.ExtractedConfigInjection;
import de.tum.cit.aet.artemis.featuremodel.extraction.domain.ExtractedConfigInjection.ConfigurationPropertiesPrefix;
import de.tum.cit.aet.artemis.featuremodel.extraction.domain.ExtractedConfigurationDefault;
import de.tum.cit.aet.artemis.featuremodel.extraction.domain.ExtractedConfigurationDefaults;
import de.tum.cit.aet.artemis.featuremodel.extraction.domain.ReportItem;
import tools.jackson.databind.ObjectMapper;

/** Covers catalog regeneration from overlay mappings, value type derivation, and the compatibility proof of each key. */
class GeneratedCatalogAssemblerTest {

    private final GeneratedCatalogAssembler assembler = new GeneratedCatalogAssembler();

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void regeneratesCatalogFromOverlayMappingsWithDerivedTypes() {
        GeneratedCatalogAssembler.Result result = assembler.assemble(generatedModel(), yamlScan(), List.of(), "0123456789abcdef");

        assertThat(result.catalog().verifiedAgainstArtemisCommit()).isEqualTo("0123456789abcdef");
        assertThat(result.catalog().keys()).extracting(ArtemisConfigKeyCatalog.CatalogKey::key).containsExactly("artemis.alpha.enabled", "artemis.alpha.secret",
                "artemis.alpha.url");
        assertThat(result.catalog().keys()).extracting(ArtemisConfigKeyCatalog.CatalogKey::type).containsExactly("boolean", "string", "url");
        // The non-overlay .env mapping never enters the catalog; the unobserved secret key is reported as info.
        assertThat(result.items()).singleElement().satisfies(item -> {
            assertThat(item.code()).isEqualTo(ReportItem.CODE_CONFIG_KEY_CATALOG_DRIFT);
            assertThat(item.severity()).isEqualTo(ReportItem.SEVERITY_ERROR);
            assertThat(item.subject()).isEqualTo("artemis.alpha.secret");
        });
    }

    @Test
    void acceptsKeysBoundInTheArtemisSourcesWithoutYamlDefaults() {
        List<ArtifactMapping> mappings = List.of(
                new ArtifactMapping("application-feature-model.yml", "artemis.llm.endpoints.alpha.base-url", "environment", null, null, null),
                new ArtifactMapping("application-feature-model.yml", "artemis.alpha.llm-preset", "selection", objectMapper.valueToTree("alpha"), null, null),
                new ArtifactMapping("application-feature-model.yml", "artemis.llm.endpoints.alpha.unknown", "environment", null, null, null));
        FeatureNode alpha = new FeatureNode("alpha", "Alpha", "module", true, null, "enabled", null, null, null, null, null, mappings, null);
        FeatureModel model = new FeatureModel(new ModelMetadata("generated", "Generated", "0.0.1"), List.of(alpha), List.of(), List.of());
        List<ExtractedConfigInjection> injections = List.of(
                new ExtractedConfigInjection("LlmProperties.java", "core", List.of(), List.of(), List.of(),
                        List.of(new ConfigurationPropertiesPrefix("artemis.llm", "LlmProperties", List.of("artemis.llm.endpoints.*.base-url"), Map.of()))),
                new ExtractedConfigInjection("AlphaLlmConfiguration.java", "alpha", List.of("AlphaEnabled"), List.of(), List.of("artemis.alpha.llm-preset"), List.of()));

        GeneratedCatalogAssembler.Result result = assembler.assemble(model, new ExtractedConfigurationDefaults(Map.of(), List.of()), injections, "0123456789abcdef");

        assertThat(result.catalog().keys()).extracting(ArtemisConfigKeyCatalog.CatalogKey::key).containsExactly("artemis.alpha.llm-preset",
                "artemis.llm.endpoints.alpha.base-url", "artemis.llm.endpoints.alpha.unknown");
        assertThat(result.catalog().keys()).extracting(ArtemisConfigKeyCatalog.CatalogKey::type).containsExactly("string", "url", "string");
        assertThat(result.items()).as("a map-key segment matches one concrete segment, an unbound key stays drift").singleElement()
                .satisfies(item -> {
                    assertThat(item.code()).isEqualTo(ReportItem.CODE_CONFIG_KEY_CATALOG_DRIFT);
                    assertThat(item.subject()).isEqualTo("artemis.llm.endpoints.alpha.unknown");
                });
    }

    @Test
    void carriesEnumValuesAndRejectsAConstantNoneOfThemNames() {
        List<ArtifactMapping> mappings = List.of(
                new ArtifactMapping("application-feature-model.yml", "artemis.llm.presets.alpha.api", "selection", objectMapper.valueToTree("RESPONSES"), null,
                        null),
                new ArtifactMapping("application-feature-model.yml", "artemis.llm.presets.beta.api", "selection", objectMapper.valueToTree("chat-completions"),
                        null, null));
        FeatureNode alpha = new FeatureNode("alpha", "Alpha", "module", true, null, "enabled", null, null, null, null, null, mappings, null);
        FeatureModel model = new FeatureModel(new ModelMetadata("generated", "Generated", "0.0.1"), List.of(alpha), List.of(), List.of());
        List<ExtractedConfigInjection> injections = List.of(new ExtractedConfigInjection("LlmProperties.java", "core", List.of(), List.of(), List.of(),
                List.of(new ConfigurationPropertiesPrefix("artemis.llm", "LlmProperties", List.of("artemis.llm.presets.*.api"),
                        Map.of("artemis.llm.presets.*.api", List.of("responses", "embeddings"))))));

        GeneratedCatalogAssembler.Result result = assembler.assemble(model, new ExtractedConfigurationDefaults(Map.of(), List.of()), injections, "0123456789abcdef");

        assertThat(result.catalog().keys()).extracting(ArtemisConfigKeyCatalog.CatalogKey::values).containsOnly(List.of("responses", "embeddings"));
        assertThat(result.items()).as("Spring binds an enum ignoring case and separators; a removed constant is drift").singleElement().satisfies(item -> {
            assertThat(item.code()).isEqualTo(ReportItem.CODE_CONFIG_KEY_CATALOG_DRIFT);
            assertThat(item.severity()).isEqualTo(ReportItem.SEVERITY_ERROR);
            assertThat(item.subject()).isEqualTo("artemis.llm.presets.beta.api");
            assertThat(item.message()).contains("'chat-completions'", "responses, embeddings");
        });
    }

    private FeatureModel generatedModel() {
        List<ArtifactMapping> mappings = List.of(
                new ArtifactMapping("application-feature-model.yml", "artemis.alpha.enabled", "selection", objectMapper.valueToTree(Boolean.TRUE),
                        objectMapper.valueToTree(Boolean.FALSE), null),
                new ArtifactMapping("application-feature-model.yml", "artemis.alpha.url", "environment", null, null, null),
                new ArtifactMapping("application-feature-model.yml", "artemis.alpha.secret", "environment", null, null, true),
                new ArtifactMapping(".env", "SPRING_PROFILES_ACTIVE", "selection", objectMapper.valueToTree("alpha"), null, null));
        FeatureNode alpha = new FeatureNode("alpha", "Alpha", "module", true, null, "enabled", null, null, null, null, null, mappings, null);
        return new FeatureModel(new ModelMetadata("generated", "Generated", "0.0.1"), List.of(alpha), List.of(), List.of());
    }

    private ExtractedConfigurationDefaults yamlScan() {
        return new ExtractedConfigurationDefaults(Map.of(
                "artemis.alpha.enabled", List.of(new ExtractedConfigurationDefault("src/main/resources/config/application-core.yml", 2, Boolean.TRUE)),
                "artemis.alpha.url", List.of(new ExtractedConfigurationDefault("src/main/resources/config/application-core.yml", 3, "http://localhost:5100"))),
                List.of());
    }
}
