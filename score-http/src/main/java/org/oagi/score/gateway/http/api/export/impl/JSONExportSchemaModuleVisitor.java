package org.oagi.score.gateway.http.api.export.impl;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.SerializationFeature;
import tools.jackson.databind.json.JsonMapper;
import org.apache.commons.io.FileUtils;
import org.apache.commons.io.FilenameUtils;
import org.oagi.score.gateway.http.api.agency_id_management.model.AgencyIdListManifestId;
import org.oagi.score.gateway.http.api.bie_management.service.generate_expression.Helper;
import org.oagi.score.gateway.http.api.cc_management.model.CcDocument;
import org.oagi.score.gateway.http.api.cc_management.model.ValueConstraint;
import org.oagi.score.gateway.http.api.cc_management.model.acc.AccManifestId;
import org.oagi.score.gateway.http.api.cc_management.model.acc.AccSummaryRecord;
import org.oagi.score.gateway.http.api.cc_management.model.acc.OagisComponentType;
import org.oagi.score.gateway.http.api.cc_management.model.ascc.AsccSummaryRecord;
import org.oagi.score.gateway.http.api.cc_management.model.asccp.AsccpSummaryRecord;
import org.oagi.score.gateway.http.api.cc_management.model.bcc.BccSummaryRecord;
import org.oagi.score.gateway.http.api.cc_management.model.bccp.BccpSummaryRecord;
import org.oagi.score.gateway.http.api.cc_management.model.dt.DtAwdPriSummaryRecord;
import org.oagi.score.gateway.http.api.cc_management.model.dt.DtManifestId;
import org.oagi.score.gateway.http.api.cc_management.model.dt.DtSummaryRecord;
import org.oagi.score.gateway.http.api.cc_management.model.dt_sc.DtScAwdPriSummaryRecord;
import org.oagi.score.gateway.http.api.cc_management.model.dt_sc.DtScSummaryRecord;
import org.oagi.score.gateway.http.api.cc_management.model.seq_key.SeqKeySupportable;
import org.oagi.score.gateway.http.api.code_list_management.model.CodeListManifestId;
import org.oagi.score.gateway.http.api.code_list_management.model.CodeListSummaryRecord;
import org.oagi.score.gateway.http.api.export.model.*;
import org.oagi.score.gateway.http.api.module_management.model.ModuleCcDocument;
import org.oagi.score.gateway.http.api.namespace_management.model.NamespaceId;
import org.oagi.score.gateway.http.api.namespace_management.model.NamespaceSummaryRecord;
import org.oagi.score.gateway.http.api.xbt_management.model.XbtManifestId;
import org.oagi.score.gateway.http.api.xbt_management.model.XbtSummaryRecord;
import org.oagi.score.gateway.http.common.util.Utility;
import org.springframework.data.util.Pair;
import org.springframework.util.StringUtils;

import java.io.File;
import java.io.IOException;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import static org.oagi.score.gateway.http.common.ScoreConstants.ANY_ASCCP_DEN;

public class JSONExportSchemaModuleVisitor implements ExportSchemaModuleVisitor {

    private static final String JSON_SCHEMA_URI = "https://json-schema.org/draft/2020-12/schema";

    private final CcDocument ccDocument;
    private final ModuleCcDocument moduleCcDocument;
    private final ObjectMapper mapper;
    private final SchemaNamingStrategy namingStrategy;

    private File baseDir;
    private SchemaModule schemaModule;
    private File moduleFile;
    private byte[] content;

    private LinkedHashMap<String, Object> document;
    private LinkedHashMap<String, Object> definitions;
    private LinkedHashMap<String, Object> globalElementProperties;
    private final Map<String, String> externalModuleRefMap = new LinkedHashMap<>();

    public JSONExportSchemaModuleVisitor(CcDocument ccDocument) {
        this(ccDocument, new JsonSchemaNamingStrategy());
    }

    public JSONExportSchemaModuleVisitor(CcDocument ccDocument, SchemaNamingStrategy namingStrategy) {
        this.ccDocument = ccDocument;
        this.moduleCcDocument = (ccDocument instanceof ModuleCcDocument moduleCcDocument) ? moduleCcDocument : null;
        this.mapper = JsonMapper.builder().enable(SerializationFeature.INDENT_OUTPUT).build();
        this.namingStrategy = namingStrategy;
    }

    @Override
    public void setBaseDirectory(File baseDirectory) throws IOException {
        this.baseDir = baseDirectory.getCanonicalFile();
    }

    @Override
    public void startSchemaModule(SchemaModule schemaModule) throws Exception {
        this.schemaModule = schemaModule;
        this.content = null;
        this.externalModuleRefMap.clear();
        this.document = new LinkedHashMap<>();
        this.definitions = new LinkedHashMap<>();
        this.globalElementProperties = new LinkedHashMap<>();

        this.moduleFile = new File(baseDir, schemaModule.getPath() + ".json").getCanonicalFile();

        document.put("$schema", JSON_SCHEMA_URI);
        document.put("$id", FilenameUtils.separatorsToUnix(schemaModule.getPath()) + ".json");
        document.put("$defs", definitions);
    }

    @Override
    public void visitIncludeModule(SchemaModule includeSchemaModule) throws Exception {
        externalModuleRefMap.put(includeSchemaModule.getNamespace().getNamespaceUri(), getRelativeSchemaLocation(includeSchemaModule));
    }

    @Override
    public void visitImportModule(SchemaModule importSchemaModule) throws Exception {
        externalModuleRefMap.put(importSchemaModule.getNamespace().getNamespaceUri(), getRelativeSchemaLocation(importSchemaModule));
    }

