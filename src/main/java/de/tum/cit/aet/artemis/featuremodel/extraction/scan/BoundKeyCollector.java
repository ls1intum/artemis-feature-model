package de.tum.cit.aet.artemis.featuremodel.extraction.scan;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;

import com.github.javaparser.ast.CompilationUnit;
import com.github.javaparser.ast.NodeList;
import com.github.javaparser.ast.body.ClassOrInterfaceDeclaration;
import com.github.javaparser.ast.body.EnumDeclaration;
import com.github.javaparser.ast.body.FieldDeclaration;
import com.github.javaparser.ast.body.Parameter;
import com.github.javaparser.ast.body.RecordDeclaration;
import com.github.javaparser.ast.body.TypeDeclaration;
import com.github.javaparser.ast.body.VariableDeclarator;
import com.github.javaparser.ast.expr.AnnotationExpr;
import com.github.javaparser.ast.expr.SingleMemberAnnotationExpr;
import com.github.javaparser.ast.expr.StringLiteralExpr;
import com.github.javaparser.ast.type.ArrayType;
import com.github.javaparser.ast.type.ClassOrInterfaceType;
import com.github.javaparser.ast.type.PrimitiveType;
import com.github.javaparser.ast.type.Type;

import de.tum.cit.aet.artemis.featuremodel.extraction.domain.ExtractedConfigInjection.ConfigurationPropertiesPrefix;

/**
 * Lists the configuration keys a {@code @ConfigurationProperties} type binds, following Spring Boot's binding rules
 * as far as one source file shows them: every record component or instance field is a property named in dashed form
 * or by its {@code @Name} annotation, a map adds a {@code *} segment for its key, and a nested record or class
 * declared in the same file is expanded. A property whose type the file does not resolve is left out, so the list
 * only ever names keys the source proves.
 */
final class BoundKeyCollector {

    /** Simple names of value types Spring Boot binds from a single configuration value. */
    private static final Set<String> SCALAR_TYPES = Set.of("String", "CharSequence", "Boolean", "Character", "Byte", "Short", "Integer", "Long", "Float", "Double",
            "BigDecimal", "BigInteger", "Duration", "Period", "DataSize", "Instant", "LocalDate", "LocalTime", "LocalDateTime", "ZoneId", "URI", "URL", "Path", "File",
            "Resource", "Pattern", "Locale", "Charset", "UUID", "InetAddress");

    private static final Set<String> MAP_TYPES = Set.of("Map", "HashMap", "LinkedHashMap", "TreeMap", "SortedMap", "NavigableMap");

    private static final Set<String> COLLECTION_TYPES = Set.of("List", "ArrayList", "Set", "HashSet", "LinkedHashSet", "TreeSet", "SortedSet", "Collection");

    /** Spring Boot annotation that overrides the property name of a component or field. */
    private static final String NAME_ANNOTATION = "Name";

    private BoundKeyCollector() {
    }

    /**
     * Lists the keys bound by one annotated type.
     *
     * @param type type declaration carrying {@code @ConfigurationProperties}.
     * @param prefix declared prefix.
     * @param unit compilation unit declaring the type, used to resolve nested types.
     * @return bound keys, sorted.
     */
    static List<String> boundKeys(TypeDeclaration<?> type, String prefix, CompilationUnit unit) {
        TreeSet<String> keys = new TreeSet<>();
        collectTypeKeys(type, prefix, unit, keys, new HashSet<>());
        return List.copyOf(keys);
    }

    /**
     * Collects the keys of every property of a record or class, guarding against recursive types.
     *
     * @param type record or class declaration.
     * @param path key path of the type.
     * @param unit declaring compilation unit.
     * @param keys key sink.
     * @param expanding names of the types currently being expanded.
     */
    private static void collectTypeKeys(TypeDeclaration<?> type, String path, CompilationUnit unit, Set<String> keys, Set<String> expanding) {
        if (!expanding.add(type.getNameAsString())) {
            return;
        }
        for (Property property : propertiesOf(type)) {
            collectPropertyKeys(property.type(), path + "." + property.name(), unit, keys, expanding);
        }
        expanding.remove(type.getNameAsString());
    }

