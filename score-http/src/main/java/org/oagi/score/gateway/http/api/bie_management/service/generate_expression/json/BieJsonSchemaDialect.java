package org.oagi.score.gateway.http.api.bie_management.service.generate_expression.json;

import org.oagi.score.gateway.http.api.bie_management.model.abie.AbieSummaryRecord;
import org.oagi.score.gateway.http.api.bie_management.model.asbie.AsbieSummaryRecord;
import org.oagi.score.gateway.http.api.bie_management.model.asbiep.AsbiepSummaryRecord;
import org.oagi.score.gateway.http.api.bie_management.model.bbie.BbieSummaryRecord;
import org.oagi.score.gateway.http.api.bie_management.model.bbie_sc.BbieScSummaryRecord;
import org.oagi.score.gateway.http.api.cc_management.model.ValueConstraint;
import org.oagi.score.gateway.http.api.xbt_management.model.XbtSummaryRecord;
import org.springframework.util.StringUtils;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

/**
 * Decides how {@link BieJSONGenerateExpression} expresses each kind of BIE node for one JSON Schema version.
 * <p>
 * The generator owns the traversal and everything the versions share. At each node it calls the matching
 * hook below, so a new version overrides only the nodes it expresses differently (a subclass such as
 * {@code Next extends 2020-12} overrides just what changed). A hook is called at the same position in the
 * schema-building sequence that the version-specific code used to occupy, so the key order of the
 * generated schema is preserved.
 * <p>
 * The BBIE hooks cover a BBIE together with its BBIEP (BCCP) property, since both are one leaf property
 * of the schema.
 * <p>
 * The keyword primitives ({@link #nullable}, {@link #fixedValue}, {@link #withReference},
 * {@link #adaptToReference}, {@link #scContentCopyKeys}) are the building blocks the default node hooks
 * are written with.
 */
public interface BieJsonSchemaDialect {

    /** The {@code $schema} URI of the generated schema. */
    String schemaUri();

    /** The keyword of the object that holds the reusable definitions, such as {@code $defs}. */
    String definitionsKeyword();

    /** The keyword of the schema identifier, or {@code null} when the version has none at the root. */
    default String idKeyword() {
        return null;
    }

    /**
     * Whether a reused BIE can be referenced from a schema file of its own (the split-reference mode) and
     * a top-level BIE that is referenced that way is exposed as a named definition.
     */
    default boolean supportsSeparateSchemaFiles() {
        return false;
    }

    /** The XBT-to-JSON-Schema built-in type map of the version. */
    String xbtJsonSchemaMap(XbtSummaryRecord xbt);

    /** The reference to a named definition, such as {@code #/$defs/name}. */
    default String definitionRef(String name) {
        return "#/" + definitionsKeyword() + "/" + name;
    }

    // ---- keyword primitives -------------------------------------------------------------------

    /** Wraps a schema so that it also admits {@code null} when {@code isNillable}. */
    Map<String, Object> nullable(Map<String, Object> schema, boolean isNillable);

    /** Expresses a single fixed value. */
    void fixedValue(Map<String, Object> schema, String fixedValue);

    /** Puts {@code ref} into the schema, which holds the other keywords of the property. */
    Map<String, Object> withReference(Map<String, Object> schema, String ref);

    /**
     * Adapts the keywords of the property (the example) to the definition {@code ref} points at,
     * before the reference is put into the schema.
     */
    default void adaptToReference(Map<String, Object> schema, String ref, Map<String, Object> definitions) {
    }

    /** The keys moved from a BBIE schema into its {@code content} sub-schema when the BBIE has SCs. */
    List<String> scContentCopyKeys();

    /** The {@code type} of the definition that {@code ref} points to, or null when there is none. */
    default Object referencedType(String ref, Map<String, Object> definitions) {
        String prefix = definitionRef("");
        if (ref == null || !ref.startsWith(prefix)) {
            return null;
        }
        return (definitions.get(ref.substring(prefix.length())) instanceof Map<?, ?> definition) ?
                definition.get("type") : null;
    }

    // ---- node hooks ---------------------------------------------------------------------------

    /** ABIE: composes the alternatives of a Choice ABIE into {@code parent}. */
    default void abieChoice(Map<String, Object> parent, List<Object> alternatives, AbieSummaryRecord abie) {
        parent.clear();
        parent.put("oneOf", alternatives);
    }

    /** ASBIEP: finishes the object schema of an ASBIEP once its ABIE has been filled. */
    default Map<String, Object> asbiep(Map<String, Object> schema, AsbiepSummaryRecord asbiep) {
        return schema;
    }

    /** ASBIE: finishes an inline (not reused) association object schema. */
    default Map<String, Object> asbie(Map<String, Object> schema, AsbieSummaryRecord asbie, boolean isNillable) {
        return nullable(schema, isNillable);
    }

    /** ASBIE: finishes the {@code items} schema of an array association that reuses another BIE. */
    default Map<String, Object> asbieReusedItems(Map<String, Object> items, AsbieSummaryRecord asbie,
                                                 boolean isNillable) {
        return nullable(items, isNillable);
    }

    /** BBIE: puts the fixed/default value and the example keywords, before the value definition. */
    default void bbieKeywords(Map<String, Object> schema, BbieSummaryRecord bbie, String example) {
        valueConstraintKeywords(schema, bbie.valueConstraint(), example);
    }

    /** BBIE: finishes the schema of a BBIE without supplementary components. */
    default Map<String, Object> bbie(Map<String, Object> schema, String ref, BbieSummaryRecord bbie,
                                     boolean isNillable) {
        return nullable(withReference(schema, ref), isNillable);
    }

    /** BBIE: finishes the {@code content} schema of a BBIE with supplementary components. */
    default Map<String, Object> bbieContent(Map<String, Object> content, BbieSummaryRecord bbie,
                                            boolean isNillable) {
        return nullable(content, isNillable);
    }

    /** BBIESC: puts the fixed/default value and the example keywords, before the value definition. */
    default void bbieScKeywords(Map<String, Object> schema, BbieScSummaryRecord bbieSc, String example) {
        valueConstraintKeywords(schema, bbieSc.valueConstraint(), example);
    }

    /** BBIESC: finishes the schema of a supplementary component. */
    default Map<String, Object> bbieSc(Map<String, Object> schema, String ref, BbieScSummaryRecord bbieSc) {
        return withReference(schema, ref);
    }

    // ---- shared helper ------------------------------------------------------------------------

    private void valueConstraintKeywords(Map<String, Object> schema, ValueConstraint valueConstraint, String example) {
        if (valueConstraint != null) {
            if (StringUtils.hasLength(valueConstraint.fixedValue())) {
                fixedValue(schema, valueConstraint.fixedValue());
            } else if (StringUtils.hasLength(valueConstraint.defaultValue())) {
                schema.put("default", valueConstraint.defaultValue());
            }
        }
        if (StringUtils.hasLength(example)) {
            schema.put("examples", Arrays.asList(example));
        }
    }
}