    @Override
    public void visitAgencyId(AgencyId agencyId) throws Exception {
        LinkedHashMap<String, Object> schema = new LinkedHashMap<>();
        schema.put("type", "string");

        List<String> values = agencyId.getValues().stream()
                .map(value -> value.value())
                .filter(StringUtils::hasLength)
                .toList();
        if (!values.isEmpty()) {
            schema.put("enum", values);
        }

        applyMetadata(schema, agencyId.getDefinition(), agencyId.getTypeName());
        definitions.put(agencyId.getTypeName(), schema);
    }

    @Override
    public void visitCodeList(SchemaCodeList schemaCodeList) throws Exception {
        LinkedHashMap<String, Object> schema = new LinkedHashMap<>();
        schema.put("type", "string");
        if (!schemaCodeList.getValues().isEmpty()) {
            schema.put("enum", new ArrayList<>(schemaCodeList.getValues()));
        }
        definitions.put(schemaCodeList.getName() + "ContentType", schema);
    }

    @Override
    public void visitXBTSimpleType(XBTSimpleType xbtSimpleType) throws Exception {
        definitions.put(xbtSimpleType.getName(), readXbtSchema(xbtSimpleType.getJsonSchemaDefinition()));
    }

    @Override
    public void visitBDTSimpleType(BDTSimpleType bdtSimpleType) throws Exception {
        LinkedHashMap<String, Object> schema = new LinkedHashMap<>(buildDtContentSchema(bdtSimpleType.getDataType()));
        applyMetadata(schema, definitionOf(bdtSimpleType.getDataType()), bdtSimpleType.getName());
        definitions.put(bdtSimpleType.getName(), schema);
    }

    @Override
    public void visitBDTSimpleContent(BDTSimpleContent bdtSimpleContent) throws Exception {
        LinkedHashMap<String, Object> schema = new LinkedHashMap<>();
        schema.put("type", "object");
        schema.put("additionalProperties", false);
        applyMetadata(schema, definitionOf(bdtSimpleContent.getDataType()), bdtSimpleContent.getName());

        LinkedHashMap<String, Object> properties = new LinkedHashMap<>();
        LinkedHashSet<String> required = new LinkedHashSet<>();

        properties.put("content", buildDtContentSchema(bdtSimpleContent.getDataType()));
        required.add("content");

        for (BDTSC dtSc : bdtSimpleContent.getDtScList()) {
            String propertyName = jsonPropertyName(dtSc);
            properties.put(propertyName, buildDtScSchema(dtSc));
            if (dtSc.getMinCardinality() > 0) {
                required.add(propertyName);
            }
        }

        schema.put("properties", properties);
        if (!required.isEmpty()) {
            schema.put("required", new ArrayList<>(required));
        }
        definitions.put(bdtSimpleContent.getName(), schema);
    }

    @Override
    public void visitBCCP(BCCP bccp) throws Exception {
        LinkedHashMap<String, Object> schema = withRefFirst(
                definitionRef(bccp.getTypeName(), referencedModulePathForDt(bccp.dtManifestId()), bccp.getTypeNamespaceId()),
                buildMetadata(bccp.getDefinition(), bccp.getName()));
        if (bccp.isNillable()) {
            schema = new LinkedHashMap<>(applyNillableTypeUnion(schema, true));
        }
        if (StringUtils.hasLength(bccp.getDefaultValue())) {
            schema.put("default", bccp.getDefaultValue());
        }
        registerGlobalElement(jsonPropertyName(bccp.getPropertyTerm()), schema);
    }

    @Override
    public void visitACCComplexType(ACCComplexType accComplexType) throws Exception {
        definitions.put(accComplexType.getTypeName(), buildAccSchema(accComplexType));
    }

    @Override
    public void visitACCGroup(ACCGroup accGroup) throws Exception {
        definitions.put(accGroup.getTypeName(), buildAccSchema(accGroup));
    }

    @Override
    public void visitASCCPComplexType(ASCCPComplexType asccpComplexType) throws Exception {
        registerGlobalElement(jsonPropertyName(asccpComplexType.getPropertyTerm()), buildAsccpSchema(asccpComplexType));
    }

    @Override
    public void visitASCCPGroup(ASCCPGroup asccpGroup) throws Exception {
        registerGlobalElement(jsonPropertyName(asccpGroup.getPropertyTerm()), buildAsccpSchema(asccpGroup));
    }

    @Override
    public void visitBlobContent(byte[] content) throws Exception {
        this.content = content;
    }

    @Override
    public File endSchemaModule(SchemaModule schemaModule) throws Exception {
        FileUtils.forceMkdirParent(this.moduleFile);

        if (content != null) {
            FileUtils.writeByteArrayToFile(this.moduleFile, content);
            return this.moduleFile;
        }

        if (tryApplyRootDefinition(schemaModule)) {
            // Root schema hoisted from $defs for standalone entry exports.
        } else if (!globalElementProperties.isEmpty()) {
            applyGlobalElementRoot();
        } else {
            String rootRef = selectRootRef(schemaModule);
            if (StringUtils.hasLength(rootRef)) {
                document.put("$ref", rootRef);
            }
        }
        if (!document.containsKey("properties")) {
            if (document.containsKey("allOf")) {
                document.putIfAbsent("type", "object");
            }
            document.remove("additionalProperties");
            document.remove("unevaluatedProperties");
        }
        if (definitions.isEmpty()) {
            document.remove("$defs");
        }
        mapper.writeValue(this.moduleFile, orderedDocument());
        return this.moduleFile;
    }

    private LinkedHashMap<String, Object> orderedDocument() {
        LinkedHashMap<String, Object> ordered = new LinkedHashMap<>();
        copyIfPresent(ordered, "$schema");
        copyIfPresent(ordered, "$id");
        copyIfPresent(ordered, "type");
        copyIfPresent(ordered, "description");
        copyIfPresent(ordered, "allOf");
        copyIfPresent(ordered, "additionalProperties");
        copyIfPresent(ordered, "unevaluatedProperties");
        copyIfPresent(ordered, "minProperties");
        copyIfPresent(ordered, "maxProperties");
        copyIfPresent(ordered, "properties");
        copyIfPresent(ordered, "required");
        copyIfPresent(ordered, "$ref");
        copyIfPresent(ordered, "$defs");
        document.forEach(ordered::putIfAbsent);
        return ordered;
    }

