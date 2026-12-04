package de.tum.cit.aet.artemis.featuremodel.extraction.domain;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Configuration injection facts of one Java source file, persisted under {@code scan/config-injections.json}. The
 * granularity is deliberately the file: the guards of a file apply to every key and prefix recorded for it, and the
 * configuration deriver attributes keys to features on that basis.
 *
 * @param file checkout-relative path of the scanned Java file.
 * @param packageName declared package of the file, empty for the default package.
 * @param conditionGuards simple names of {@code *Enabled} condition classes referenced by {@code @Conditional}
 *            annotations anywhere in the file, sorted.
 * @param profileGuards profile expressions of {@code @Profile} annotations anywhere in the file — string literal
 *            values and referenced constant names — sorted.
 * @param valueKeys configuration keys injected through {@code @Value("${...}")} placeholders, without default
 *            values, sorted.
 * @param propertyPrefixes {@code @ConfigurationProperties} prefixes declared in the file with their declaring type,
 *            sorted by prefix and declaring type.
 */
public record ExtractedConfigInjection(String file, String packageName, List<String> conditionGuards, List<String> profileGuards, List<String> valueKeys,
        List<ConfigurationPropertiesPrefix> propertyPrefixes) {

    /** Normalizes every fact collection to an immutable copy. */
    public ExtractedConfigInjection {
        conditionGuards = conditionGuards == null ? List.of() : List.copyOf(conditionGuards);
        profileGuards = profileGuards == null ? List.of() : List.copyOf(profileGuards);
        valueKeys = valueKeys == null ? List.of() : List.copyOf(valueKeys);
        propertyPrefixes = propertyPrefixes == null ? List.of() : List.copyOf(propertyPrefixes);
    }

    /**
     * One {@code @ConfigurationProperties} declaration.
     *
     * @param prefix declared configuration key prefix.
     * @param declaringType simple name of the nearest enclosing type declaration.
     * @param boundKeys keys the annotated type binds, sorted: one per scalar record component or field, with nested
     *            types declared in the same file expanded and a map key written as a {@code *} segment, for example
     *            {@code artemis.llm.endpoints.*.base-url}; empty when the annotation is not on a type declaration.
     * @param enumValues accepted values of the bound keys whose type is an enum declared in the same file, keyed by
     *            bound key and sorted: the enum constants in declaration order and in configuration form, for example
     *            {@code microsoft-foundry} for {@code MICROSOFT_FOUNDRY}.
     */
    public record ConfigurationPropertiesPrefix(String prefix, String declaringType, List<String> boundKeys, Map<String, List<String>> enumValues) {

        /** Segment of a bound key that stands for any one map key. */
        public static final String MAP_KEY_SEGMENT = "*";

        /** Normalizes the bound keys and enum values to immutable copies. */
        public ConfigurationPropertiesPrefix {
            boundKeys = boundKeys == null ? List.of() : List.copyOf(boundKeys);
            TreeMap<String, List<String>> sortedEnumValues = new TreeMap<>();
            if (enumValues != null) {
                enumValues.forEach((boundKey, values) -> sortedEnumValues.put(boundKey, List.copyOf(values)));
            }
            enumValues = Collections.unmodifiableSortedMap(sortedEnumValues);
        }

        /**
         * Returns the values Artemis accepts for a concrete key the declaration binds to an enum.
         *
         * @param key dotted configuration key.
         * @return accepted values in configuration form, or an empty list when the declaration does not bind the key
         *         to an enum.
         */
        public List<String> enumValuesOf(String key) {
            String[] segments = key.split("\\.");
            return enumValues.entrySet().stream().filter(entry -> matches(entry.getKey().split("\\."), segments)).map(Map.Entry::getValue).findFirst()
                    .orElse(List.of());
        }

        /**
         * Checks whether the declaration binds a concrete key: a bound key has the same segments, where a map-key
         * segment matches any one segment.
         *
         * @param key dotted configuration key.
         * @return true when the declaration binds the key.
         */
        public boolean binds(String key) {
            String[] segments = key.split("\\.");
            return boundKeys.stream().map(boundKey -> boundKey.split("\\.")).anyMatch(pattern -> matches(pattern, segments));
        }

        private static boolean matches(String[] pattern, String[] segments) {
            if (pattern.length != segments.length) {
                return false;
            }
            for (int index = 0; index < pattern.length; index++) {
                if (!MAP_KEY_SEGMENT.equals(pattern[index]) && !pattern[index].equals(segments[index])) {
                    return false;
                }
            }
            return true;
        }
    }
}