    /**
     * Collects the keys one property contributes: the path itself for a scalar value or a collection of scalars, the
     * entries of a map under a {@code *} segment, and the properties of a nested type declared in the same file.
     *
     * @param type declared property type.
     * @param path key path of the property.
     * @param unit declaring compilation unit.
     * @param keys key sink.
     * @param expanding names of the types currently being expanded.
     */
    private static void collectPropertyKeys(Type type, String path, CompilationUnit unit, Set<String> keys, Set<String> expanding) {
        if (isScalar(type, unit)) {
            keys.add(path);
            return;
        }
        if (type instanceof ArrayType array) {
            if (isScalar(array.getComponentType(), unit)) {
                keys.add(path);
            }
            return;
        }
        if (!(type instanceof ClassOrInterfaceType classType)) {
            return;
        }
        List<Type> arguments = classType.getTypeArguments().map(List::copyOf).orElse(List.of());
        String name = classType.getNameAsString();
        if (MAP_TYPES.contains(name) && arguments.size() == 2) {
            collectPropertyKeys(arguments.get(1), path + "." + ConfigurationPropertiesPrefix.MAP_KEY_SEGMENT, unit, keys, expanding);
        }
        else if (COLLECTION_TYPES.contains(name) && arguments.size() == 1) {
            if (isScalar(arguments.getFirst(), unit)) {
                keys.add(path);
            }
        }
        else {
            declaredType(unit, name).filter(declared -> declared instanceof RecordDeclaration || declared instanceof ClassOrInterfaceDeclaration classDeclaration
                    && !classDeclaration.isInterface()).ifPresent(declared -> collectTypeKeys(declared, path, unit, keys, expanding));
        }
    }

    /**
     * Decides whether a type binds from a single configuration value: a primitive, a well-known value type, or an enum
     * declared in the same file.
     *
     * @param type declared type.
     * @param unit declaring compilation unit.
     * @return true for a scalar type.
     */
    private static boolean isScalar(Type type, CompilationUnit unit) {
        if (type instanceof PrimitiveType) {
            return true;
        }
        if (!(type instanceof ClassOrInterfaceType classType)) {
            return false;
        }
        String name = classType.getNameAsString();
        return SCALAR_TYPES.contains(name) || declaredType(unit, name).filter(declared -> declared instanceof EnumDeclaration).isPresent();
    }

    /**
     * Finds a type declared anywhere in the compilation unit by its simple name.
     *
     * @param unit compilation unit.
     * @param simpleName simple type name.
     * @return the declaration, or empty when the file declares no type of that name.
     */
    private static Optional<TypeDeclaration<?>> declaredType(CompilationUnit unit, String simpleName) {
        for (TypeDeclaration<?> declaration : unit.findAll(TypeDeclaration.class)) {
            if (declaration.getNameAsString().equals(simpleName)) {
                return Optional.of(declaration);
            }
        }
        return Optional.empty();
    }

    /**
     * Lists the bindable properties of a type: the components of a record, or the instance fields of a class.
     *
     * @param type type declaration.
     * @return properties in declaration order.
     */
    private static List<Property> propertiesOf(TypeDeclaration<?> type) {
        List<Property> properties = new ArrayList<>();
        if (type instanceof RecordDeclaration record) {
            for (Parameter component : record.getParameters()) {
                properties.add(new Property(propertyName(component.getAnnotations(), component.getNameAsString()), component.getType()));
            }
        }
        else if (type instanceof ClassOrInterfaceDeclaration classDeclaration && !classDeclaration.isInterface()) {
            for (FieldDeclaration field : classDeclaration.getFields()) {
                if (field.isStatic()) {
                    continue;
                }
                for (VariableDeclarator variable : field.getVariables()) {
                    properties.add(new Property(propertyName(field.getAnnotations(), variable.getNameAsString()), variable.getType()));
                }
            }
        }
        return properties;
    }

    /**
     * Resolves the configuration name of a property: the value of its {@code @Name} annotation, or its Java name in
     * dashed form.
     *
     * @param annotations annotations of the component or field.
     * @param javaName Java name of the component or field.
     * @return configuration name.
     */
    private static String propertyName(NodeList<AnnotationExpr> annotations, String javaName) {
        for (AnnotationExpr annotation : annotations) {
            if (NAME_ANNOTATION.equals(annotation.getName().getIdentifier()) && annotation instanceof SingleMemberAnnotationExpr single
                    && single.getMemberValue() instanceof StringLiteralExpr literal) {
                return literal.getValue();
            }
        }
        return dashedForm(javaName);
    }

    /**
     * Converts a Java name to the dashed form Spring Boot uses for configuration names, for example {@code baseUrl} to
     * {@code base-url}.
     *
     * @param javaName Java name.
     * @return dashed configuration name.
     */
    static String dashedForm(String javaName) {
        StringBuilder result = new StringBuilder();
        for (char character : javaName.toCharArray()) {
            char normalized = character == '_' ? '-' : character;
            if (Character.isUpperCase(normalized) && !result.isEmpty() && result.charAt(result.length() - 1) != '-') {
                result.append('-');
            }
            result.append(Character.toLowerCase(normalized));
        }
        return result.toString();
    }

    /**
     * One bindable property.
     *
     * @param name configuration name of the property.
     * @param type declared Java type.
     */
    private record Property(String name, Type type) {
    }
}