    private void copyIfPresent(Map<String, Object> target, String key) {
        if (document.containsKey(key)) {
            target.put(key, document.get(key));
        }
    }

    private Map<String, Object> buildAccSchema(ACC acc) {
        if (isExtensionAcc(acc)) {
            LinkedHashMap<String, Object> schema = new LinkedHashMap<>();
            schema.put("type", "object");
            schema.put("additionalProperties", true);
            applyMetadata(schema, acc.getDefinition(), acc.getTypeName());
            if (acc.isAbstract()) {
                schema.put("x-abstract", true);
            }
            return schema;
        }

        if (acc.getOagisComponentType() == OagisComponentType.Embedded) {
            LinkedHashMap<String, Object> schema = new LinkedHashMap<>();
            schema.put("type", "object");
            schema.put("additionalProperties", true);
            applyMetadata(schema, acc.getDefinition(), acc.getTypeName());
            return schema;
        }

        ObjectSchemaBuilder builder = new ObjectSchemaBuilder();
        for (SeqKeySupportable association : ccDocument.getAssociationListByFromAccManifestId(acc.accManifestId())) {
            addAssociation(builder, association);
        }

        boolean extendable = ccDocument.hasAccByBasedAccManifestId(acc.accManifestId());
        LinkedHashMap<String, Object> schema = new LinkedHashMap<>();
        List<Object> allOf = new ArrayList<>();
        if (acc.getBasedACC() != null) {
            allOf.add(withRefFirst(definitionRef(
                    acc.getBasedACC().getTypeName(),
                    referencedModulePathForAcc(acc.getBasedACC().accManifestId()),
                    acc.getBasedACC().getTypeNamespaceId()), new LinkedHashMap<>()));
        }
        allOf.addAll(builder.getCompositions());

        if (!allOf.isEmpty()) {
            LinkedHashMap<String, Object> localSchema = builder.toLocalSchema();
            if (!localSchema.isEmpty()) {
                allOf.add(localSchema);
            }
            schema.put("allOf", allOf);
        } else {
            schema.putAll(builder.toRootSchema());
        }

        // A group is combined into other types through 'allOf', where its 'unevaluatedProperties' would not see
        // the properties of the other members. The combining type closes the object instead.
        if (!builder.additionalProperties && !extendable && !acc.isGroup()) {
            schema.put("unevaluatedProperties", false);
        }
        applyMetadata(schema, acc.getDefinition(), acc.getTypeName());
        if (acc.isAbstract()) {
            schema.put("x-abstract", true);
        }
        return schema;
    }

    private void addAssociation(ObjectSchemaBuilder builder, SeqKeySupportable association) {
        if (association instanceof AsccSummaryRecord ascc) {
            if (ascc.cardinality().max() == 0) {
                return;
            }

            AsccpSummaryRecord asccp = ccDocument.getAsccp(ascc.toAsccpManifestId());
            if (asccp == null) {
                return;
            }
            if (ANY_ASCCP_DEN.equals(asccp.den()) || ascc.den().endsWith("Any Structured Content")) {
                builder.additionalProperties = true;
                return;
            }
            AccSummaryRecord acc = ccDocument.getAcc(asccp.roleOfAccManifestId());
            if (acc != null && acc.isGroup()) {
                builder.addComposition(buildAsccGroupCompositionSchema(asccp));
                return;
            }

            String propertyName = jsonPropertyName(asccp.propertyTerm());
            builder.addProperty(propertyName, buildAsccPropertySchema(ascc, asccp), ascc.cardinality().min() > 0);
            return;
        }

        BccSummaryRecord bcc = (BccSummaryRecord) association;
        if (bcc.cardinality().max() == 0) {
            return;
        }

        BccpSummaryRecord bccp = ccDocument.getBccp(bcc.toBccpManifestId());
        if (bccp == null) {
            return;
        }

        String propertyName = jsonPropertyName(bccp.propertyTerm());
        builder.addProperty(propertyName, buildBccPropertySchema(bcc, bccp), bcc.cardinality().min() > 0);
    }

    private Map<String, Object> buildAsccpSchema(ASCCP asccp) {
        LinkedHashMap<String, Object> schema = withRefFirst(
                definitionRef(asccp.getTypeName(), referencedModulePathForAcc(asccp.roleOfAccManifestId()), asccp.getTypeNamespaceId()),
                buildMetadata(asccp.getDefinition(), asccp.getName()));
        return applyNillableTypeUnion(schema, asccp.isNillable());
    }

    private Map<String, Object> buildAsccPropertySchema(AsccSummaryRecord ascc, AsccpSummaryRecord asccp) {
        String definitionName;
        String targetModulePath;
        NamespaceId targetNamespaceId;
        String accTypeName = namingStrategy.accTypeName(ccDocument.getAcc(asccp.roleOfAccManifestId()));
        if (asccp.reusable()) {
            definitionName = accTypeName;
            targetModulePath = referencedModulePathForAcc(asccp.roleOfAccManifestId());
            targetNamespaceId = ccDocument.getAcc(asccp.roleOfAccManifestId()).namespaceId();
        } else {
            definitionName = accTypeName;
            targetModulePath = referencedModulePathForAcc(asccp.roleOfAccManifestId());
            targetNamespaceId = ccDocument.getAcc(asccp.roleOfAccManifestId()).namespaceId();
        }
        LinkedHashMap<String, Object> schema = withRefFirst(
                definitionRef(definitionName, targetModulePath, targetNamespaceId),
                buildMetadata(firstNonBlank(definitionOf(ascc), definitionOf(asccp)), ascc.den()));
        return applyArrayCardinality(
                applyNillableTypeUnion(schema, asccp.nillable()),
                ascc.cardinality().min(),
                ascc.cardinality().max());
    }

    private Map<String, Object> buildAsccGroupCompositionSchema(AsccpSummaryRecord asccp) {
        AccSummaryRecord acc = ccDocument.getAcc(asccp.roleOfAccManifestId());
        if (acc == null) {
            return new LinkedHashMap<>();
        }
        return withRefFirst(
                definitionRef(
                        namingStrategy.accTypeName(acc),
                        referencedModulePathForAcc(asccp.roleOfAccManifestId()),
                        acc.namespaceId()),
                new LinkedHashMap<>());
    }

    private Map<String, Object> buildBccPropertySchema(BccSummaryRecord bcc, BccpSummaryRecord bccp) {
        DtSummaryRecord dt = ccDocument.getDt(bccp.dtManifestId());
        LinkedHashMap<String, Object> schema = withRefFirst(
                definitionRef(namingStrategy.dtName(dt), referencedModulePathForDt(dt.dtManifestId()), dt.namespaceId()),
                buildMetadata(firstNonBlank(definitionOf(bcc), definitionOf(bccp)), bcc.den()));
        applyValueConstraint(schema, (bcc.valueConstraint() != null) ? bcc.valueConstraint() : bccp.valueConstraint());
        return applyArrayCardinality(
                applyNillableTypeUnion(schema, bcc.nillable() || bccp.nillable()),
                bcc.cardinality().min(),
                bcc.cardinality().max());
    }

    private Map<String, Object> buildDtContentSchema(DtSummaryRecord dt) {
        DtAwdPriSummaryRecord selectedDtAwdPri = getSelectedDtAwdPri(dt);
        if (selectedDtAwdPri == null) {
            if (dt.basedDtManifestId() != null) {
                DtSummaryRecord basedDt = ccDocument.getDt(dt.basedDtManifestId());
                return withRefFirst(definitionRef(namingStrategy.dtName(basedDt), referencedModulePathForDt(basedDt.dtManifestId()), basedDt.namespaceId()), new LinkedHashMap<>());
            }
            return stringTypeSchema();
        }

        if (selectedDtAwdPri.agencyIdListManifestId() != null) {
            var agencyIdList = ccDocument.getAgencyIdList(selectedDtAwdPri.agencyIdListManifestId());
            String typeName = namingStrategy.agencyIdListTypeName(agencyIdList);
            return withRefFirst(definitionRef(
                    typeName,
                    referencedModulePathForAgencyIdList(agencyIdList.agencyIdListManifestId()),
                    agencyIdList.namespaceId()), new LinkedHashMap<>());
        }
        if (selectedDtAwdPri.codeListManifestId() != null) {
            CodeListSummaryRecord codeList = ccDocument.getCodeList(selectedDtAwdPri.codeListManifestId());
            return withRefFirst(definitionRef(
                    namingStrategy.codeListTypeName(codeList),
                    referencedModulePathForCodeList(codeList.codeListManifestId()),
                    codeList.namespaceId()), new LinkedHashMap<>());
        }
        if (selectedDtAwdPri.xbtManifestId() != null) {
            XbtSummaryRecord xbt = ccDocument.getXbt(selectedDtAwdPri.xbtManifestId());
            return xbtSchema(xbt);
        }
        if (dt.basedDtManifestId() != null) {
            DtSummaryRecord basedDt = ccDocument.getDt(dt.basedDtManifestId());
            return withRefFirst(definitionRef(namingStrategy.dtName(basedDt), referencedModulePathForDt(basedDt.dtManifestId()), basedDt.namespaceId()), new LinkedHashMap<>());
        }
        return stringTypeSchema();
    }

    private Map<String, Object> buildDtScSchema(BDTSC dtSc) {
        LinkedHashMap<String, Object> schema = new LinkedHashMap<>();
        applyMetadata(schema, dtSc.getDefinition(), dtSc.getName());
        applyValueConstraint(schema, dtSc.getDtSc().valueConstraint());

        if (dtSc.getCodeList() != null) {
            schema = withRefFirst(
                    definitionRef(
                            namingStrategy.codeListTypeName(dtSc.getCodeList()),
                            referencedModulePathForCodeList(dtSc.getCodeList().codeListManifestId()),
                            dtSc.getCodeList().namespaceId()),
                    schema);
        } else if (dtSc.getAgencyIdList() != null) {
            String typeName = namingStrategy.agencyIdListTypeName(dtSc.getAgencyIdList());
            schema = withRefFirst(definitionRef(
                    typeName,
                    referencedModulePathForAgencyIdList(dtSc.getAgencyIdList().agencyIdListManifestId()),
                    dtSc.getAgencyIdList().namespaceId()), schema);
        } else if (dtSc.getXbt() != null) {
            schema = mergeSchema(xbtSchema(dtSc.getXbt()), schema);
        }

        return applyArrayCardinality(schema, dtSc.getMinCardinality(), dtSc.getMaxCardinality());
    }

    private Map<String, Object> xbtSchema(XbtSummaryRecord xbt) {
        if (xbt == null) {
            return stringTypeSchema();
        }
        if (xbt.builtInType().startsWith("xsd:")) {
            return readXbtSchema(xbt.jbt202012Map());
        }
        return withRefFirst(
                definitionRef(xbt.builtInType(), referencedModulePathForXbt(xbt.xbtManifestId()), null),
                new LinkedHashMap<>());
    }

    private DtAwdPriSummaryRecord getSelectedDtAwdPri(DtSummaryRecord dt) {
        List<DtAwdPriSummaryRecord> dtAwdPriList = ccDocument.getDtAwdPriList(dt.dtManifestId());

        List<DtAwdPriSummaryRecord> agencyIdDtAwdPriList = dtAwdPriList.stream()
                .filter(e -> e.agencyIdListManifestId() != null)
                .toList();
        if (agencyIdDtAwdPriList.size() > 1) {
            throw new IllegalStateException();
        }
        if (!agencyIdDtAwdPriList.isEmpty()) {
            return agencyIdDtAwdPriList.get(0);
        }

        List<DtAwdPriSummaryRecord> codeListDtAwdPriList = dtAwdPriList.stream()
                .filter(e -> e.codeListManifestId() != null)
                .toList();
        if (codeListDtAwdPriList.size() > 1) {
            throw new IllegalStateException();
        }
        if (!codeListDtAwdPriList.isEmpty()) {
            return codeListDtAwdPriList.get(0);
        }

        return dtAwdPriList.stream()
                .filter(DtAwdPriSummaryRecord::isDefault)
                .findFirst()
                .orElse(null);
    }

    private DtScAwdPriSummaryRecord getDefaultDtScAwdPri(DtScSummaryRecord dtSc) {
        return ccDocument.getDtScAwdPriList(dtSc.dtScManifestId()).stream()
                .filter(DtScAwdPriSummaryRecord::isDefault)
                .findFirst()
                .orElse(null);
    }

    private Map<String, Object> readXbtSchema(String jsonSchemaDefinition) {
        if (!StringUtils.hasLength(jsonSchemaDefinition)) {
            return stringTypeSchema();
        }

        try {
            return mapper.readValue(jsonSchemaDefinition, LinkedHashMap.class);
        } catch (JacksonException e) {
            throw new IllegalStateException("Failed to parse JSON schema definition.", e);
        }
    }

    private LinkedHashMap<String, Object> stringTypeSchema() {
        LinkedHashMap<String, Object> schema = new LinkedHashMap<>();
        schema.put("type", "string");
        return schema;
    }

    private Map<String, Object> applyArrayCardinality(Map<String, Object> schema, int min, int max) {
        if (max == 1) {
            return schema;
        }

        LinkedHashMap<String, Object> arraySchema = new LinkedHashMap<>();
        Object description = schema.remove("description");
        Object title = schema.remove("title");
        if (description != null) {
            arraySchema.put("description", description);
        }
        if (title != null) {
            arraySchema.put("title", title);
        }
        arraySchema.put("type", "array");
        if (min > 0) {
            arraySchema.put("minItems", min);
        }
        if (max > 0) {
            arraySchema.put("maxItems", max);
        }
        arraySchema.put("items", schema);
        return arraySchema;
    }

    private LinkedHashMap<String, Object> applyNillableTypeUnion(Map<String, Object> schema, boolean nillable) {
        if (!nillable) {
            return new LinkedHashMap<>(schema);
        }

        Object type = schema.get("type");
        if (type instanceof String typeName) {
            LinkedHashMap<String, Object> copy = new LinkedHashMap<>(schema);
            copy.put("type", List.of(typeName, "null"));
            return copy;
        }
        if (type instanceof Collection<?> typeCollection) {
            List<Object> typeList = new ArrayList<>(typeCollection);
            if (!typeList.contains("null")) {
                typeList.add("null");
            }
            LinkedHashMap<String, Object> copy = new LinkedHashMap<>(schema);
            copy.put("type", typeList);
            return copy;
        }

        LinkedHashMap<String, Object> copy = new LinkedHashMap<>();
        copy.put("anyOf", List.of(schema, Map.of("type", "null")));
        return copy;
    }

    private void applyValueConstraint(Map<String, Object> schema, ValueConstraint valueConstraint) {
        if (valueConstraint == null) {
            return;
        }
        if (valueConstraint.hasFixedValue()) {
            schema.put("enum", List.of(valueConstraint.fixedValue()));
        } else if (valueConstraint.hasDefaultValue()) {
            schema.put("default", valueConstraint.defaultValue());
        }
    }

    private void applyMetadata(Map<String, Object> schema, String description, String title) {
        if (StringUtils.hasLength(description)) {
            schema.put("description", description);
        }
    }

    private LinkedHashMap<String, Object> buildMetadata(String description, String title) {
        LinkedHashMap<String, Object> metadata = new LinkedHashMap<>();
        applyMetadata(metadata, description, title);
        return metadata;
    }

    private LinkedHashMap<String, Object> withRefFirst(String ref, Map<String, Object> schema) {
        LinkedHashMap<String, Object> ordered = new LinkedHashMap<>();
        ordered.put("$ref", ref);
        for (Map.Entry<String, Object> entry : schema.entrySet()) {
            if (!"$ref".equals(entry.getKey())) {
                ordered.put(entry.getKey(), entry.getValue());
            }
        }
        return ordered;
    }

    private LinkedHashMap<String, Object> mergeSchema(Map<String, Object> base, Map<String, Object> overlay) {
        LinkedHashMap<String, Object> merged = new LinkedHashMap<>(base);
        merged.putAll(overlay);
        return merged;
    }

    private String definitionRef(String definitionName, String targetModulePath, NamespaceId namespaceId) {
        String normalizedTargetModulePath = normalizeModulePath(targetModulePath);
        if (StringUtils.hasLength(normalizedTargetModulePath) &&
                !normalizedTargetModulePath.equals(normalizeModulePath(schemaModule.getPath()))) {
            SchemaModule targetSchemaModule = findSchemaModuleByPath(
                    schemaModule, new LinkedHashSet<>(), normalizedTargetModulePath);
            if (targetSchemaModule != null
                    && definitionName.equals(targetSchemaModule.getRootDefinitionName())) {
                return getRelativeSchemaLocation(normalizedTargetModulePath) + "#";
            }
            return relativeModuleRef(normalizedTargetModulePath, definitionName);
        }
        return definitionRef(definitionName, namespaceId);
    }

    private String definitionRef(String definitionName, NamespaceId namespaceId) {
        if (namespaceId == null || namespaceId.equals(schemaModule.getNamespace().getNamespaceId())) {
            return localRef(definitionName);
        }

        NamespaceSummaryRecord namespace = ccDocument.getNamespace(namespaceId);
        if (namespace == null) {
            return localRef(definitionName);
        }

        String relativeModulePath = externalModuleRefMap.get(namespace.uri());
        if (!StringUtils.hasLength(relativeModulePath)) {
            return localRef(definitionName);
        }
        return relativeModulePath + "#/$defs/" + escapeJsonPointerToken(definitionName);
    }

    private String relativeModuleRef(String targetModulePath, String definitionName) {
        return getRelativeSchemaLocation(targetModulePath) + "#/$defs/" + escapeJsonPointerToken(definitionName);
    }

    private String localRef(String definitionName) {
        return "#/$defs/" + escapeJsonPointerToken(definitionName);
    }

    private String escapeJsonPointerToken(String token) {
        return token.replace("~", "~0").replace("/", "~1");
    }

    private String getRelativeSchemaLocation(SchemaModule targetSchemaModule) throws IOException {
        File targetModuleFile = new File(baseDir, targetSchemaModule.getPath());
        Path pathAbsolute = Paths.get(targetModuleFile.getCanonicalPath());
        Path pathBase = Paths.get(getJsonIdResolutionBaseDirectory().getCanonicalPath());
        Path pathRelative = pathBase.relativize(pathAbsolute);
        return FilenameUtils.separatorsToUnix(pathRelative.toString()) + ".json";
    }

    private String getRelativeSchemaLocation(String targetModulePath) {
        try {
            File targetModuleFile = new File(baseDir, normalizeModulePath(targetModulePath));
            Path pathAbsolute = Paths.get(targetModuleFile.getCanonicalPath());
            Path pathBase = Paths.get(getJsonIdResolutionBaseDirectory().getCanonicalPath());
            Path pathRelative = pathBase.relativize(pathAbsolute);
            return FilenameUtils.separatorsToUnix(pathRelative.toString()) + ".json";
        } catch (IOException e) {
            throw new IllegalStateException("Failed to resolve relative JSON schema location.", e);
        }
    }

    private File getJsonIdResolutionBaseDirectory() throws IOException {
        String currentModuleParentPath = FilenameUtils.getPathNoEndSeparator(
                FilenameUtils.separatorsToUnix(schemaModule.getPath()));
        if (!StringUtils.hasLength(currentModuleParentPath)) {
            return this.moduleFile.getParentFile().getCanonicalFile();
        }
        return new File(this.moduleFile.getParentFile(),
                FilenameUtils.separatorsToSystem(currentModuleParentPath)).getCanonicalFile();
    }

    private String normalizeModulePath(String modulePath) {
        if (!StringUtils.hasLength(modulePath)) {
            return modulePath;
        }
        return FilenameUtils.separatorsToSystem(modulePath).replaceFirst("^[\\\\/]+", "");
    }

    private String referencedModulePathForAcc(AccManifestId accManifestId) {
        if (accManifestId == null) {
            return null;
        }
        if (moduleCcDocument != null) {
            ModuleCCID<?> moduleCCID = moduleCcDocument.getModuleAcc(accManifestId);
            if (moduleCCID != null) {
                return moduleCCID.path();
            }
        }
        SchemaModule ownerSchemaModule = findOwningSchemaModule(
                schemaModule,
                new LinkedHashSet<>(),
                candidate -> candidate.getACCMap().values().stream()
                        .anyMatch(acc -> accManifestId.equals(acc.accManifestId())));
        return (ownerSchemaModule != null) ? ownerSchemaModule.getPath() : null;
    }

    private String referencedModulePathForDt(DtManifestId dtManifestId) {
        if (dtManifestId == null) {
            return null;
        }
        if (moduleCcDocument != null) {
            ModuleCCID<?> moduleCCID = moduleCcDocument.getModuleDt(dtManifestId);
            if (moduleCCID != null) {
                return moduleCCID.path();
            }
        }
        SchemaModule ownerSchemaModule = findOwningSchemaModule(
                schemaModule,
                new LinkedHashSet<>(),
                candidate -> candidate.getBDTSimpleMap().values().stream()
                        .anyMatch(bdtSimple -> dtManifestId.equals(bdtSimple.getBdtManifestId())));
        return (ownerSchemaModule != null) ? ownerSchemaModule.getPath() : null;
    }

    private String referencedModulePathForCodeList(CodeListManifestId codeListManifestId) {
        if (codeListManifestId == null) {
            return null;
        }
        if (moduleCcDocument != null) {
            ModuleCCID<?> moduleCCID = moduleCcDocument.getModuleCodeList(codeListManifestId);
            if (moduleCCID != null) {
                return moduleCCID.path();
            }
        }
        SchemaModule ownerSchemaModule = findOwningSchemaModule(
                schemaModule,
                new LinkedHashSet<>(),
                candidate -> candidate.getCodeListMap().values().stream()
                        .anyMatch(codeList -> codeListManifestId.equals(codeList.getCodeListManifestId())));
        return (ownerSchemaModule != null) ? ownerSchemaModule.getPath() : null;
    }

    private String referencedModulePathForAgencyIdList(AgencyIdListManifestId agencyIdListManifestId) {
        if (agencyIdListManifestId == null) {
            return null;
        }
        if (moduleCcDocument != null) {
            ModuleCCID<?> moduleCCID = moduleCcDocument.getModuleAgencyIdList(agencyIdListManifestId);
            if (moduleCCID != null) {
                return moduleCCID.path();
            }
        }
        SchemaModule ownerSchemaModule = findOwningSchemaModule(
                schemaModule,
                new LinkedHashSet<>(),
                candidate -> candidate.getAgencyIdMap().values().stream()
                        .anyMatch(agencyId -> agencyIdListManifestId.equals(agencyId.agencyIdListManifestId())));
        return (ownerSchemaModule != null) ? ownerSchemaModule.getPath() : null;
    }

    private String referencedModulePathForXbt(XbtManifestId xbtManifestId) {
        if (xbtManifestId == null) {
            return null;
        }
        if (moduleCcDocument != null) {
            ModuleCCID<?> moduleCCID = moduleCcDocument.getModuleXbt(xbtManifestId);
            if (moduleCCID != null) {
                return moduleCCID.path();
            }
        }
        SchemaModule ownerSchemaModule = findOwningSchemaModule(
                schemaModule,
                new LinkedHashSet<>(),
                candidate -> candidate.getXBTSimpleTypeMap().values().stream()
                        .anyMatch(xbtSimpleType -> xbtManifestId.equals(xbtSimpleType.xbtManifestId())));
        return (ownerSchemaModule != null) ? ownerSchemaModule.getPath() : null;
    }

    private SchemaModule findOwningSchemaModule(SchemaModule candidate,
                                                Set<String> visitedPaths,
                                                java.util.function.Predicate<SchemaModule> matcher) {
        if (candidate == null) {
            return null;
        }

        String candidatePath = candidate.getPath();
        if (StringUtils.hasLength(candidatePath) && !visitedPaths.add(candidatePath)) {
            return null;
        }

        if (matcher.test(candidate)) {
            return candidate;
        }

        for (SchemaModule dependedModule : candidate.getDependedModules()) {
            SchemaModule owner = findOwningSchemaModule(dependedModule, visitedPaths, matcher);
            if (owner != null) {
                return owner;
            }
        }
        return null;
    }

    private SchemaModule findSchemaModuleByPath(SchemaModule candidate,
                                                Set<String> visitedPaths,
                                                String normalizedTargetPath) {
        if (candidate == null) {
            return null;
        }

        String candidatePath = normalizeModulePath(candidate.getPath());
        if (StringUtils.hasLength(candidatePath) && !visitedPaths.add(candidatePath)) {
            return null;
        }

        if (normalizedTargetPath.equals(candidatePath)) {
            return candidate;
        }

        for (SchemaModule dependedModule : candidate.getDependedModules()) {
            SchemaModule target = findSchemaModuleByPath(dependedModule, visitedPaths, normalizedTargetPath);
            if (target != null) {
                return target;
            }
        }
        return null;
    }

    private boolean tryApplyRootDefinition(SchemaModule schemaModule) {
        String rootDefinitionName = schemaModule.getRootDefinitionName();
        if (!StringUtils.hasLength(rootDefinitionName)) {
            return false;
        }
        Object rootDefinition = definitions.remove(rootDefinitionName);
        if (!(rootDefinition instanceof Map<?, ?> rootSchema)) {
            return false;
        }
        Map<String, Object> flattenedRootSchema = flattenRootDefinition(rootSchema);
        for (Map.Entry<String, Object> entry : flattenedRootSchema.entrySet()) {
            document.put(entry.getKey(), entry.getValue());
        }
        return true;
    }

    private Map<String, Object> flattenRootDefinition(Map<?, ?> rootSchema) {
        LinkedHashMap<String, Object> flattened = new LinkedHashMap<>();
        Object allOfObject = rootSchema.get("allOf");
        List<Object> flattenedAllOf = new ArrayList<>();
        if (allOfObject instanceof List<?> allOfList) {
            for (Object item : allOfList) {
                if (item instanceof Map<?, ?> itemMap && isInlineLocalObjectSchema(itemMap)) {
                    copyObjectSchemaFields(flattened, itemMap);
                } else {
                    flattenedAllOf.add(item);
                }
            }
        }

        for (Map.Entry<?, ?> entry : rootSchema.entrySet()) {
            if (entry.getKey() instanceof String key) {
                if ("allOf".equals(key)) {
                    continue;
                }
                flattened.put(key, entry.getValue());
            }
        }
        if (!flattenedAllOf.isEmpty()) {
            flattened.put("allOf", flattenedAllOf);
        }
        return flattened;
    }

    private boolean isInlineLocalObjectSchema(Map<?, ?> schema) {
        return schema.containsKey("type")
                || schema.containsKey("properties")
                || schema.containsKey("required")
                || schema.containsKey("additionalProperties")
                || schema.containsKey("unevaluatedProperties");
    }

    private void copyObjectSchemaFields(Map<String, Object> target, Map<?, ?> source) {
        copyObjectSchemaField(target, source, "type");
        copyObjectSchemaField(target, source, "properties");
        copyObjectSchemaField(target, source, "required");
        copyObjectSchemaField(target, source, "additionalProperties");
        copyObjectSchemaField(target, source, "unevaluatedProperties");
        copyObjectSchemaField(target, source, "minProperties");
        copyObjectSchemaField(target, source, "maxProperties");
    }

    private void copyObjectSchemaField(Map<String, Object> target, Map<?, ?> source, String key) {
        if (source.containsKey(key)) {
            target.put(key, source.get(key));
        }
    }

    private String selectRootRef(SchemaModule schemaModule) {
        for (Pair<SchemaModule.OrderType, String> order : schemaModule.getOrders()) {
            SchemaModule.OrderType type = order.getFirst();
            String guid = order.getSecond();
            switch (type) {
                case ASCCP:
                    ASCCP asccp = schemaModule.getASCCPMap().get(guid);
                    if (asccp != null) {
                        return localRef(asccp.getTypeName());
                    }
                    break;
                case BCCP:
                    BCCP bccp = schemaModule.getBCCPMap().get(guid);
                    if (bccp != null) {
                        return localRef(bccp.getTypeName());
                    }
                    break;
                case ACC:
                    ACC acc = schemaModule.getACCMap().get(guid);
                    if (acc != null) {
                        return localRef(acc.getTypeName());
                    }
                    break;
                case BDTSimple:
                    BDTSimple bdtSimple = schemaModule.getBDTSimpleMap().get(guid);
                    if (bdtSimple != null) {
                        return localRef(bdtSimple.getName());
                    }
                    break;
                case CodeList:
                    SchemaCodeList codeList = schemaModule.getCodeListMap().get(guid);
                    if (codeList != null) {
                        return localRef(codeList.getName() + "ContentType");
                    }
                    break;
                case AgencyId:
                    AgencyId agencyId = schemaModule.getAgencyIdMap().get(guid);
                    if (agencyId != null) {
                        return localRef(agencyId.getTypeName());
                    }
                    break;
                case XBTSimple:
                    XBTSimpleType xbtSimpleType = schemaModule.getXBTSimpleTypeMap().get(guid);
                    if (xbtSimpleType != null) {
                        return localRef(xbtSimpleType.getName());
                    }
                    break;
                default:
                    break;
            }
        }
        return null;
    }

    private boolean isExtensionAcc(ACC acc) {
        String modulePath = FilenameUtils.separatorsToUnix(schemaModule.getPath());
        if (!modulePath.endsWith("/Extension/Extensions")) {
            return false;
        }
        String typeName = acc.getTypeName();
        return "OpenUserAreaType".equals(typeName)
                || "AnyUserAreaType".equals(typeName)
                || "AllExtensionType".equals(typeName)
                || typeName.endsWith("ExtensionType");
    }

    private void registerGlobalElement(String propertyName, Map<String, Object> schema) {
        globalElementProperties.putIfAbsent(
                propertyName,
                new LinkedHashMap<>(schema));
    }

    private void applyGlobalElementRoot() {
        if (globalElementProperties.size() == 1) {
            Object onlyPropertySchema = globalElementProperties.values().iterator().next();
            if (onlyPropertySchema instanceof Map<?, ?> propertySchema) {
                String definitionName = localDefinitionName(propertySchema.get("$ref"));
                if (StringUtils.hasLength(definitionName)) {
                    Object rootDefinition = definitions.remove(definitionName);
                    if (rootDefinition instanceof Map<?, ?> rootSchema) {
                        Map<String, Object> flattenedRootSchema = flattenRootDefinition(rootSchema);
                        flattenedRootSchema.remove("unevaluatedProperties");
                        flattenedRootSchema.remove("additionalProperties");
                        document.put("type", "object");
                        document.put("additionalProperties", false);
                        for (Map.Entry<String, Object> entry : flattenedRootSchema.entrySet()) {
                            document.put(entry.getKey(), entry.getValue());
                        }
                        return;
                    }
                }
            }
        }

        document.put("type", "object");
        document.put("additionalProperties", false);
        document.put("properties", new LinkedHashMap<>(globalElementProperties));
    }

    private String localDefinitionName(Object refObject) {
        if (!(refObject instanceof String ref) || !ref.startsWith("#/$defs/")) {
            return null;
        }
        String token = ref.substring("#/$defs/".length());
        return token.replace("~1", "/").replace("~0", "~");
    }

    private String jsonPropertyName(String term) {
        return Helper.convertIdentifierToId(Helper.camelCase(term));
    }

    private String jsonPropertyName(BDTSC dtSc) {
        DtScSummaryRecord dtScRecord = dtSc.getDtSc();
        return Helper.convertIdentifierToId(Helper.toName(
                dtScRecord.propertyTerm(),
                dtScRecord.representationTerm(),
                representationTerm -> "Text".equals(representationTerm) ? "" : representationTerm,
                true));
    }

    private String definitionOf(Object object) {
        if (object instanceof AsccSummaryRecord ascc) {
            return (ascc.definition() != null) ? ascc.definition().content() : null;
        }
        if (object instanceof AsccpSummaryRecord asccp) {
            return (asccp.definition() != null) ? asccp.definition().content() : null;
        }
        if (object instanceof BccSummaryRecord bcc) {
            return (bcc.definition() != null) ? bcc.definition().content() : null;
        }
        if (object instanceof BccpSummaryRecord bccp) {
            return (bccp.definition() != null) ? bccp.definition().content() : null;
        }
        if (object instanceof DtSummaryRecord dt) {
            return (dt.definition() != null) ? dt.definition().content() : null;
        }
        return null;
    }

    private String firstNonBlank(String... values) {
        for (String value : values) {
            if (StringUtils.hasLength(value)) {
                return value;
            }
        }
        return null;
    }

    private static final class ObjectSchemaBuilder {
        private final List<Map<String, Object>> compositions = new ArrayList<>();
        private final LinkedHashMap<String, Object> properties = new LinkedHashMap<>();
        private final LinkedHashSet<String> required = new LinkedHashSet<>();
        private boolean additionalProperties;

        void addComposition(Map<String, Object> schema) {
            if (schema != null && !schema.isEmpty()) {
                compositions.add(schema);
            }
        }

        List<Map<String, Object>> getCompositions() {
            return new ArrayList<>(compositions);
        }

        void addProperty(String propertyName, Map<String, Object> schema, boolean requiredIndicator) {
            properties.put(propertyName, schema);
            if (requiredIndicator) {
                required.add(propertyName);
            }
        }

        LinkedHashMap<String, Object> toLocalSchema() {
            if (!additionalProperties && properties.isEmpty()) {
                return new LinkedHashMap<>();
            }
            return buildObjectSchema();
        }

        LinkedHashMap<String, Object> toRootSchema() {
            return buildObjectSchema();
        }

        private LinkedHashMap<String, Object> buildObjectSchema() {
            LinkedHashMap<String, Object> schema = new LinkedHashMap<>();
            schema.put("type", "object");
            if (!properties.isEmpty()) {
                schema.put("properties", properties);
            }
            if (!required.isEmpty()) {
                schema.put("required", new ArrayList<>(required));
            }
            return schema;
        }
    }
}
