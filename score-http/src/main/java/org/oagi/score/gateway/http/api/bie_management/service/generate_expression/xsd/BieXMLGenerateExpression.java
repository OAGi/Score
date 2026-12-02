package org.oagi.score.gateway.http.api.bie_management.service.generate_expression.xsd;

import org.oagi.score.gateway.http.common.util.TempFiles;
import jakarta.annotation.Nullable;
import org.jdom2.*;
import org.jdom2.filter.Filters;
import org.jdom2.input.SAXBuilder;
import org.jdom2.output.Format;
import org.jdom2.output.XMLOutputter;
import org.oagi.score.gateway.http.api.agency_id_management.model.AgencyIdListSummaryRecord;
import org.oagi.score.gateway.http.api.agency_id_management.model.AgencyIdListValueSummaryRecord;
import org.oagi.score.gateway.http.api.bie_management.model.BIE;
import org.oagi.score.gateway.http.api.bie_management.model.Facet;
import org.oagi.score.gateway.http.api.bie_management.model.TopLevelAsbiepId;
import org.oagi.score.gateway.http.api.bie_management.model.TopLevelAsbiepSummaryRecord;
import org.oagi.score.gateway.http.api.bie_management.model.abie.AbieSummaryRecord;
import org.oagi.score.gateway.http.api.bie_management.model.asbie.AsbieSummaryRecord;
import org.oagi.score.gateway.http.api.bie_management.model.asbiep.AsbiepSummaryRecord;
import org.oagi.score.gateway.http.api.bie_management.model.bbie.BbieSummaryRecord;
import org.oagi.score.gateway.http.api.bie_management.model.bbie_sc.BbieScSummaryRecord;
import org.oagi.score.gateway.http.api.bie_management.model.bbiep.BbiepSummaryRecord;
import org.oagi.score.gateway.http.api.bie_management.model.bie_package.BiePackageSummaryRecord;
import org.oagi.score.gateway.http.api.bie_management.model.expression.GenerateExpressionOption;
import org.oagi.score.gateway.http.api.bie_management.service.generate_expression.BieGenerateExpression;
import org.oagi.score.gateway.http.api.bie_management.service.generate_expression.GenerationContext;
import org.oagi.score.gateway.http.api.bie_management.service.generate_expression.Helper;
import org.oagi.score.gateway.http.api.bie_management.service.generate_expression.SharedComponentRegistry;
import org.oagi.score.gateway.http.api.cc_management.model.CcType;
import org.oagi.score.gateway.http.api.cc_management.model.CoreComponent;
import org.oagi.score.gateway.http.api.cc_management.model.Definition;
import org.oagi.score.gateway.http.api.cc_management.model.acc.AccSummaryRecord;
import org.oagi.score.gateway.http.api.cc_management.model.acc.OagisComponentType;
import org.oagi.score.gateway.http.api.cc_management.model.ascc.AsccSummaryRecord;
import org.oagi.score.gateway.http.api.cc_management.model.asccp.AsccpSummaryRecord;
import org.oagi.score.gateway.http.api.cc_management.model.bcc.BccSummaryRecord;
import org.oagi.score.gateway.http.api.cc_management.model.bcc.EntityType;
import org.oagi.score.gateway.http.api.cc_management.model.bccp.BccpSummaryRecord;
import org.oagi.score.gateway.http.api.cc_management.model.dt.DtAwdPriSummaryRecord;
import org.oagi.score.gateway.http.api.cc_management.model.dt.DtSummaryRecord;
import org.oagi.score.gateway.http.api.cc_management.model.dt_sc.DtScAwdPriSummaryRecord;
import org.oagi.score.gateway.http.api.cc_management.model.dt_sc.DtScSummaryRecord;
import org.oagi.score.gateway.http.api.code_list_management.model.CodeListSummaryRecord;
import org.oagi.score.gateway.http.api.code_list_management.model.CodeListValueSummaryRecord;
import org.oagi.score.gateway.http.api.context_management.business_context.model.BusinessContextSummaryRecord;
import org.oagi.score.gateway.http.api.context_management.context_category.model.ContextCategorySummaryRecord;
import org.oagi.score.gateway.http.api.context_management.context_scheme.model.ContextSchemeSummaryRecord;
import org.oagi.score.gateway.http.api.context_management.context_scheme.model.ContextSchemeValueSummaryRecord;
import org.oagi.score.gateway.http.api.namespace_management.model.NamespaceId;
import org.oagi.score.gateway.http.api.namespace_management.model.NamespaceSummaryRecord;
import org.oagi.score.gateway.http.api.xbt_management.model.XbtSummaryRecord;
import org.oagi.score.gateway.http.common.model.ScoreUser;
import org.oagi.score.gateway.http.common.util.ScoreGuidUtils;
import org.oagi.score.gateway.http.common.util.Utility;
import org.oagi.score.gateway.http.common.util.XmlNameSanitizer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Scope;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.io.*;
import java.util.*;
import java.util.function.Function;
import java.util.function.BiFunction;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;

import static org.oagi.score.gateway.http.api.bie_management.service.generate_expression.Helper.hasAnyValuesInFacets;
import static org.oagi.score.gateway.http.api.bie_management.service.generate_expression.Helper.toName;
import static org.oagi.score.gateway.http.common.util.StringUtils.hasLength;
import static org.oagi.score.gateway.http.common.util.Utility.toZuluTimeString;
import static org.springframework.beans.factory.config.ConfigurableBeanFactory.SCOPE_PROTOTYPE;

@Component
@Scope(SCOPE_PROTOTYPE)
public class BieXMLGenerateExpression implements BieGenerateExpression, InitializingBean {

    private static final org.jdom2.Namespace XSD_NAMESPACE = org.jdom2.Namespace.getNamespace("xsd", "http://www.w3.org/2001/XMLSchema");
    private static final String ID_ATTRIBUTE_PREFIX = "_";
    private final Logger logger = LoggerFactory.getLogger(getClass());

    private static final Format OUTPUT_FORMAT = Format.getPrettyFormat().setIndent("\t");

    // The schema is written while it is generated: only the elements in progress are kept in memory.
    private StreamingSchemaWriter body;
    private Element schemaNode;
    private Element rootElementNode;

    private GenerateExpressionOption option;

    private final Map<String, Element> processedElements = new HashMap();
    // Prevent duplicate <xsd:include schemaLocation="...">.
    private final Set<String> includedSchemaLocations = new LinkedHashSet<>();
    // Prevent duplicate <xsd:import namespace="..." schemaLocation="...">.
    private final Set<String> importedSchemaLocations = new LinkedHashSet<>();
    // Stable namespace prefix per referenced top-level ASBIEP to avoid prefix drift in one document.
    private final Map<TopLevelAsbiepId, String> topLevelNamespacePrefixes = new HashMap<>();
    // The target namespace of the current document; its prefix qualifies the references to its own global types.
    private Namespace schemaTargetNamespace;
    // The global components that this document declares, to be moved into common files if its files share them.
    private final Map<String, CommonComponents.Declaration> declarations = new LinkedHashMap<>();
    // The names of the global types of this document, for the generation without a request-wide registry.
    private TypeNames typeNames = new TypeNames();

    @Autowired
    private ApplicationContext applicationContext;

    private GenerationContext generationContext;

    @Override
    public void afterPropertiesSet() {
        this.processedElements.clear();
        this.includedSchemaLocations.clear();
        this.importedSchemaLocations.clear();
        this.topLevelNamespacePrefixes.clear();
        this.declarations.clear();
        this.typeNames = new TypeNames();
        this.body = null;
        this.schemaNode = null;
        this.schemaTargetNamespace = null;
    }

    /**
     * Qualifies the name of a global type declared in this document's target namespace.
     * A target namespace with an empty prefix is the default namespace, so the name stays unqualified.
     */
    private String qualified(String localName) {
        if (schemaTargetNamespace == null || !hasLength(schemaTargetNamespace.getPrefix())
                || !hasLength(localName) || localName.indexOf(':') >= 0) {
            return localName;
        }
        return schemaTargetNamespace.getPrefix() + ":" + localName;
    }

    /**
     * The type name of an XBT: only an XBT with a schema definition is declared in the schema,
     * the others are XML Schema built-in types.
     */
    private String xbtTypeRef(XbtSummaryRecord xbt) {
        return hasLength(xbt.schemaDefinition()) ? qualified(xbt.builtInType()) : xbt.builtInType();
    }

    /**
     * Adds the global component to this document, once, and records it to move it into a common file
     * if the other files joined to this document declare it too.
     */
    private Element declareGlobalComponent(CommonComponents.Kind kind, String key, Supplier<Element> factory) {
        Element processed = processedElements.get(key);
        if (processed != null) {
            return processed;
        }
        Element created = factory.get();
        schemaNode.addContent(created);
        processedElements.put(key, created);
        declarations.put(key, new CommonComponents.Declaration(kind, key, created));
        return created;
    }

    private Namespace getNamespace(GenerationContext generationContext, NamespaceId namespaceId) {
        NamespaceSummaryRecord namespaceSummary = generationContext.findNamespace(namespaceId);
        if (namespaceSummary == null) {
            return null;
        }
        return org.jdom2.Namespace.getNamespace(namespaceSummary.prefix(), namespaceSummary.uri());
    }

    private Element generateSchema(Namespace targetNamespace) {
        Element schemaNode = newElement("schema");
        schemaNode.addNamespaceDeclaration(targetNamespace);
        schemaNode.addNamespaceDeclaration(org.jdom2.Namespace.getNamespace("xml", "http://www.w3.org/XML/1998/namespace"));
        schemaNode.setAttribute("targetNamespace", targetNamespace.getURI());
        schemaNode.setAttribute("elementFormDefault", "qualified");
        schemaNode.setAttribute("attributeFormDefault", "unqualified");
        try {
            this.body = new StreamingSchemaWriter(schemaNode, OUTPUT_FORMAT);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        this.schemaTargetNamespace = targetNamespace;
        return schemaNode;
    }

    private Element newElement(String localName) {
        return new Element(localName, XSD_NAMESPACE);
    }

    @Override
    public GenerationContext generateContext(ScoreUser requester, List<TopLevelAsbiepSummaryRecord> topLevelAsbieps, GenerateExpressionOption option) {
        return applicationContext.getBean(GenerationContext.class, requester, topLevelAsbieps);
    }

    @Override
    public void reset() {
        this.afterPropertiesSet();
    }

    @Override
    public void generate(ScoreUser requester, TopLevelAsbiepSummaryRecord topLevelAsbiep,
                         GenerationContext generationContext,
                         GenerateExpressionOption option) {
        this.generationContext = generationContext;
        this.option = option;

        generateTopLevelAsbiep(topLevelAsbiep);
    }

    @Override
    public File asFile(String filename) throws IOException {
        File tempFile = TempFiles.newFile(filename + ".xsd");

        if (body != null) {
            body.assemble(tempFile);
        } else {
            output(new Document(), tempFile);
        }

        logger.info("XML Schema is generated: " + tempFile);

        SharedComponentRegistry sharedComponentRegistry =
                (generationContext != null) ? generationContext.getSharedComponentRegistry() : null;
        if (sharedComponentRegistry != null && schemaNode != null) {
            sharedComponentRegistry.sharedComponents(CommonComponents.class,
                            () -> new CommonComponents(sharedComponentRegistry::sharedFilename),
                            commonComponents -> {
                                try {
                                    return commonComponents.asFiles();
                                } catch (IOException e) {
                                    throw new UncheckedIOException(e);
                                }
                            })
                    .register(new CommonComponents.GeneratedFile(tempFile, body, schemaNode,
                            schemaNode.getAttributeValue("targetNamespace"),
                            (schemaTargetNamespace != null) ? schemaTargetNamespace.getPrefix() : "",
                            new LinkedHashSet<>(includedSchemaLocations), new ArrayList<>(declarations.values())));
        } else if (body != null) {
            body.dispose();
        }

        return tempFile;
    }

    private static void output(Document document, File file) throws IOException {
        XMLOutputter outputter = new XMLOutputter(OUTPUT_FORMAT);
        try (OutputStream outputStream = new BufferedOutputStream(new FileOutputStream(file))) {
            outputter.output(document, outputStream);
            outputStream.flush();
        }
    }

    private void generateTopLevelAsbiep(TopLevelAsbiepSummaryRecord topLevelAsbiep) {
        AsbiepSummaryRecord asbiep = generationContext.findASBIEP(topLevelAsbiep.asbiepId(), topLevelAsbiep);
        AsccpSummaryRecord asccp = generationContext.getAsccp(asbiep.basedAsccpManifestId());
        Namespace declaredNamespace = getNamespace(generationContext, asccp.namespaceId());
        Namespace targetNamespace = resolveSchemaNamespace(declaredNamespace);
        boolean referencedSchemaFile = isReferencedSchemaFile(topLevelAsbiep.topLevelAsbiepId());

        if (this.schemaNode == null) {
            this.schemaNode = generateSchema(targetNamespace);
        } else {
            String schemaTargetNamespaceValue = this.schemaNode.getAttributeValue("targetNamespace");
            if (!targetNamespace.getURI().equals(schemaTargetNamespaceValue)) {
                throw new IllegalArgumentException("The schema has a different target namespace: " + schemaTargetNamespaceValue);
            }
        }

        generationContext.referenceCounter().increase(asbiep);
        try {
            logger.debug("Generating Top Level ABIE w/ given ASBIEP Id: " + asbiep.asbiepId());

            if (isProcessed(asbiep)) {
                // The top-level element is written already: it cannot take another content.
                logger.warn("The top-level ASBIEP is generated already: " + asbiep.asbiepId());
                return;
            }
            rootElementNode = generateTopLevelASBIEP(asbiep, topLevelAsbiep);
            // Issue #1615 & #1617
            // The annotation is complete before the content, which is written as soon as it is finished.
            attachBiePackageAttributes(rootElementNode, topLevelAsbiep, this.option.getBiePackage());

            AbieSummaryRecord abie = generationContext.queryTargetABIE(asbiep);
            Element rootSeqNode;
            if (isSeparateFileReferencesForReusedSchemasEnabled() && referencedSchemaFile) {
                // Referenced schemas should expose a reusable named global type and bind the root
                // element by type. This keeps dependent schemas using type-based references.
                String topLevelTypeName = resolveUniqueTopLevelGlobalTypeName(
                        asccp, topLevelAsbiep.topLevelAsbiepId());
                rootElementNode.setAttribute("type",
                        resolveTypeQName(targetNamespace, topLevelAsbiep.topLevelAsbiepId(), topLevelTypeName));
                body.emit(rootElementNode);
                rootSeqNode = generateGlobalABIEType(abie, topLevelTypeName);
                generateBIEs(abie, rootSeqNode);
                finishABIE(rootSeqNode);
            } else {
                body.enter(rootElementNode);
                rootSeqNode = generateABIE(abie, rootElementNode);
                generateBIEs(abie, rootSeqNode);
                finishABIE(rootSeqNode);
                body.exit(rootElementNode);
            }
        } finally {
            generationContext.referenceCounter().decrease(asbiep);
        }
    }

    private String key(BIE bie) {
        return bie.getClass().getSimpleName() + ID_ATTRIBUTE_PREFIX + bie.getGuid();
    }

    private String key(XbtSummaryRecord xbt) {
        return "XBT" + xbt.name();
    }

    private String key(CodeListSummaryRecord codeList) {
        // The same code list has a manifest in each release, but the type is named after the code list, not after
        // the manifest. So the type is identified by its name and its values: the code lists of two manifests that
        // make the same type are one declaration, and a code list of the same name with other values is not.
        AgencyIdListValueSummaryRecord agencyIdListValue =
                generationContext.findAgencyIdListValue(codeList.agencyIdListValueManifestId());
        List<String> values = generationContext.getCodeListValues(codeList).stream()
                .map(CodeListValueSummaryRecord::value).toList();
        return "CodeList" + ID_ATTRIBUTE_PREFIX + baseCodeListTypeName(codeList, agencyIdListValue)
                + ID_ATTRIBUTE_PREFIX + values.hashCode();
    }

    private String key(AgencyIdListSummaryRecord agencyIdList) {
        AgencyIdListValueSummaryRecord agencyIdListValue =
                generationContext.findAgencyIdListValue(agencyIdList.agencyIdListValueManifestId());
        List<String> values = generationContext
                .findAgencyIdListValueByAgencyIdListManifestId(agencyIdList.agencyIdListManifestId()).stream()
                .map(AgencyIdListValueSummaryRecord::value).toList();
        return "AgencyIdList" + ID_ATTRIBUTE_PREFIX + baseAgencyListTypeName(agencyIdList, agencyIdListValue)
                + ID_ATTRIBUTE_PREFIX + values.hashCode();
    }

    private boolean isProcessed(BIE bie) {
        return processedElements.containsKey(key(bie));
    }

    private Element getProcessedElement(BIE bie) {
        return processedElements.get(key(bie));
    }

    private Element setProcessedElement(BIE bie, Element element) {
        processedElements.put(key(bie), element);
        return element;
    }

    private void attachBiePackageAttributes(Element node, TopLevelAsbiepSummaryRecord topLevelAsbiep, BiePackageSummaryRecord biePackage) {
        List<Element> appinfoList = new ArrayList<>();
        if (biePackage != null) {
            if (hasLength(biePackage.name())) {
                appinfoList.add(makeAppInfo("Package Name", true, biePackage.name(), "token"));
            }
            if (hasLength(biePackage.versionId())) {
                appinfoList.add(makeAppInfo("Package Version ID", true, biePackage.versionId(), "token"));
            }
            if (hasLength(biePackage.versionName())) {
                appinfoList.add(makeAppInfo("Package Version Name", true, biePackage.versionName(), "token"));
            }
            if (hasLength(biePackage.description())) {
                appinfoList.add(makeAppInfo("Package Description", true, biePackage.description(), "token"));
            }
        }
        if (hasLength(topLevelAsbiep.version())) {
            appinfoList.add(makeAppInfo("Version ID", true, topLevelAsbiep.version(), "normalizedString"));
        }

        if (!appinfoList.isEmpty()) {
            Element annotation = node.getChild("annotation", XSD_NAMESPACE);
            if (annotation == null) {
                annotation = newElement("annotation");
                node.addContent(0, annotation);
            }

            int index = 0;
            Element documentation = newElement("documentation");
            if (biePackage != null) {
                documentation.setText("Below are 'appinfo' elements containing BIE package information in beta format.");
            } else {
                documentation.setText("Below is the 'appinfo' element containing BIE version information in beta format.");
            }
            annotation.addContent(index++, documentation);

            for (Element appinfo : appinfoList) {
                annotation.addContent(index++, appinfo);
            }
        }
    }

    private Element makeAppInfo(String name, boolean isRequired, String fixedValue, String type) {
        Element appinfo = newElement("appinfo");
        appinfo.setText(name + " = " + fixedValue);
        return appinfo;
    }

    private void setDefinition(Element node, String contextDefinition, @Nullable Namespace namespace) {
        if (!option.isBieDefinition()) {
            return;
        }

        String definition = contextDefinition;
        if (!StringUtils.hasLength(definition)) {
            return;
        }

        Element annotation = node.getChild("annotation", XSD_NAMESPACE);
        if (annotation == null) {
            annotation = newElement("annotation");
            node.addContent(0, annotation);
        }

        Element documentation = newElement("documentation");
        if (namespace != null) {
            documentation.setAttribute("source", namespace.getURI());
        }
        documentation.setText(definition);

        annotation.addContent(documentation);
    }

    private void setBusinessContext(Element node, TopLevelAsbiepSummaryRecord topLevelAsbiep) {
        if (!option.isBusinessContext()) {
            return;
        }

        AsbiepSummaryRecord asbiep = generationContext.findASBIEP(topLevelAsbiep.asbiepId(), topLevelAsbiep);
        AsccpSummaryRecord asccp = generationContext.getAsccp(asbiep.basedAsccpManifestId());
        Namespace namespace = getNamespace(generationContext, asccp.namespaceId());

        Element annotation = node.getChild("annotation", XSD_NAMESPACE);
        if (annotation == null) {
            annotation = newElement("annotation");
            node.addContent(0, annotation);
        }

        Element documentation = newElement("documentation");
        annotation.addContent(documentation);
        List<BusinessContextSummaryRecord> bizCtxList = generationContext.findBusinessContexts(topLevelAsbiep);

        for (BusinessContextSummaryRecord bizCtx : bizCtxList) {
            Element ccts_BusinessContext = new Element("ccts_BusinessContext", namespace);
            documentation.addContent(ccts_BusinessContext);

            Element ccts_BusinessContextGUID = new Element("ccts_GUID", namespace);
            ccts_BusinessContext.addContent(ccts_BusinessContextGUID);
            ccts_BusinessContextGUID.setText(bizCtx.guid().value());

            Element ccts_BusinessContextName = new Element("ccts_Name", namespace);
            ccts_BusinessContext.addContent(ccts_BusinessContextName);
            ccts_BusinessContextName.setText(bizCtx.name());

            List<ContextSchemeValueSummaryRecord> contextSchemeValues = generationContext.findContextSchemeValue(bizCtx);
            for (ContextSchemeValueSummaryRecord contextSchemeValue : contextSchemeValues) {
                Element ccts_ContextValue = new Element("ccts_ContextValue", namespace);
                ccts_BusinessContext.addContent(ccts_ContextValue);

                Element ccts_ContextSchemeValueGUID = new Element("ccts_GUID", namespace);
                ccts_ContextValue.addContent(ccts_ContextSchemeValueGUID);
                ccts_ContextSchemeValueGUID.setText(contextSchemeValue.guid().value());

                Element ccts_ContextSchemeValue = new Element("ccts_Value", namespace);
                ccts_ContextValue.addContent(ccts_ContextSchemeValue);
                ccts_ContextSchemeValue.setText(contextSchemeValue.value());

                Element ccts_ContextSchemeValueMeaning = new Element("ccts_Meaning", namespace);
                ccts_ContextValue.addContent(ccts_ContextSchemeValueMeaning);
                ccts_ContextSchemeValueMeaning.setText(contextSchemeValue.meaning());

                ContextSchemeSummaryRecord contextScheme = generationContext.findContextScheme(contextSchemeValue.contextSchemeId());

                Element ccts_ClassificationScheme = new Element("ccts_ClassificationScheme", namespace);
                ccts_ContextValue.addContent(ccts_ClassificationScheme);

                Element ccts_ClassificationSchemeGUID = new Element("ccts_GUID", namespace);
                ccts_ClassificationScheme.addContent(ccts_ClassificationSchemeGUID);
                ccts_ClassificationSchemeGUID.setText(contextScheme.guid().value());

                {
                    ContextCategorySummaryRecord contextCategory = generationContext.findContextCategory(contextScheme.contextCategory().contextCategoryId());

                    Element ccts_ContextCategory = new Element("ccts_ContextCategory", namespace);
                    ccts_ClassificationScheme.addContent(ccts_ContextCategory);

                    Element ccts_ContextCategoryGUID = new Element("ccts_GUID", namespace);
                    ccts_ContextCategory.addContent(ccts_ContextCategoryGUID);
                    ccts_ContextCategoryGUID.setText(contextCategory.guid().value());

                    Element ccts_ContextCategoryName = new Element("ccts_Name", namespace);
                    ccts_ContextCategory.addContent(ccts_ContextCategoryName);
                    ccts_ContextCategoryName.setText(contextCategory.name());

                    Element ccts_ContextCategoryDefinition = new Element("ccts_Definition", namespace);
                    ccts_ContextCategory.addContent(ccts_ContextCategoryDefinition);
                    ccts_ContextCategoryDefinition.setText(contextCategory.description());
                }

                Element ccts_ClassificationSchemeId = new Element("ccts_ID", namespace);
                ccts_ClassificationScheme.addContent(ccts_ClassificationSchemeId);
                ccts_ClassificationSchemeId.setText(contextScheme.schemeId());

                Element ccts_ClassificationSchemeName = new Element("ccts_Name", namespace);
                ccts_ClassificationScheme.addContent(ccts_ClassificationSchemeName);
                ccts_ClassificationSchemeName.setText(contextScheme.schemeName());

                Element ccts_ClassificationSchemeAgencyID = new Element("ccts_AgencyID", namespace);
                ccts_ClassificationScheme.addContent(ccts_ClassificationSchemeAgencyID);
                ccts_ClassificationSchemeAgencyID.setText(contextScheme.schemeAgencyId());

                Element ccts_ClassificationSchemeVersionID = new Element("ccts_VersionID", namespace);
                ccts_ClassificationScheme.addContent(ccts_ClassificationSchemeVersionID);
                ccts_ClassificationSchemeVersionID.setText(contextScheme.schemeVersionId());

                Element ccts_ClassificationSchemeDefinition = new Element("ccts_Definition", namespace);
                ccts_ClassificationScheme.addContent(ccts_ClassificationSchemeDefinition);
                ccts_ClassificationSchemeDefinition.setText(contextScheme.description());
            }
        }
    }

    private AbstractBIEDocumentation getBIEDocumentation(BIE bie, CoreComponent cc) {
        if (bie instanceof AbieSummaryRecord && cc instanceof AccSummaryRecord) {
            AbieSummaryRecord abie = (AbieSummaryRecord) bie;
            TopLevelAsbiepSummaryRecord topLevelAsbiep = generationContext.findTopLevelAsbiep(abie.ownerTopLevelAsbiepId());
            return new ABIEDocumentation(
                    topLevelAsbiep, abie,
                    (AccSummaryRecord) cc);
        }

        if (bie instanceof AsbieSummaryRecord && cc instanceof AsccSummaryRecord) {
            return new ASBIEDocumentation(
                    (AsbieSummaryRecord) bie, (AsccSummaryRecord) cc,
                    generationContext.getAcc(((AsccSummaryRecord) cc).fromAccManifestId()));
        }

        if (bie instanceof AsbiepSummaryRecord && cc instanceof AsccpSummaryRecord) {
            return new ASBIEPDocumentation(
                    (AsbiepSummaryRecord) bie,
                    (AsccpSummaryRecord) cc);
        }

        if (bie instanceof BbieSummaryRecord && cc instanceof BccSummaryRecord) {
            return new BBIEDocumentation(
                    (BbieSummaryRecord) bie, (BccSummaryRecord) cc,
                    generationContext.getAcc(((BccSummaryRecord) cc).fromAccManifestId()));
        }

        if (bie instanceof BbiepSummaryRecord && cc instanceof BccpSummaryRecord) {
            return new BBIEPDocumentation(
                    (BbiepSummaryRecord) bie,
                    (BccpSummaryRecord) cc);
        }

        throw new IllegalArgumentException();
    }

    private void setOptionalDocumentation(Element node, BIE bie, CoreComponent cc) {
        AbstractBIEDocumentation bieDocumentation = getBIEDocumentation(bie, cc);
        setOptionalDocumentation(node, bieDocumentation);
    }

    private void setOptionalDocumentation(Element node, AbstractBIEDocumentation bieDocumentation) {
        boolean bieCctsMetaData = option.isBieCctsMetaData();
        boolean bieOagiScoreMetaData = option.isBieOagiScoreMetaData();
        boolean basedCcMetaData = option.isBasedCcMetaData();

        if (!bieCctsMetaData && !basedCcMetaData && !bieOagiScoreMetaData) {
            return;
        }

        Element annotation = node.getChild("annotation", XSD_NAMESPACE);
        if (annotation == null) {
            annotation = newElement("annotation");
            node.addContent(0, annotation);
        }

        Element documentation = null;
        for (Element child : annotation.getChildren("documentation", XSD_NAMESPACE)) {
            if (child.getAttribute("source") == null) {
                documentation = child;
                break;
            }
        }

        if (documentation == null) {
            documentation = newElement("documentation");
            annotation.addContent(documentation);
        }

        Namespace namespace = getNamespace(generationContext, bieDocumentation.getNamespaceId());

        if (bieCctsMetaData) {
            String entityTypeCode = bieDocumentation.getEntityTypeCode();
            Element ccts_BIEEntityTypeCode = new Element("ccts_BIEEntityTypeCode", namespace.getURI());
            documentation.addContent(ccts_BIEEntityTypeCode);
            ccts_BIEEntityTypeCode.setText(entityTypeCode);

            String dictionaryEntryName = bieDocumentation.getDictionaryEntryName();
            if (StringUtils.hasLength(dictionaryEntryName)) {
                Element ccts_DictionaryEntryName = new Element("ccts_DictionaryEntryName", namespace.getURI());
                documentation.addContent(ccts_DictionaryEntryName);
                ccts_DictionaryEntryName.setText(dictionaryEntryName);
            }

            if (option.isIncludeCctsDefinitionTag()) {
                for (Definition definition : bieDocumentation.getDefinitions()) {
                    if (StringUtils.hasLength(definition.content())) {
                        Element ccts_Definition = new Element("ccts_Definition", namespace.getURI());
                        documentation.addContent(ccts_Definition);
                        ccts_Definition.setText(definition.content());

                        if (StringUtils.hasLength(definition.source())) {
                            ccts_Definition.setAttribute("source", definition.source());
                        }
                    }
                }
            }

            String objectClassTermName = bieDocumentation.getObjectClassTermName();
            if (StringUtils.hasLength(objectClassTermName)) {
                Element ccts_ObjectClassTermName = new Element("ccts_ObjectClassTermName", namespace.getURI());
                documentation.addContent(ccts_ObjectClassTermName);
                ccts_ObjectClassTermName.setText(objectClassTermName);
            }

            String propertyTermName = bieDocumentation.getPropertyTermName();
            if (StringUtils.hasLength(propertyTermName)) {
                Element ccts_PropertyTermName = new Element("ccts_PropertyTermName", namespace.getURI());
                documentation.addContent(ccts_PropertyTermName);
                ccts_PropertyTermName.setText(propertyTermName);
            }

            String representationTermName = bieDocumentation.getRepresentationTermName();
            if (StringUtils.hasLength(representationTermName)) {
                Element ccts_RepresentationTermName = new Element("ccts_RepresentationTermName", namespace.getURI());
                documentation.addContent(ccts_RepresentationTermName);
                ccts_RepresentationTermName.setText(representationTermName);
            }

            String dataTypeTermName = bieDocumentation.getDataTypeTermName();
            if (StringUtils.hasLength(dataTypeTermName)) {
                Element ccts_DataTypeTermName = new Element("ccts_DataTypeTermName", namespace.getURI());
                documentation.addContent(ccts_DataTypeTermName);
                ccts_DataTypeTermName.setText(dataTypeTermName);
            }

            String businessTerm = bieDocumentation.getBusinessTerm();
            if (StringUtils.hasLength(businessTerm)) {
                Element ccts_BusinessTerm = new Element("ccts_BusinessTerm", namespace.getURI());
                documentation.addContent(ccts_BusinessTerm);
                ccts_BusinessTerm.setText(businessTerm);
            }
        }

        if (bieOagiScoreMetaData) {
            String releaseNumber = bieDocumentation.getReleaseNumber();
            if (StringUtils.hasLength(releaseNumber)) {
                Element srt_BasedStandardReleaseNumber = new Element("srt_BasedStandardReleaseNumber", namespace.getURI());
                documentation.addContent(srt_BasedStandardReleaseNumber);
                srt_BasedStandardReleaseNumber.setText(releaseNumber);
            }

            String version = bieDocumentation.getVersion();
            if (StringUtils.hasLength(version)) {
                Element srt_Version = new Element("srt_Version", namespace.getURI());
                documentation.addContent(srt_Version);
                srt_Version.setText(version);
            }

            String stateCode = bieDocumentation.getStateCode();
            if (StringUtils.hasLength(stateCode)) {
                Element srt_StateCode = new Element("srt_StateCode", namespace.getURI());
                documentation.addContent(srt_StateCode);
                srt_StateCode.setText(stateCode);
            }

            String status = bieDocumentation.getStatus();
            if (StringUtils.hasLength(status)) {
                Element srt_Status = new Element("srt_Status", namespace.getURI());
                documentation.addContent(srt_Status);
                srt_Status.setText(status);
            }

            String remark = bieDocumentation.getRemark();
            if (StringUtils.hasLength(remark)) {
                Element srt_Remark = new Element("srt_Remark", namespace.getURI());
                documentation.addContent(srt_Remark);
                srt_Remark.setText(remark);
            }

            if (option.isIncludeWhoColumns()) {
                String ownerUserName = bieDocumentation.getOwnerUserName();
                if (StringUtils.hasLength(ownerUserName) &&
                        documentation.getChild("srt_OwnerUserName", Namespace.getNamespace(namespace.getURI())) == null) {
                    Element srt_OwnerUserName = new Element("srt_OwnerUserName", namespace.getURI());
                    documentation.addContent(srt_OwnerUserName);
                    srt_OwnerUserName.setText(ownerUserName);
                }

                String createdUserName = bieDocumentation.getCreatedUserName();
                if (StringUtils.hasLength(createdUserName) &&
                        documentation.getChild("srt_CreatedByUserName", Namespace.getNamespace(namespace.getURI())) == null) {
                    Element srt_CreatedByUserName = new Element("srt_CreatedByUserName", namespace.getURI());
                    documentation.addContent(srt_CreatedByUserName);
                    srt_CreatedByUserName.setText(createdUserName);
                }

                String lastUpdatedUserName = bieDocumentation.getLastUpdatedUserName();
                if (StringUtils.hasLength(lastUpdatedUserName) &&
                        documentation.getChild("srt_LastUpdatedByUserName", Namespace.getNamespace(namespace.getURI())) == null) {
                    Element srt_LastUpdatedByUserName = new Element("srt_LastUpdatedByUserName", namespace.getURI());
                    documentation.addContent(srt_LastUpdatedByUserName);
                    srt_LastUpdatedByUserName.setText(lastUpdatedUserName);
                }

                Date creationTimestamp = bieDocumentation.getCreationTimestamp();
                if (creationTimestamp != null &&
                        documentation.getChild("srt_CreationTimestamp", Namespace.getNamespace(namespace.getURI())) == null) {
                    Element srt_CreationTimestamp = new Element("srt_CreationTimestamp", namespace.getURI());
                    documentation.addContent(srt_CreationTimestamp);
                    srt_CreationTimestamp.setText(toZuluTimeString(creationTimestamp));
                }

                Date lastUpdatedTimestamp = bieDocumentation.getLastUpdatedTimestamp();
                if (lastUpdatedTimestamp != null &&
                        documentation.getChild("srt_LastUpdateTimestamp", Namespace.getNamespace(namespace.getURI())) == null) {
                    Element srt_LastUpdateTimestamp = new Element("srt_LastUpdateTimestamp", namespace.getURI());
                    documentation.addContent(srt_LastUpdateTimestamp);
                    srt_LastUpdateTimestamp.setText(toZuluTimeString(lastUpdatedTimestamp));
                }
            }
        }

        if (basedCcMetaData) {
            CcType ccType = bieDocumentation.ccType();

            String guid = bieDocumentation.guid();
            Element ccts_Based_GUID = new Element("ccts_Based" + ccType + "_GUID", namespace.getURI());
            documentation.addContent(ccts_Based_GUID);
            ccts_Based_GUID.setText(guid);

            int revisionNumber = bieDocumentation.getRevisionNumber();
            Element ccts_BasedRevisionNumber = new Element("ccts_Based" + ccType + "RevisionNumber", namespace.getURI());
            documentation.addContent(ccts_BasedRevisionNumber);
            ccts_BasedRevisionNumber.setText(Integer.toString(revisionNumber));

            for (Definition definition : bieDocumentation.getCoreComponentDefinitions()) {
                if (StringUtils.hasLength(definition.content())) {
                    Element ccts_BasedDefinition = new Element("ccts_Based" + ccType + "Definition", namespace.getURI());
                    documentation.addContent(ccts_BasedDefinition);
                    ccts_BasedDefinition.setText(definition.content());

                    if (StringUtils.hasLength(definition.source())) {
                        ccts_BasedDefinition.setAttribute("source", definition.source());
                    }
                }
            }
        }
    }

    public Element generateTopLevelASBIEP(AsbiepSummaryRecord asbiep, TopLevelAsbiepSummaryRecord topLevelAsbiep) {
        if (isProcessed(asbiep)) {
            return getProcessedElement(asbiep);
        }

        AsccpSummaryRecord asccp = generationContext.queryBasedASCCP(asbiep);
        Namespace declaredNamespace = getNamespace(generationContext, asccp.namespaceId());
        Namespace schemaNamespace = resolveSchemaNamespace(declaredNamespace);
        this.schemaNode.setAttribute("targetNamespace", schemaNamespace.getURI());
        this.schemaNode.addNamespaceDeclaration(schemaNamespace);
        Element rootEleNode = newElement("element");
        schemaNode.addContent(rootEleNode);

        rootEleNode.setAttribute("name", resolveTopLevelElementName(asccp, topLevelAsbiep.topLevelAsbiepId()));
        if (option.isBieGuid()) {
            rootEleNode.setAttribute("id", ID_ATTRIBUTE_PREFIX + asbiep.getGuid());
        }

        setDefinition(rootEleNode, asbiep.definition(), schemaNamespace);
        setBusinessContext(rootEleNode, topLevelAsbiep);
        setOptionalDocumentation(rootEleNode,
                new ASBIEPDocumentation(asbiep, asccp, topLevelAsbiep));

        setProcessedElement(asbiep, rootEleNode);

        return rootEleNode;
    }

    private Element generateABIE(AbieSummaryRecord abie, Element parentNode) {
        Element complexType = newElement("complexType");
        if (option.isBieGuid()) {
            complexType.setAttribute("id", ID_ATTRIBUTE_PREFIX + abie.getGuid());
        }
        parentNode.addContent(complexType);

        AccSummaryRecord acc = generationContext.queryBasedACC(abie);
        setDefinition(complexType, abie.definition(), getNamespace(generationContext, acc.namespaceId()));
        setOptionalDocumentation(complexType, abie, acc);

        Element element;
        if (OagisComponentType.Choice == acc.componentType()) {
            element = newElement("choice");
            complexType.addContent(element);
        } else {
            element = newElement("sequence");
            complexType.addContent(element);
        }

        body.enter(complexType);
        body.enter(element);
        return element;
    }

    /**
     * Finishes the compositor that {@link #generateABIE} or {@link #generateGlobalABIEType} returned, and its
     * complex type. A compositor with no content is left out.
     */
    private void finishABIE(Element compositorNode) {
        Element complexType = compositorNode.getParentElement();
        body.flushChildren();
        if (!body.isStarted(compositorNode) && compositorNode.getChildren().isEmpty()) {
            body.discard(compositorNode);
        } else {
            body.exit(compositorNode);
        }
        body.exit(complexType);
    }

    private Element generateGlobalABIEType(AbieSummaryRecord abie, String typeName) {
        // Used for split referenced schemas: root element + reusable global complexType.
        Element complexType = newElement("complexType");
        complexType.setAttribute("name", typeName);
        if (option.isBieGuid()) {
            complexType.setAttribute("id", ID_ATTRIBUTE_PREFIX + abie.getGuid());
        }
        schemaNode.addContent(complexType);

        AccSummaryRecord acc = generationContext.queryBasedACC(abie);
        setDefinition(complexType, abie.definition(), getNamespace(generationContext, acc.namespaceId()));
        setOptionalDocumentation(complexType, abie, acc);

        Element element;
        if (OagisComponentType.Choice == acc.componentType()) {
            element = newElement("choice");
            complexType.addContent(element);
        } else {
            element = newElement("sequence");
            complexType.addContent(element);
        }
        body.enter(complexType);
        body.enter(element);
        return element;
    }

    public void generateBIEs(AbieSummaryRecord abie, Element parent) {
        List<BIE> childBIEs = generationContext.queryChildBIEs(abie);
        for (BIE bie : childBIEs) {
            // The children of the previous BIE are finished.
            body.flushChildren();
            if (bie instanceof BbieSummaryRecord) {
                BbieSummaryRecord bbie = (BbieSummaryRecord) bie;
                DtSummaryRecord bdt = generationContext.queryAssocBDT(bbie);
                generateBBIE(bbie, bdt, parent);
            } else {
                AsbieSummaryRecord asbie = (AsbieSummaryRecord) bie;

                if (Helper.isAnyProperty(asbie, generationContext)) {
                    generateAnyABIE(asbie, parent);
                } else {
                    Element node = generateASBIE(asbie, parent);
                    AsbiepSummaryRecord asbiep = generationContext.queryAssocToASBIEP(asbie);
                    if (shouldGenerateASBIEReference(asbie, asbiep)) {
                        generateASBIEReference(node, asbiep);
                        continue;
                    }
                    Element asbiepNode = generateASBIEP(asbiep, node);
                    AbieSummaryRecord childAbie = generationContext.queryTargetABIE(asbiep);
                    body.enter(asbiepNode);
                    Element compositorNode = generateABIE(childAbie, asbiepNode);

                    generationContext.referenceCounter().increase(asbiep)
                            .ifNotCircularReference(asbiep, () -> generateBIEs(childAbie, compositorNode))
                            .decrease(asbiep);

                    finishABIE(compositorNode);
                    body.exit(asbiepNode);
                }
            }
        }
    }

    private boolean shouldGenerateASBIEReference(AsbieSummaryRecord asbie, AsbiepSummaryRecord asbiep) {
        if (!isSeparateFileReferencesForReusedSchemasEnabled()) {
            return false;
        }
        // Cross top-level association means this node points to an external schema file.
        return !Objects.equals(asbie.ownerTopLevelAsbiepId(), asbiep.ownerTopLevelAsbiepId());
    }

    private boolean isSeparateFileReferencesForReusedSchemasEnabled() {
        return (option != null) && (option.isSeparateFileReferencesForReusedSchemas());
    }

    /**
     * Emits an ASBIE as a local element with a typed reference to a globally named complex type
     * from another top-level schema file, and registers {@code xsd:include}/{@code xsd:import}
     * depending on namespace compatibility.
     */
    private void generateASBIEReference(Element asbieNode, AsbiepSummaryRecord asbiep) {
        AsccpSummaryRecord asccp = generationContext.queryBasedASCCP(asbiep);
        TopLevelAsbiepSummaryRecord refTopLevelAsbiep =
                generationContext.findTopLevelAsbiep(asbiep.ownerTopLevelAsbiepId());
        TopLevelAsbiepId refTopLevelAsbiepId = (refTopLevelAsbiep != null) ?
                refTopLevelAsbiep.topLevelAsbiepId() : asbiep.ownerTopLevelAsbiepId();
        Namespace refNamespace = getNamespace(generationContext, asccp.namespaceId());

        String schemaLocation = resolveExternalRefSchemaLocation(refTopLevelAsbiep, asccp);
        registerSchemaDirective(refNamespace, schemaLocation);

        // Keep local element semantics (name/cardinality/nillable/docs) and bind it by type.
        generateASBIEP(asbiep, asbieNode);
        asbieNode.setAttribute("type", resolveTypeQName(
                refNamespace, refTopLevelAsbiepId, resolveUniqueTopLevelGlobalTypeName(asccp, refTopLevelAsbiepId)));
    }

    private String resolveExternalRefSchemaLocation(TopLevelAsbiepSummaryRecord refTopLevelAsbiep,
                                                    AsccpSummaryRecord asccp) {
        Map<TopLevelAsbiepId, String> filenames = option.getFilenames();
        if (filenames != null && refTopLevelAsbiep != null) {
            String filename = filenames.get(refTopLevelAsbiep.topLevelAsbiepId());
            if (hasLength(filename)) {
                return filename + ".xsd";
            }
        }
        return resolveTopLevelElementName(asccp) + ".xsd";
    }

    private String resolveTopLevelElementName(AsccpSummaryRecord asccp) {
        if (asccp == null) {
            return "Schema";
        }
        if (hasLength(asccp.propertyTerm())) {
            return XmlNameSanitizer.sanitizeNCName(asccp.propertyTerm().replaceAll("\\s+", ""));
        }
        return XmlNameSanitizer.sanitizeNCName(Utility.first(asccp.den(), true));
    }

    private String resolveTopLevelElementName(AsccpSummaryRecord asccp, TopLevelAsbiepId topLevelAsbiepId) {
        // Keep top-level element (ASCCP property-term-derived) name stable even for reused/referenced files.
        return resolveTopLevelElementName(asccp);
    }

    /**
     * Resolves runtime "referenced schema file" marker from generation context.
     */
    private boolean isReferencedSchemaFile(TopLevelAsbiepId topLevelAsbiepId) {
        return generationContext != null
                && generationContext.getSchemaReferenceInfo(topLevelAsbiepId).isReferencedSchemaFile();
    }

    private String resolveUniqueTopLevelGlobalTypeName(AsccpSummaryRecord asccp, TopLevelAsbiepId topLevelAsbiepId) {
        String baseName = resolveTopLevelElementName(asccp);
        if (topLevelAsbiepId == null) {
            return baseName + "Type";
        }
        return baseName + "_" + topLevelAsbiepId.value() + "Type";
    }

    private void registerSchemaDirective(Namespace refNamespace, String schemaLocation) {
        String targetNamespace = (schemaNode != null) ? schemaNode.getAttributeValue("targetNamespace") : null;
        String refNamespaceUri = (refNamespace != null) ? refNamespace.getURI() : null;
        if (!hasLength(refNamespaceUri) || Objects.equals(targetNamespace, refNamespaceUri)) {
            // Same namespace uses xsd:include.
            ensureSchemaInclude(schemaLocation);
            return;
        }
        // Different namespace uses xsd:import.
        ensureSchemaImport(refNamespace, schemaLocation);
    }

    private void ensureSchemaInclude(String schemaLocation) {
        if (!hasLength(schemaLocation) || !includedSchemaLocations.add(schemaLocation)) {
            return;
        }
        Element include = newElement("include");
        include.setAttribute("schemaLocation", schemaLocation);
        insertSchemaDirective(include);
    }

    private void ensureSchemaImport(Namespace namespace, String schemaLocation) {
        if (namespace == null || !hasLength(namespace.getURI()) || !hasLength(schemaLocation)) {
            return;
        }
        String key = namespace.getURI() + "|" + schemaLocation;
        if (!importedSchemaLocations.add(key)) {
            return;
        }
        Element imports = newElement("import");
        imports.setAttribute("namespace", namespace.getURI());
        imports.setAttribute("schemaLocation", schemaLocation);
        insertSchemaDirective(imports);
    }

    private void insertSchemaDirective(Element directive) {
        if (schemaNode == null) {
            return;
        }
        insertDirective(schemaNode, directive);
    }

    private static void insertDirective(Element schemaNode, Element directive) {
        int insertionIndex = 0;
        for (Content content : schemaNode.getContent()) {
            if (!(content instanceof Element)) {
                break;
            }
            String name = ((Element) content).getName();
            if ("annotation".equals(name)
                    || "include".equals(name)
                    || "import".equals(name)
                    || "redefine".equals(name)
                    || "override".equals(name)) {
                insertionIndex++;
            } else {
                break;
            }
        }
        schemaNode.addContent(insertionIndex, directive);
    }

    private String resolveTypeQName(
            Namespace refNamespace, TopLevelAsbiepId topLevelAsbiepId, String localName) {
        if (refNamespace == null || !hasLength(refNamespace.getURI())) {
            return localName;
        }
        String targetNamespace = (schemaNode != null) ? schemaNode.getAttributeValue("targetNamespace") : null;
        if (Objects.equals(targetNamespace, refNamespace.getURI())) {
            // A same-target-namespace type is qualified only when the namespace has a prefix.
            return qualified(localName);
        }
        String prefix = ensureNamespaceDeclaration(refNamespace, topLevelAsbiepId);
        return hasLength(prefix) ? prefix + ":" + localName : localName;
    }

    /**
     * Ensures a namespace declaration exists and returns the chosen prefix.
     * <p>
     * For top-level-aware calls, prefix is anchored by top-level ASBIEP ID (`ns{id}`) and only
     * falls back to suffixed variants when the same prefix is already used for a different URI.
     */
    private String ensureNamespaceDeclaration(Namespace namespace, TopLevelAsbiepId topLevelAsbiepId) {
        if (schemaNode == null || namespace == null || !hasLength(namespace.getURI())) {
            return "";
        }
        if (topLevelAsbiepId == null) {
            String basePrefix = hasLength(namespace.getPrefix()) ? namespace.getPrefix() : "ns";
            String prefix = basePrefix;
            int suffix = 1;
            while (schemaNode.getNamespace(prefix) != null
                    && !Objects.equals(schemaNode.getNamespace(prefix).getURI(), namespace.getURI())) {
                prefix = basePrefix + "_" + suffix++;
            }
            if (schemaNode.getNamespace(prefix) == null) {
                schemaNode.addNamespaceDeclaration(Namespace.getNamespace(prefix, namespace.getURI()));
            }
            return prefix;
        }

        String savedPrefix = topLevelNamespacePrefixes.get(topLevelAsbiepId);
        if (hasLength(savedPrefix)) {
            return savedPrefix;
        }

        String basePrefix = "ns" + topLevelAsbiepId.value();
        String prefix = basePrefix;
        int suffix = 1;
        while (schemaNode.getNamespace(prefix) != null &&
                !Objects.equals(schemaNode.getNamespace(prefix).getURI(), namespace.getURI())) {
            prefix = basePrefix + "_" + suffix++;
        }
        if (schemaNode.getNamespace(prefix) == null) {
            schemaNode.addNamespaceDeclaration(Namespace.getNamespace(prefix, namespace.getURI()));
        }
        topLevelNamespacePrefixes.put(topLevelAsbiepId, prefix);
        return prefix;
    }

    private Namespace resolveSchemaNamespace(Namespace declaredNamespace) {
        // Keep the namespace declared by the underlying ASCCP. Do not derive namespace URIs.
        return declaredNamespace;
    }

    private Element generateAnyABIE(AsbieSummaryRecord asbie, Element parent) {
        AsccSummaryRecord ascc = generationContext.queryBasedASCC(asbie);

        Element element = newElement("any");
        element.setAttribute("namespace", "##any");
        element.setAttribute("processContents", "strict");

        element.setAttribute("minOccurs", String.valueOf(asbie.cardinality().min()));
        if (asbie.cardinality().max() == -1)
            element.setAttribute("maxOccurs", "unbounded");
        else
            element.setAttribute("maxOccurs", String.valueOf(asbie.cardinality().max()));
        if (asbie.nillable() != null && asbie.nillable())
            element.setAttribute("nillable", "true");

        if (option.isBieGuid()) {
            element.setAttribute("id", ID_ATTRIBUTE_PREFIX + asbie.getGuid());
        }

        parent.addContent(element);
        return element;
    }

    public Element generateBDT(BbieSummaryRecord bbie, Element eNode, CodeListSummaryRecord codeList) {
        AgencyIdListValueSummaryRecord agencyIdListValue = generationContext.findAgencyIdListValue(codeList.agencyIdListValueManifestId());
        return generateBDT(bbie, eNode, getCodeListTypeName(codeList, agencyIdListValue));
    }

    /** A complex type of the BBIE whose simple content extends the named list type, to which attributes can be added. */
    private Element generateBDT(BbieSummaryRecord bbie, Element eNode, String listTypeName) {
        BccSummaryRecord bcc = generationContext.queryBasedBCC(bbie);
        AccSummaryRecord fromAcc = generationContext.getAcc(bcc.fromAccManifestId());
        DtSummaryRecord bdt = generationContext.queryBDT(bbie);

        Element complexType = newElement("complexType");
        Element simpleContent = newElement("simpleContent");
        Element extNode = newElement("extension");

        if (option.isBieGuid()) {
            complexType.setAttribute("id", ID_ATTRIBUTE_PREFIX + ScoreGuidUtils.randomGuid());
        }

        setDefinition(complexType, bbie.definition(), getNamespace(generationContext, fromAcc.namespaceId()));
        setOptionalDocumentation(complexType, bbie, bcc);

        complexType.addContent(simpleContent);
        simpleContent.addContent(extNode);

        extNode.setAttribute("base", qualified(listTypeName));
        eNode.addContent(complexType);
        return eNode;
    }

    public String setBDTBase(DtSummaryRecord bdt) {
        DtAwdPriSummaryRecord dtAwdPri =
                generationContext.findDtAwdPriByDtManifestIdAndDefaultIsTrue(bdt.dtManifestId());
        XbtSummaryRecord xbt = Helper.getXbt(generationContext, dtAwdPri);
        addXbtSimpleType(xbt);
        return xbtTypeRef(xbt);
    }

    public String setBDTBase(BbieSummaryRecord bbie, DtSummaryRecord bdt) {
        XbtSummaryRecord xbt = generationContext.getXbt(bbie);
        String typeName = null;
        if (hasAnyValuesInFacets(bbie.facet())) {
            typeName = addXbtSimpleType(xbt, bbie.facet(), "type_" + bbie.getGuid());
        } else {
            addXbtSimpleType(xbt);
        }
        return (typeName != null) ? typeName : xbtTypeRef(xbt);
    }

    public Element setBBIE_Attr_Type(DtSummaryRecord bdt, Element gNode) {
        DtAwdPriSummaryRecord dtAwdPri =
                generationContext.findDtAwdPriByDtManifestIdAndDefaultIsTrue(bdt.dtManifestId());
        XbtSummaryRecord xbt = Helper.getXbt(generationContext, dtAwdPri);
        if (xbt.builtInType() != null) {
            gNode.setAttribute("type", xbtTypeRef(xbt));
        }
        addXbtSimpleType(xbt);
        return gNode;
    }

    public Element setBBIE_Attr_Type(BbieSummaryRecord bbie, DtSummaryRecord bdt, Element gNode) {
        XbtSummaryRecord xbt = generationContext.getXbt(bbie.primitiveRestriction().xbtManifestId());

        String typeName = null;
        if (hasAnyValuesInFacets(bbie.facet())) {
            typeName = addXbtSimpleType(xbt, bbie.facet(), "type_" + bbie.getGuid());
        } else {
            addXbtSimpleType(xbt);
        }

        gNode.setAttribute("type", (typeName != null) ? typeName : xbtTypeRef(xbt));

        return gNode;
    }

    public Element generateBDT(BbieSummaryRecord bbie, Element eNode) {
        Element complexType = newElement("complexType");
        Element simpleContent = newElement("simpleContent");
        Element extNode = newElement("extension");

        if (option.isBieGuid()) {
            complexType.setAttribute("id", ID_ATTRIBUTE_PREFIX + ScoreGuidUtils.randomGuid());
        }

        DtSummaryRecord bdt = generationContext.queryAssocBDT(bbie);
        setOptionalDocumentation(complexType, new BusinessDataTypeDocumentation(bdt));

        complexType.addContent(simpleContent);
        simpleContent.addContent(extNode);

        if (bbie.primitiveRestriction().xbtManifestId() == null)
            extNode.setAttribute("base", setBDTBase(bdt));
        else {
            extNode.setAttribute("base", setBDTBase(bbie, bdt));
        }

        eNode.addContent(complexType);
        return eNode;
    }

    public Element generateASBIE(AsbieSummaryRecord asbie, Element parent) {
        Element element = newElement("element");
        if (option.isBieGuid()) {
            element.setAttribute("id", ID_ATTRIBUTE_PREFIX + asbie.getGuid());
        }
        element.setAttribute("minOccurs", String.valueOf(asbie.cardinality().min()));
        if (asbie.cardinality().max() == -1)
            element.setAttribute("maxOccurs", "unbounded");
        else
            element.setAttribute("maxOccurs", String.valueOf(asbie.cardinality().max()));
        if (asbie.nillable() != null && asbie.nillable())
            element.setAttribute("nillable", "true");

        while (!parent.getName().equals("sequence") && !parent.getName().equals("choice")) {
            parent = parent.getParentElement();
        }

        AsccSummaryRecord ascc = generationContext.queryBasedASCC(asbie);
        AccSummaryRecord fromAcc = generationContext.getAcc(ascc.fromAccManifestId());
        setDefinition(element, asbie.definition(), getNamespace(generationContext, fromAcc.namespaceId()));
        setOptionalDocumentation(element, asbie, ascc);

        parent.addContent(element);
        return element;
    }

    public Element generateASBIEP(AsbiepSummaryRecord asbiep, Element parent) {
        AsccpSummaryRecord asccp = generationContext.getAsccp(asbiep.basedAsccpManifestId());
        parent.setAttribute("name", XmlNameSanitizer.sanitizeNCName(Utility.first(asccp.den(), true)));

        setDefinition(parent, asbiep.definition(), getNamespace(generationContext, asccp.namespaceId()));
        setOptionalDocumentation(parent, asbiep, asccp);

        return parent;
    }

    public Element handleElementBBIE(BbieSummaryRecord bbie, Element eNode) {
        BccSummaryRecord bcc = generationContext.queryBasedBCC(bbie);
        eNode.setAttribute("name", XmlNameSanitizer.sanitizeNCName(Utility.second(bcc.den(), true)));
        if (option.isBieGuid()) {
            eNode.setAttribute("id", ID_ATTRIBUTE_PREFIX + bbie.getGuid());
        }

        if (bbie.nillable() != null && bbie.nillable()) {
            eNode.setAttribute("nillable", "true");
        }
        if (bbie.valueConstraint() != null) {
            if (hasLength(bbie.valueConstraint().fixedValue())) {
                eNode.setAttribute("fixed", bbie.valueConstraint().fixedValue());
            } else if (hasLength(bbie.valueConstraint().defaultValue())) {
                eNode.setAttribute("default", bbie.valueConstraint().defaultValue());
            }
        }

        eNode.setAttribute("minOccurs", String.valueOf(bbie.cardinality().min()));
        if (bbie.cardinality().max() == -1)
            eNode.setAttribute("maxOccurs", "unbounded");
        else
            eNode.setAttribute("maxOccurs", String.valueOf(bbie.cardinality().max()));
        if (bbie.nillable() != null && bbie.nillable())
            eNode.setAttribute("nillable", "true");

        setDocumentation(eNode, bbie);

        return eNode;
    }

    public Element handleAttributeBBIE(BbieSummaryRecord bbie, Element eNode) {
        BccSummaryRecord bcc = generationContext.queryBasedBCC(bbie);
        String sanitizedName = XmlNameSanitizer.sanitizeNCName(Utility.second(bcc.den(), true));
        eNode.setAttribute("name", hasLength(sanitizedName)
                ? Character.toLowerCase(sanitizedName.charAt(0)) + sanitizedName.substring(1)
                : sanitizedName);
        if (option.isBieGuid()) {
            eNode.setAttribute("id", ID_ATTRIBUTE_PREFIX + bbie.getGuid());
        }

        // Attribute 'nillable' is not allowed in element <xsd:attribute>
//        if (bbie.nillable()) {
//            eNode.setAttribute("nillable", "true");
//        }
        boolean required = bbie.cardinality().min() >= 1;
        if (bbie.valueConstraint() != null) {
            if (hasLength(bbie.valueConstraint().fixedValue())) {
                eNode.setAttribute("fixed", bbie.valueConstraint().fixedValue());
            } else if (!required && hasLength(bbie.valueConstraint().defaultValue())) {
                // Attribute 'default' is not allowed when use="required" in <xsd:attribute>
                eNode.setAttribute("default", bbie.valueConstraint().defaultValue());
            }
        }
        if (required)
            eNode.setAttribute("use", "required");
        else
            eNode.setAttribute("use", "optional");

        setDocumentation(eNode, bbie);

        return eNode;
    }

    private void setDocumentation(Element node, BbieSummaryRecord bbie) {
        BccSummaryRecord bcc = generationContext.queryBasedBCC(bbie);
        AccSummaryRecord fromAcc = generationContext.getAcc(bcc.fromAccManifestId());

        setDefinition(node, bbie.definition(), getNamespace(generationContext, fromAcc.namespaceId()));
        setOptionalDocumentation(node, bbie, bcc);

        TopLevelAsbiepSummaryRecord topLevelAsbiep = generationContext.findTopLevelAsbiep(bbie.ownerTopLevelAsbiepId());
        BbiepSummaryRecord bbiep = generationContext.findBBIEP(bbie.toBbiepId(), topLevelAsbiep);
        BccpSummaryRecord bccp = generationContext.getBccp(bbiep.basedBccpManifestId());

        setDefinition(node, bbiep.definition(), getNamespace(generationContext, bccp.namespaceId()));
        setOptionalDocumentation(node, bbiep, bccp);
    }

    public Element setBBIEType(BbieSummaryRecord bbie, DtSummaryRecord bdt, Element gNode) {
        XbtSummaryRecord xbt = generationContext.getXbt(bbie);
        String typeName = null;
        if (hasAnyValuesInFacets(bbie.facet())) {
            typeName = addXbtSimpleType(xbt, bbie.facet(), "type_" + bbie.getGuid());
        } else {
            addXbtSimpleType(xbt);
        }

        gNode.setAttribute("type", (typeName != null) ? typeName : xbtTypeRef(xbt));

        return gNode;
    }

    /** The XML Schema built-in types that a length facet (minLength, maxLength) restricts: the string, binary and URI types. */
    private static final Set<String> LENGTH_FACET_BUILT_IN_TYPES = Set.of(
            "string", "normalizedString", "token", "language", "Name", "NCName", "NMTOKEN", "NMTOKENS",
            "ID", "IDREF", "IDREFS", "ENTITY", "ENTITIES", "anyURI", "base64Binary", "hexBinary", "QName", "NOTATION");

    /**
     * @param builtInType the built-in type with its prefix, such as {@code xsd:integer}
     * @return whether XML Schema allows the length facets on a restriction of the type
     */
    static boolean supportsLengthFacets(String builtInType) {
        int colon = builtInType.indexOf(':');
        return LENGTH_FACET_BUILT_IN_TYPES.contains(colon < 0 ? builtInType : builtInType.substring(colon + 1));
    }

    public String addXbtSimpleType(XbtSummaryRecord xbt, Facet facet, String name) {
        if (xbt == null) {
            return null;
        }
        if (rootElementNode == null) {
            return null;
        }

        Element xbtNode = newElement("simpleType");
        xbtNode.setAttribute("name", name);
        if (option.isBieGuid()) {
            xbtNode.setAttribute("id", ID_ATTRIBUTE_PREFIX + ScoreGuidUtils.randomGuid());
        }

        Element restrictionNode = newElement("restriction");
        String base = xbt.builtInType();
        boolean lengthAllowed;
        if (hasLength(xbt.schemaDefinition())) {
            // The facets restrict the XBT itself, so what its schema content restricts still holds.
            addXbtSimpleType(xbt);
            base = xbtTypeRef(xbt);
            lengthAllowed = supportsLengthFacets(xbt);
        } else {
            if (!base.startsWith(XSD_NAMESPACE.getPrefix())) {
                base = XSD_NAMESPACE.getPrefix() + ":" + "token";
            }
            lengthAllowed = supportsLengthFacets(base);
        }
        restrictionNode.setAttribute("base", base);
        xbtNode.addContent(restrictionNode);

        // The length facets are not allowed on the numeric, date and time types, so an invalid schema is not written for them.
        if (lengthAllowed && facet.minLength() != null) {
            Element minLengthNode = newElement("minLength");
            minLengthNode.setAttribute("value", facet.minLength().toString());
            restrictionNode.addContent(minLengthNode);
        }
        if (lengthAllowed && facet.maxLength() != null) {
            Element maxLengthNode = newElement("maxLength");
            maxLengthNode.setAttribute("value", facet.maxLength().toString());
            restrictionNode.addContent(maxLengthNode);
        }
        if (StringUtils.hasLength(facet.pattern())) {
            Element patternNode = newElement("pattern");
            patternNode.setAttribute("value", facet.pattern());
            restrictionNode.addContent(patternNode);
        }

        schemaNode.addContent(xbtNode);

        return qualified(name);
    }

    /**
     * Determines length-facet eligibility from the XBT's schema definition when present, falling back to
     * {@link #builtInAncestorOf(XbtSummaryRecord)} only when no restriction base, list, or union can be resolved.
     */
    private boolean supportsLengthFacets(XbtSummaryRecord xbt) {
        return supportsLengthFacets(xbt, new HashSet<>());
    }

    private boolean supportsLengthFacets(XbtSummaryRecord xbt, Set<XbtSummaryRecord> visited) {
        if (xbt == null || !visited.add(xbt)) {
            return false;
        }
        if (hasLength(xbt.schemaDefinition())) {
            return supportsLengthFacetsFromContent(parseXbtSchemaDefinition(xbt), xbt, visited);
        }
        if (xbt.builtInType() != null && xbt.builtInType().startsWith(XSD_NAMESPACE.getPrefix() + ":")) {
            return supportsLengthFacets(xbt.builtInType());
        }
        String ancestor = builtInAncestorOf(xbt);
        return ancestor != null && supportsLengthFacets(ancestor);
    }

    private boolean supportsLengthFacetsFromContent(Element simpleTypeBody, XbtSummaryRecord owner,
                                                    Set<XbtSummaryRecord> visited) {
        for (Element child : simpleTypeBody.getChildren()) {
            if (!XSD_NAMESPACE.getURI().equals(child.getNamespaceURI())) {
                continue;
            }
            String childName = child.getName();
            if ("restriction".equals(childName)) {
                String restrictionBase = child.getAttributeValue("base");
                if (hasLength(restrictionBase)) {
                    restrictionBase = restrictionBase.trim();
                    int colon = restrictionBase.indexOf(':');
                    if (colon > 0) {
                        Namespace ns = child.getNamespace(restrictionBase.substring(0, colon));
                        if (ns != null && XSD_NAMESPACE.getURI().equals(ns.getURI())) {
                            return supportsLengthFacets(restrictionBase);
                        }
                    }
                    String localBase = (colon >= 0) ? restrictionBase.substring(colon + 1) : restrictionBase;
                    XbtSummaryRecord referenced = resolveReferencedXbt(owner, localBase);
                    if (referenced != null) {
                        return supportsLengthFacets(referenced, visited);
                    }
                } else {
                    for (Element nested : child.getChildren()) {
                        if (XSD_NAMESPACE.getURI().equals(nested.getNamespaceURI())
                                && "simpleType".equals(nested.getName())) {
                            return supportsLengthFacetsFromContent(nested, owner, visited);
                        }
                    }
                }
                String ancestor = builtInAncestorOf(owner);
                return ancestor != null && supportsLengthFacets(ancestor);
            } else if ("list".equals(childName)) {
                return true;
            } else if ("union".equals(childName)) {
                return false;
            }
        }
        String ancestor = builtInAncestorOf(owner);
        return ancestor != null && supportsLengthFacets(ancestor);
    }

    private XbtSummaryRecord resolveReferencedXbt(XbtSummaryRecord owner, String localBase) {
        if (generationContext == null) {
            return null;
        }
        XbtSummaryRecord parent = (owner.subTypeOfXbtId() != null)
                ? generationContext.getXbt(owner.subTypeOfXbtId()) : null;
        if (parent != null && localBase.equals(parent.builtInType())) {
            return parent;
        }
        return generationContext.findXbtByBuiltInType(localBase);
    }

    /**
     * @return the closest XML Schema built-in type the XBT is derived from, or null when it is derived from none
     */
    private String builtInAncestorOf(XbtSummaryRecord xbt) {
        XbtSummaryRecord current = xbt;
        while (current != null && !current.builtInType().startsWith(XSD_NAMESPACE.getPrefix() + ":")) {
            current = (current.subTypeOfXbtId() != null) ? generationContext.getXbt(current.subTypeOfXbtId()) : null;
        }
        return (current != null) ? current.builtInType() : null;
    }

    public void addXbtSimpleType(XbtSummaryRecord xbt) {
        /*
         * Issue #521
         * If XBT has a value of schema content, it is not XML Schema Built-in Type.
         * It should be generated as the XML Schema simple type at the global level.
         */
        if (xbt == null || !StringUtils.hasLength(xbt.schemaDefinition())) {
            return;
        }
        if (rootElementNode == null) {
            return;
        }

        // The XBT it is derived from must be declared as well, because its schema content refers to it.
        XbtSummaryRecord baseXbt = (xbt.subTypeOfXbtId() != null) ? generationContext.getXbt(xbt.subTypeOfXbtId()) : null;
        if (baseXbt != null) {
            addXbtSimpleType(baseXbt);
        }

        declareGlobalComponent(CommonComponents.Kind.DATA_TYPE, key(xbt), () -> newXbtSimpleType(xbt, baseXbt));
    }

    private Element newXbtSimpleType(XbtSummaryRecord xbt, XbtSummaryRecord baseXbt) {
        String name = xbt.builtInType();

        Element xbtNode = newElement("simpleType");
        xbtNode.setAttribute("name", name);
        if (option.isBieGuid()) {
            xbtNode.setAttribute("id", ID_ATTRIBUTE_PREFIX + ScoreGuidUtils.randomGuid());
        }

        Element content = parseXbtSchemaDefinition(xbt);
        for (Content child : content.removeContent()) {
            xbtNode.addContent(child);
        }

        if (baseXbt != null && hasLength(baseXbt.schemaDefinition())) {
            qualifyBaseXbtReferences(xbtNode, baseXbt.builtInType());
        }
        return xbtNode;
    }

    private Element parseXbtSchemaDefinition(XbtSummaryRecord xbt) {
        try {
            StringBuilder sb = new StringBuilder();
            // To read the content, it must has defined 'xsd:schema' as a parent.
            sb.append("<xsd:schema xmlns:xsd=\"http://www.w3.org/2001/XMLSchema\" " +
                    "xmlns=\"http://www.openapplications.org/oagis/10\">");
            sb.append(xbt.schemaDefinition());
            sb.append("</xsd:schema>");

            return new SAXBuilder().build(new StringReader(sb.toString())).getRootElement();
        } catch (JDOMException | IOException e) {
            throw new IllegalStateException("Error occurs while the schema content loads for " + xbt.builtInType(), e);
        }
    }

    /**
     * The schema content refers to the XBT it is derived from by its bare name, which has to be qualified
     * in a document with a prefixed target namespace.
     */
    private void qualifyBaseXbtReferences(Element xbtNode, String baseTypeName) {
        List<Element> nodes = new ArrayList<>();
        nodes.add(xbtNode);
        xbtNode.getDescendants(Filters.element()).forEach(nodes::add);
        for (Element node : nodes) {
            for (String attributeName : List.of("base", "itemType", "memberTypes")) {
                String value = node.getAttributeValue(attributeName);
                if (value == null) {
                    continue;
                }
                StringJoiner joiner = new StringJoiner(" ");
                for (String token : value.trim().split("\\s+")) {
                    joiner.add(token.equals(baseTypeName) ? qualified(token) : token);
                }
                node.setAttribute(attributeName, joiner.toString());
            }
        }
    }

    public Element generateBBIE(BbieSummaryRecord bbie, DtSummaryRecord bdt, Element parent) {
        BccSummaryRecord bcc = generationContext.queryBasedBCC(bbie);

        Element eNode = newElement("element");
        eNode = handleElementBBIE(bbie, eNode);

        if (bcc.entityType() == EntityType.Element) {
            while (!parent.getName().equals("sequence") && !parent.getName().equals("choice")) {
                parent = parent.getParentElement();
            }
            parent.addContent(eNode);

            List<BbieScSummaryRecord> bbieScList = generationContext.queryBBIESCs(bbie);
            CodeListSummaryRecord codeList = generationContext.getCodeList(bbie.primitiveRestriction().codeListManifestId());
            if (codeList == null) {
                AgencyIdListSummaryRecord agencyIdList = generationContext.getAgencyIdList(bbie.primitiveRestriction().agencyIdListManifestId());
                if (agencyIdList != null) {
                    AgencyIdListValueSummaryRecord agencyIdListValue =
                            generationContext.findAgencyIdListValue(agencyIdList.agencyIdListValueManifestId());
                    String agencyListTypeName = getAgencyListTypeName(agencyIdList, agencyIdListValue);

                    generateAgencyList(agencyIdList, agencyListTypeName);
                    if (StringUtils.hasLength(agencyListTypeName)) {
                        if (bbieScList.isEmpty()) {
                            eNode.setAttribute("type", qualified(agencyListTypeName));
                        } else {
                            eNode = generateBDT(bbie, eNode, agencyListTypeName);
                            eNode = generateSCs(bbie, eNode, bbieScList);
                        }
                    }
                } else {
                    if (bbie.primitiveRestriction().xbtManifestId() == null) {
                        if (bbieScList.isEmpty()) {
                            eNode = setBBIEType(bbie, bdt, eNode);
                        } else {
                            eNode = generateBDT(bbie, eNode);
                            eNode = generateSCs(bbie, eNode, bbieScList);
                        }
                    } else {
                        if (bbieScList.isEmpty()) {
                            eNode = setBBIEType(bbie, bdt, eNode);
                        } else {
                            eNode = generateBDT(bbie, eNode);
                            eNode = generateSCs(bbie, eNode, bbieScList);
                        }
                    }
                }
            } else {
                generateCodeList(codeList, bbie);

                if (bbieScList.isEmpty()) {
                    AgencyIdListValueSummaryRecord agencyIdListValue = generationContext.findAgencyIdListValue(codeList.agencyIdListValueManifestId());
                    eNode.setAttribute("type", qualified(getCodeListTypeName(codeList, agencyIdListValue)));
                } else {
                    eNode = generateBDT(bbie, eNode, codeList);
                    eNode = generateSCs(bbie, eNode, bbieScList);
                }
            }
        } else {
            // An XML attribute has a simple type only: it cannot carry the supplementary components as attributes of its own.
            if (generationContext.queryBBIESCs(bbie).stream().anyMatch(bbieSc -> bbieSc.cardinality().max() != 0)) {
                logger.warn("The supplementary components of the BBIE {} are not in the schema, because it is an XML attribute.",
                        bbie.getGuid());
            }
            eNode = createAttributeNodeForBBIE(bbie, parent);

            CodeListSummaryRecord codeList = generationContext.getCodeList(bbie.primitiveRestriction().codeListManifestId());
            if (codeList != null) {
                generateCodeList(codeList, bbie);

                AgencyIdListValueSummaryRecord agencyIdListValue = generationContext.findAgencyIdListValue(codeList.agencyIdListValueManifestId());
                String codeListTypeName = getCodeListTypeName(codeList, agencyIdListValue);
                if (StringUtils.hasLength(codeListTypeName)) {
                    eNode.setAttribute("type", qualified(codeListTypeName));
                }
            } else {
                AgencyIdListSummaryRecord agencyIdList = generationContext.getAgencyIdList(bbie);
                if (agencyIdList != null) {
                    AgencyIdListValueSummaryRecord agencyIdListValue =
                            generationContext.findAgencyIdListValue(agencyIdList.agencyIdListValueManifestId());
                    String agencyListTypeName = getAgencyListTypeName(agencyIdList, agencyIdListValue);

                    generateAgencyList(agencyIdList, agencyListTypeName);
                    if (StringUtils.hasLength(agencyListTypeName)) {
                        eNode.setAttribute("type", qualified(agencyListTypeName));
                    }
                } else if (bbie.primitiveRestriction().xbtManifestId() == null) {
                    eNode = setBBIE_Attr_Type(bdt, eNode);
                } else {
                    eNode = setBBIE_Attr_Type(bbie, bdt, eNode);
                }
            }
        }

        return eNode;
    }

    private Element createAttributeNodeForBBIE(BbieSummaryRecord bbie, Element parent) {
        Element eNode = newElement("attribute");
        eNode = handleAttributeBBIE(bbie, eNode);

        while (!parent.getName().equals("complexType")) {
            parent = parent.getParentElement();
        }

        parent.addContent(eNode);

        return eNode;
    }

    public String setCodeListRestrictionAttr(BbieSummaryRecord bbie) {
        DtAwdPriSummaryRecord dtAwdPri =
                generationContext.findDtAwdPriByBbieAndDefaultIsTrue(bbie);
        // The default is a code list or an agency ID list when it is not a primitive.
        if (dtAwdPri.xbtManifestId() == null) {
            return "xsd:token";
        } else {
            XbtSummaryRecord xbt = generationContext.getXbt(dtAwdPri.xbtManifestId());
            addXbtSimpleType(xbt);
            return xbtTypeRef(xbt);
        }
    }

    public String setCodeListRestrictionAttr(BbieScSummaryRecord bbieSc) {
        DtScAwdPriSummaryRecord dtScAwdPri =
                generationContext.findDtScAwdPriByBbieScAndDefaultIsTrue(bbieSc);
        // The default is a code list or an agency ID list when it is not a primitive.
        if (dtScAwdPri.xbtManifestId() == null) {
            return "xsd:token";
        } else {
            XbtSummaryRecord xbt = generationContext.getXbt(dtScAwdPri.xbtManifestId());
            addXbtSimpleType(xbt);
            return xbtTypeRef(xbt);
        }
    }

    public Element generateCodeList(CodeListSummaryRecord codeList, BbieSummaryRecord bbie) {
        return generateCodeList(codeList, setCodeListRestrictionAttr(bbie));
    }

    public Element generateCodeList(CodeListSummaryRecord codeList, BbieScSummaryRecord bbieSc) {
        return generateCodeList(codeList, setCodeListRestrictionAttr(bbieSc));
    }

    Element generateCodeList(CodeListSummaryRecord codeList, String codeListRestrictionAttr) {
        return declareGlobalComponent(CommonComponents.Kind.CODE_LIST, key(codeList),
                () -> newCodeListSimpleType(codeList, codeListRestrictionAttr));
    }

    private Element newCodeListSimpleType(CodeListSummaryRecord codeList, String codeListRestrictionAttr) {
        Element stNode = newElement("simpleType");

        AgencyIdListValueSummaryRecord agencyIdListValue = generationContext.findAgencyIdListValue(codeList.agencyIdListValueManifestId());
        stNode.setAttribute("name", getCodeListTypeName(codeList, agencyIdListValue));
        if (option.isBieGuid()) {
            stNode.setAttribute("id", ID_ATTRIBUTE_PREFIX + codeList.guid());
        }

        Element rtNode = newElement("restriction");
        rtNode.setAttribute("base", codeListRestrictionAttr);
        stNode.addContent(rtNode);

        for (CodeListValueSummaryRecord codeListValue : generationContext.getCodeListValues(codeList)) {
            Element enumeration = newElement("enumeration");
            enumeration.setAttribute("value", codeListValue.value());
            rtNode.addContent(enumeration);
        }

        return stNode;
    }

    public Element handleBBIESCvalue(BbieScSummaryRecord bbieSc, Element aNode) {
        boolean required = bbieSc.cardinality().min() >= 1;
        //Handle gSC[i]
        if (bbieSc.valueConstraint() != null) {
            if (hasLength(bbieSc.valueConstraint().fixedValue())) {
                aNode.setAttribute("fixed", bbieSc.valueConstraint().fixedValue());
            } else if (!required && hasLength(bbieSc.valueConstraint().defaultValue())) {
                // Attribute 'default' is not allowed when use="required" in <xsd:attribute>
                aNode.setAttribute("default", bbieSc.valueConstraint().defaultValue());
            }
        }
        // Generate a DOM Attribute node
        /*
         * Section 3.8.1.22 GenerateSCs #2
         */
        DtScSummaryRecord dtSc = generationContext.getDtSc(bbieSc.basedDtScManifestId());
        DtSummaryRecord dt = generationContext.getDt(dtSc.ownerDtManifestId());
        String representationTerm = dtSc.representationTerm();
        String propertyTerm = dtSc.propertyTerm();
        aNode.setAttribute("name", XmlNameSanitizer.sanitizeNCName(toName(propertyTerm, representationTerm, rt -> {
            if ("Text".equals(rt)) {
                return "";
            }
            if ("Identifier".equals(rt)) {
                return "ID";
            }
            return rt;
        }, false)));

        if (required) {
            aNode.setAttribute("use", "required");
        } else {
            aNode.setAttribute("use", "optional");
        }

        if (option.isBieGuid()) {
            aNode.setAttribute("id", ID_ATTRIBUTE_PREFIX + bbieSc.getGuid());
        }
        setDefinition(aNode, bbieSc.definition(), getNamespace(generationContext, dt.namespaceId()));

        BBIESCDocumentation bieDocumentation =
                new BBIESCDocumentation(bbieSc, dtSc, dt);
        setOptionalDocumentation(aNode, bieDocumentation);

        return aNode;
    }

    public Element setBBIESCType(BbieScSummaryRecord bbieSc, DtScSummaryRecord bdtSc, Element gNode) {
        DtScSummaryRecord dtSc = generationContext.getDtSc(bbieSc.basedDtScManifestId());
        if (dtSc != null) {
            DtScAwdPriSummaryRecord dtScAwdPri =
                    generationContext.findDtScAwdPriByBbieScAndDefaultIsTrue(bbieSc);
            if (dtScAwdPri != null) {
                if (dtScAwdPri.xbtManifestId() != null) {
                    XbtSummaryRecord xbt = generationContext.getXbt(dtScAwdPri.xbtManifestId());

                    String typeName = null;
                    if (hasAnyValuesInFacets(bbieSc.facet())) {
                        typeName = addXbtSimpleType(xbt, bbieSc.facet(), "type_" + bbieSc.getGuid());
                    } else {
                        addXbtSimpleType(xbt);
                    }

                    gNode.setAttribute("type", (typeName != null) ? typeName : xbtTypeRef(xbt));
                }
            }
        }
        return gNode;
    }

    public Element setBBIESCType2(BbieScSummaryRecord bbieSc, DtScSummaryRecord bdtSc, Element gNode) {
        XbtSummaryRecord xbt = generationContext.getXbt(bbieSc.primitiveRestriction().xbtManifestId());

        String typeName = null;
        if (hasAnyValuesInFacets(bbieSc.facet())) {
            typeName = addXbtSimpleType(xbt, bbieSc.facet(), "type_" + bbieSc.getGuid());
        } else {
            addXbtSimpleType(xbt);
        }

        gNode.setAttribute("type", (typeName != null) ? typeName : xbtTypeRef(xbt));

        return gNode;

    }

    public Element generateSCs(BbieSummaryRecord bbie, Element bbieElement,
                               List<BbieScSummaryRecord> bbieScList) {
        Element tNode = bbieElement;
        while (true) {
            if (tNode.getName().equals("simpleType") || tNode.getName().equals("complexType"))
                break;
            List<Element> children = tNode.getChildren();
            tNode = children.get(children.size() - 1);
        }
        List<Element> children = tNode.getChildren();
        for (Element child : children) {
            if (child.getName().equals("simpleContent")) {
                tNode = child.getChildren().get(0);
                break;
            }
        }

        for (int i = 0; i < bbieScList.size(); i++) {
            BbieScSummaryRecord bbieSc = bbieScList.get(i);
            if (bbieSc.cardinality().max() == 0)
                continue;
            Element aNode = newElement("attribute");
            aNode = handleBBIESCvalue(bbieSc, aNode); //Generate a DOM Element Node, handle values

            //Get a code list object
            CodeListSummaryRecord codeList = generationContext.getCodeList(bbieSc);
            if (codeList == null) {
                AgencyIdListSummaryRecord agencyIdList = generationContext.getAgencyIdList(bbieSc);

                if (agencyIdList == null) {
                    DtScSummaryRecord dtSc = generationContext.getDtSc(bbieSc.basedDtScManifestId());

                    if (bbieSc.primitiveRestriction().xbtManifestId() == null)
                        aNode = setBBIESCType(bbieSc, dtSc, aNode);
                    else
                        aNode = setBBIESCType2(bbieSc, dtSc, aNode);
                } else {
                    AgencyIdListValueSummaryRecord agencyIdListValue =
                            generationContext.findAgencyIdListValue(agencyIdList.agencyIdListValueManifestId());
                    String agencyListTypeName = getAgencyListTypeName(agencyIdList, agencyIdListValue);

                    generateAgencyList(agencyIdList, agencyListTypeName);
                    if (StringUtils.hasLength(agencyListTypeName)) {
                        aNode.setAttribute("type", qualified(agencyListTypeName));
                    }
                }
            } else {
                generateCodeList(codeList, bbieSc);

                AgencyIdListValueSummaryRecord agencyIdListValue = generationContext.findAgencyIdListValue(codeList.agencyIdListValueManifestId());
                String codeListTypeName = getCodeListTypeName(codeList, agencyIdListValue);
                if (StringUtils.hasLength(codeListTypeName)) {
                    aNode.setAttribute("type", qualified(codeListTypeName));
                }
            }

            tNode.addContent(aNode);
        }
        return tNode;
    }

    public Element generateAgencyList(AgencyIdListSummaryRecord agencyIdList, String agencyListTypeName) {
        return declareGlobalComponent(CommonComponents.Kind.AGENCY_ID_LIST, key(agencyIdList),
                () -> newAgencyListSimpleType(agencyIdList, agencyListTypeName));
    }

    private Element newAgencyListSimpleType(AgencyIdListSummaryRecord agencyIdList, String agencyListTypeName) {
        Element stNode = newElement("simpleType");

        stNode.setAttribute("name", agencyListTypeName);
        if (option.isBieGuid()) {
            stNode.setAttribute("id", ID_ATTRIBUTE_PREFIX + agencyIdList.guid());
        }

        Element rtNode = newElement("restriction");

        rtNode.setAttribute("base", "xsd:token");
        stNode.addContent(rtNode);

        List<AgencyIdListValueSummaryRecord> agencyIdListValues =
                generationContext.findAgencyIdListValueByAgencyIdListManifestId(agencyIdList.agencyIdListManifestId());

        Namespace namespace = getNamespace(generationContext, agencyIdList.namespaceId());

        for (AgencyIdListValueSummaryRecord agencyIdListValue : agencyIdListValues) {
            Element enumeration = newElement("enumeration");
            rtNode.addContent(enumeration);
            enumeration.setAttribute("value", agencyIdListValue.value());

            if (namespace != null) {
                Element annotation = newElement("annotation");
                Element documentation = newElement("documentation");
                documentation.setAttribute("source", namespace.getURI());

                Element cctsName = new Element("ccts_Name", namespace);
                String name = agencyIdListValue.name();
                cctsName.setText(name);
                documentation.addContent(cctsName);
                if (agencyIdListValue.definition() != null) {
                    Element cctsDefinition = new Element("ccts_Definition", namespace);
                    cctsDefinition.setText(agencyIdListValue.definition().content());
                    documentation.addContent(cctsDefinition);
                }

                annotation.addContent(documentation);
                enumeration.addContent(annotation);
            }
        }

        return stNode;
    }

    /**
     * Moves the global components that several files of a generation request declare into common files.
     * <p>
     * Files joined by {@code xsd:include} must not declare the same global {@code simpleType} (an XBT with a schema
     * definition, a code list, an agency ID list), but each file is generated on its own and declares what it uses.
     * So the files are generated as usual and recorded here, and once all of them are generated the components that
     * a file declares together with a file it is joined to are moved into one common file of their kind, which each
     * file that declared one of them includes. A request with no such component leaves its files as they are, so
     * they are the same as the files generated one by one.
     * <p>
     * A common file has the target namespace of the files that include it, as an {@code xsd:include} requires, so
     * there is one for each kind and namespace. Like the other schema files of a namespace with a prefix, its filename
     * ends with {@code _<prefix>}.
     */
    static class CommonComponents {

        enum Kind {
            DATA_TYPE("CommonDataType"),
            CODE_LIST("CommonCodeList"),
            AGENCY_ID_LIST("CommonAgencyIdList");

            private final String baseName;

            Kind(String baseName) {
                this.baseName = baseName;
            }

            String baseName() {
                return baseName;
            }
        }

        /**
         * A global component that a file declares.
         */
        record Declaration(Kind kind, String key, Element element) {
        }

        /**
         * A generated schema file, whose content is kept to be written again once the request is generated.
         */
        record GeneratedFile(File file, StreamingSchemaWriter body, Element schemaNode, String namespaceUri, String prefix,
                             Set<String> includedFilenames, Collection<Declaration> declarations) {
        }

        /**
         * The components of a kind that the files of a namespace share.
         */
        private record CommonKey(String namespaceUri, Kind kind) {
        }

        private final BiFunction<String, String, String> filenameResolver;
        private final List<GeneratedFile> generatedFiles = new ArrayList<>();

        /**
         * @param filenameResolver gives the base filename (without file extension) of a common file from the identity
         *                         of the file and its name, such as {@code CommonCodeList_adapt}
         */
        CommonComponents(BiFunction<String, String, String> filenameResolver) {
            this.filenameResolver = filenameResolver;
        }

        synchronized void register(GeneratedFile generatedFile) {
            generatedFiles.add(generatedFile);
        }

        /**
         * Moves the components that files joined to each other declare together into common files, and
         * returns the common files, which are none when there is no such component.
         */
        synchronized List<File> asFiles() throws IOException {
            try {
                return moveToCommonFiles();
            } finally {
                generatedFiles.forEach(generatedFile -> generatedFile.body().dispose());
            }
        }

        private List<File> moveToCommonFiles() throws IOException {
            // the components to move, with the prefix of the namespace of the first file that declares each
            Map<CommonKey, Map<String, Declaration>> moved = new LinkedHashMap<>();
            Map<CommonKey, String> prefixes = new LinkedHashMap<>();
            for (Set<GeneratedFile> group : new LinkedHashSet<>(joinedGroups().values())) {
                Map<String, Integer> declaredCount = new LinkedHashMap<>();
                Map<String, Declaration> declarationByKey = new LinkedHashMap<>();
                Map<String, GeneratedFile> firstOwner = new LinkedHashMap<>();
                for (GeneratedFile generatedFile : group) {
                    for (Declaration declaration : generatedFile.declarations()) {
                        declaredCount.merge(declaration.key(), 1, Integer::sum);
                        declarationByKey.putIfAbsent(declaration.key(), declaration);
                        firstOwner.putIfAbsent(declaration.key(), generatedFile);
                    }
                }
                declaredCount.forEach((key, count) -> {
                    if (count > 1) {
                        Declaration declaration = declarationByKey.get(key);
                        GeneratedFile owner = firstOwner.get(key);
                        CommonKey commonKey = new CommonKey(owner.namespaceUri(), declaration.kind());
                        moved.computeIfAbsent(commonKey, k -> new LinkedHashMap<>()).putIfAbsent(key, declaration);
                        prefixes.putIfAbsent(commonKey, owner.prefix());
                    }
                });
            }
            if (moved.isEmpty()) {
                return Collections.emptyList();
            }

            Map<CommonKey, String> filenames = new LinkedHashMap<>();
            moved.keySet().forEach(commonKey -> {
                String prefix = prefixes.get(commonKey);
                String name = commonKey.kind().baseName() + (hasLength(prefix) ? "_" + prefix : "");
                filenames.put(commonKey, filenameResolver.apply(commonKey.namespaceUri() + "|" + commonKey.kind(), name) + ".xsd");
            });

            // A file that declares a moved component takes it from the common file, even when it is not joined
            // to the files that declared it twice, so that the common file does not repeat what the file declares.
            Set<GeneratedFile> changedFiles = new LinkedHashSet<>();
            for (GeneratedFile generatedFile : generatedFiles) {
                for (Declaration declaration : generatedFile.declarations()) {
                    CommonKey commonKey = new CommonKey(generatedFile.namespaceUri(), declaration.kind());
                    Map<String, Declaration> movedOfKind = moved.get(commonKey);
                    if (movedOfKind == null || !movedOfKind.containsKey(declaration.key())) {
                        continue;
                    }
                    declaration.element().detach();
                    if (generatedFile.includedFilenames().add(filenames.get(commonKey))) {
                        insertDirective(generatedFile.schemaNode(), include(filenames.get(commonKey)));
                    }
                    changedFiles.add(generatedFile);
                }
            }
            for (GeneratedFile changedFile : changedFiles) {
                changedFile.body().assemble(changedFile.file());
            }

            List<File> commonFiles = new ArrayList<>();
            for (Map.Entry<CommonKey, Map<String, Declaration>> entry : moved.entrySet()) {
                CommonKey commonKey = entry.getKey();
                String prefix = prefixes.get(commonKey);

                Element schema = new Element("schema", XSD_NAMESPACE);
                schema.addNamespaceDeclaration(XSD_NAMESPACE);
                schema.addNamespaceDeclaration(Namespace.getNamespace(prefix, commonKey.namespaceUri()));
                schema.setAttribute("targetNamespace", commonKey.namespaceUri());
                schema.setAttribute("elementFormDefault", "qualified");
                schema.setAttribute("attributeFormDefault", "unqualified");
                CommonKey dataTypeKey = new CommonKey(commonKey.namespaceUri(), Kind.DATA_TYPE);
                if (commonKey.kind() == Kind.CODE_LIST && filenames.containsKey(dataTypeKey)
                        && refersToCustomType(entry.getValue().values())) {
                    // the base of a code list is an XBT that is declared in the common data type file
                    schema.addContent(include(filenames.get(dataTypeKey)));
                }
                entry.getValue().values().forEach(declaration -> schema.addContent(declaration.element().clone()));

                File commonFile = TempFiles.newFile(filenames.get(commonKey));
                output(new Document(schema), commonFile);
                commonFiles.add(commonFile);
            }
            return commonFiles;
        }

        private static Element include(String schemaLocation) {
            Element include = new Element("include", XSD_NAMESPACE);
            include.setAttribute("schemaLocation", schemaLocation);
            return include;
        }

        /**
         * The files by their names, each with the files joined to it by {@code xsd:include}, directly or not.
         * Only the files of the same group can declare a component twice into one schema.
         */
        private Map<String, Set<GeneratedFile>> joinedGroups() {
            Map<String, Set<GeneratedFile>> groups = new LinkedHashMap<>();
            for (GeneratedFile generatedFile : generatedFiles) {
                Set<GeneratedFile> group = new LinkedHashSet<>(Set.of(generatedFile));
                groups.put(generatedFile.file().getName(), group);
            }
            for (GeneratedFile generatedFile : generatedFiles) {
                for (String includedFilename : generatedFile.includedFilenames()) {
                    Set<GeneratedFile> included = groups.get(includedFilename);
                    Set<GeneratedFile> own = groups.get(generatedFile.file().getName());
                    if (included == null || included == own) {
                        continue;
                    }
                    own.addAll(included);
                    for (GeneratedFile member : own) {
                        groups.put(member.file().getName(), own);
                    }
                }
            }
            return groups;
        }

        private static boolean refersToCustomType(Collection<Declaration> declarations) {
            for (Declaration declaration : declarations) {
                List<Element> nodes = new ArrayList<>();
                nodes.add(declaration.element());
                declaration.element().getDescendants(Filters.element()).forEach(nodes::add);
                for (Element node : nodes) {
                    String base = node.getAttributeValue("base");
                    if (base != null && !base.startsWith(XSD_NAMESPACE.getPrefix() + ":")) {
                        return true;
                    }
                }
            }
            return false;
        }
    }

    private interface BIEMetaData {
        String getEntityTypeCode();

        String getDictionaryEntryName();

        Collection<Definition> getDefinitions();

        String getObjectClassTermName();

        String getPropertyTermName();

        String getRepresentationTermName();

        String getDataTypeTermName();

        String getBusinessTerm();
    }

    private interface SRTMetaData {
        String getReleaseNumber();

        String getVersion();

        String getStateCode();

        String getStatus();

        String getRemark();

        String getCreatedUserName();

        String getLastUpdatedUserName();

        String getOwnerUserName();

        Date getCreationTimestamp();

        Date getLastUpdatedTimestamp();
    }

    private interface CCMetaData {
        CcType ccType();

        String guid();

        int getRevisionNumber();

        NamespaceId getNamespaceId();

        Collection<Definition> getCoreComponentDefinitions();
    }

    private abstract class AbstractBIEDocumentation implements BIEMetaData, SRTMetaData, CCMetaData {

        @Override
        public String getDictionaryEntryName() {
            return null;
        }

        @Override
        public Collection<Definition> getDefinitions() {
            return Collections.emptyList();
        }

        @Override
        public String getObjectClassTermName() {
            return null;
        }

        @Override
        public String getPropertyTermName() {
            return null;
        }

        @Override
        public String getRepresentationTermName() {
            return null;
        }

        @Override
        public String getDataTypeTermName() {
            return null;
        }

        @Override
        public String getBusinessTerm() {
            return null;
        }

        @Override
        public String getReleaseNumber() {
            return null;
        }

        @Override
        public String getVersion() {
            return null;
        }

        @Override
        public String getStateCode() {
            return null;
        }

        @Override
        public String getStatus() {
            return null;
        }

        @Override
        public String getRemark() {
            return null;
        }

        @Override
        public String getCreatedUserName() {
            return null;
        }

        @Override
        public String getLastUpdatedUserName() {
            return null;
        }

        @Override
        public String getOwnerUserName() {
            return null;
        }

        @Override
        public Date getCreationTimestamp() {
            return null;
        }

        @Override
        public Date getLastUpdatedTimestamp() {
            return null;
        }

        @Override
        public String guid() {
            return null;
        }

        @Override
        public int getRevisionNumber() {
            return 0;
        }

        @Override
        public NamespaceId getNamespaceId() {
            return null;
        }

        @Override
        public Collection<Definition> getCoreComponentDefinitions() {
            return Collections.emptyList();
        }
    }

    private class ABIEDocumentation extends AbstractBIEDocumentation {
        private final TopLevelAsbiepSummaryRecord topLevelAsbiep;
        private final AbieSummaryRecord abie;
        private final AccSummaryRecord acc;

        public ABIEDocumentation(
                TopLevelAsbiepSummaryRecord topLevelAsbiep,
                AbieSummaryRecord abie,
                AccSummaryRecord acc) {
            this.topLevelAsbiep = topLevelAsbiep;
            this.abie = abie;
            this.acc = acc;
        }

        @Override
        public String getEntityTypeCode() {
            return "ABIE";
        }

        @Override
        public String getDictionaryEntryName() {
            return acc.den();
        }

        @Override
        public Collection<Definition> getDefinitions() {
            return Arrays.asList(new Definition(abie.definition(), null));
        }

        @Override
        public String getObjectClassTermName() {
            return acc.objectClassTerm();
        }

        @Override
        public String getVersion() {
            return topLevelAsbiep.version();
        }

        @Override
        public String getStatus() {
            return topLevelAsbiep.status();
        }

        @Override
        public String getBusinessTerm() {
            return abie.bizTerm();
        }

        @Override
        public String getRemark() {
            return abie.remark();
        }

        @Override
        public String getCreatedUserName() {
            return abie.created().who().loginId();
        }

        @Override
        public String getLastUpdatedUserName() {
            return abie.lastUpdated().who().loginId();
        }

        @Override
        public Date getCreationTimestamp() {
            return abie.created().when();
        }

        @Override
        public Date getLastUpdatedTimestamp() {
            return abie.lastUpdated().when();
        }

        @Override
        public CcType ccType() {
            return CcType.ACC;
        }

        @Override
        public String guid() {
            return acc.guid().value();
        }

        @Override
        public int getRevisionNumber() {
            return acc.revisionNum();
        }

        @Override
        public NamespaceId getNamespaceId() {
            return acc.namespaceId();
        }

        @Override
        public Collection<Definition> getCoreComponentDefinitions() {
            return (acc.definition() != null) ? Arrays.asList(acc.definition()) : Collections.emptyList();
        }
    }

    private class ASBIEDocumentation extends AbstractBIEDocumentation {
        private final AsbieSummaryRecord asbie;
        private final AsccSummaryRecord ascc;
        private final AccSummaryRecord fromAcc;

        public ASBIEDocumentation(
                AsbieSummaryRecord asbie,
                AsccSummaryRecord ascc,
                AccSummaryRecord fromAcc) {
            this.asbie = asbie;
            this.ascc = ascc;
            this.fromAcc = fromAcc;
        }

        @Override
        public String getEntityTypeCode() {
            return "ASBIE";
        }

        @Override
        public String getDictionaryEntryName() {
            return ascc.den();
        }

        @Override
        public Collection<Definition> getDefinitions() {
            return Arrays.asList(new Definition(asbie.definition(), null));
        }

        @Override
        public String getRemark() {
            return asbie.remark();
        }

        @Override
        public String getCreatedUserName() {
            return asbie.created().who().loginId();
        }

        @Override
        public String getLastUpdatedUserName() {
            return asbie.lastUpdated().who().loginId();
        }

        @Override
        public Date getCreationTimestamp() {
            return asbie.created().when();
        }

        @Override
        public Date getLastUpdatedTimestamp() {
            return asbie.lastUpdated().when();
        }

        @Override
        public CcType ccType() {
            return CcType.ASCC;
        }

        @Override
        public String guid() {
            return ascc.guid().value();
        }

        @Override
        public int getRevisionNumber() {
            return ascc.revisionNum();
        }

        @Override
        public NamespaceId getNamespaceId() {
            return fromAcc.namespaceId();
        }

        @Override
        public Collection<Definition> getCoreComponentDefinitions() {
            return (ascc.definition() != null) ? Arrays.asList(ascc.definition()) : Collections.emptyList();
        }
    }

    private class ASBIEPDocumentation extends AbstractBIEDocumentation {
        private final AsbiepSummaryRecord asbiep;
        private final AsccpSummaryRecord asccp;
        private final TopLevelAsbiepSummaryRecord topLevelAsbiep;

        public ASBIEPDocumentation(
                AsbiepSummaryRecord asbiep,
                AsccpSummaryRecord asccp) {
            this(asbiep, asccp, null);
        }

        public ASBIEPDocumentation(
                AsbiepSummaryRecord asbiep,
                AsccpSummaryRecord asccp,
                TopLevelAsbiepSummaryRecord topLevelAsbiep) {
            this.asbiep = asbiep;
            this.asccp = asccp;
            this.topLevelAsbiep = topLevelAsbiep;
        }

        @Override
        public String getEntityTypeCode() {
            return "ASBIEP";
        }

        @Override
        public String getDictionaryEntryName() {
            return asccp.den();
        }

        @Override
        public Collection<Definition> getDefinitions() {
            return Arrays.asList(new Definition(asbiep.definition(), null));
        }

        @Override
        public String getPropertyTermName() {
            return asccp.propertyTerm();
        }

        @Override
        public String getReleaseNumber() {
            if (topLevelAsbiep != null) {
                return generationContext.findReleaseNumber(topLevelAsbiep.release().releaseId());
            }
            return null;
        }

        @Override
        public String getStateCode() {
            if (topLevelAsbiep != null) {
                return topLevelAsbiep.state().name();
            }
            return null;
        }

        @Override
        public String getOwnerUserName() {
            if (topLevelAsbiep != null) {
                return generationContext.findUserName(topLevelAsbiep.owner().userId());
            }
            return null;
        }

        @Override
        public String getBusinessTerm() {
            return asbiep.bizTerm();
        }

        @Override
        public String getRemark() {
            return asbiep.remark();
        }

        @Override
        public String getCreatedUserName() {
            return asbiep.created().who().loginId();
        }

        @Override
        public String getLastUpdatedUserName() {
            return asbiep.lastUpdated().who().loginId();
        }

        @Override
        public Date getCreationTimestamp() {
            return asbiep.created().when();
        }

        @Override
        public Date getLastUpdatedTimestamp() {
            return asbiep.lastUpdated().when();
        }

        @Override
        public CcType ccType() {
            return CcType.ASCCP;
        }

        @Override
        public String guid() {
            return asccp.guid().value();
        }

        @Override
        public int getRevisionNumber() {
            return asccp.revisionNum();
        }

        @Override
        public NamespaceId getNamespaceId() {
            return asccp.namespaceId();
        }

        @Override
        public Collection<Definition> getCoreComponentDefinitions() {
            return (asccp.definition() != null) ? Arrays.asList(asccp.definition()) : Collections.emptyList();
        }
    }

    private class BBIEDocumentation extends AbstractBIEDocumentation {
        private final BbieSummaryRecord bbie;
        private final BccSummaryRecord bcc;
        private final AccSummaryRecord fromAcc;

        public BBIEDocumentation(
                BbieSummaryRecord bbie,
                BccSummaryRecord bcc,
                AccSummaryRecord fromAcc) {
            this.bbie = bbie;
            this.bcc = bcc;
            this.fromAcc = fromAcc;
        }

        @Override
        public String getEntityTypeCode() {
            return "BBIE";
        }

        @Override
        public String getDictionaryEntryName() {
            return bcc.den();
        }

        @Override
        public Collection<Definition> getDefinitions() {
            return Arrays.asList(new Definition(bbie.definition(), null));
        }

        @Override
        public String getRemark() {
            return bbie.remark();
        }

        @Override
        public String getCreatedUserName() {
            return bbie.created().who().loginId();
        }

        @Override
        public String getLastUpdatedUserName() {
            return bbie.lastUpdated().who().loginId();
        }

        @Override
        public Date getCreationTimestamp() {
            return bbie.created().when();
        }

        @Override
        public Date getLastUpdatedTimestamp() {
            return bbie.lastUpdated().when();
        }

        @Override
        public CcType ccType() {
            return CcType.BCC;
        }

        @Override
        public String guid() {
            return bcc.guid().value();
        }

        @Override
        public int getRevisionNumber() {
            return bcc.revisionNum();
        }

        @Override
        public NamespaceId getNamespaceId() {
            return fromAcc.namespaceId();
        }

        @Override
        public Collection<Definition> getCoreComponentDefinitions() {
            return (bcc.definition() != null) ? Arrays.asList(bcc.definition()) : Collections.emptyList();
        }
    }

    private class BBIEPDocumentation extends AbstractBIEDocumentation {
        private final BbiepSummaryRecord bbiep;
        private final BccpSummaryRecord bccp;

        public BBIEPDocumentation(
                BbiepSummaryRecord bbiep,
                BccpSummaryRecord bccp) {
            this.bbiep = bbiep;
            this.bccp = bccp;
        }

        @Override
        public String getEntityTypeCode() {
            return "BBIEP";
        }

        @Override
        public String getDictionaryEntryName() {
            return bccp.den();
        }

        @Override
        public Collection<Definition> getDefinitions() {
            return Arrays.asList(new Definition(bbiep.definition(), null));
        }

        @Override
        public String getPropertyTermName() {
            return bccp.propertyTerm();
        }

        @Override
        public String getRepresentationTermName() {
            return bccp.representationTerm();
        }

        @Override
        public String getBusinessTerm() {
            return bbiep.bizTerm();
        }

        @Override
        public String getRemark() {
            return bbiep.remark();
        }

        @Override
        public String getCreatedUserName() {
            return bbiep.created().who().loginId();
        }

        @Override
        public String getLastUpdatedUserName() {
            return bbiep.lastUpdated().who().loginId();
        }

        @Override
        public Date getCreationTimestamp() {
            return bbiep.created().when();
        }

        @Override
        public Date getLastUpdatedTimestamp() {
            return bbiep.lastUpdated().when();
        }

        @Override
        public CcType ccType() {
            return CcType.BCCP;
        }

        @Override
        public String guid() {
            return bccp.guid().value();
        }

        @Override
        public int getRevisionNumber() {
            return bccp.revisionNum();
        }

        @Override
        public NamespaceId getNamespaceId() {
            return bccp.namespaceId();
        }

        @Override
        public Collection<Definition> getCoreComponentDefinitions() {
            return (bccp.definition() != null) ? Arrays.asList(bccp.definition()) : Collections.emptyList();
        }
    }

    private class BBIESCDocumentation extends AbstractBIEDocumentation {
        private final BbieScSummaryRecord bbieSc;
        private final DtScSummaryRecord dtSc;
        private final DtSummaryRecord dt;

        public BBIESCDocumentation(
                BbieScSummaryRecord bbieSc,
                DtScSummaryRecord dtSc,
                DtSummaryRecord dt) {
            this.bbieSc = bbieSc;
            this.dtSc = dtSc;
            this.dt = dt;
        }

        @Override
        public String getEntityTypeCode() {
            return "SC";
        }

        @Override
        public String getDictionaryEntryName() {
            return dtSc.den();
        }

        @Override
        public Collection<Definition> getDefinitions() {
            return Arrays.asList(new Definition(bbieSc.definition(), null));
        }

        @Override
        public String getPropertyTermName() {
            return dtSc.propertyTerm();
        }

        @Override
        public String getRepresentationTermName() {
            return dtSc.representationTerm();
        }

        @Override
        public String getBusinessTerm() {
            return bbieSc.bizTerm();
        }

        @Override
        public String getRemark() {
            return bbieSc.remark();
        }

        @Override
        public CcType ccType() {
            return CcType.DT_SC;
        }

        @Override
        public String guid() {
            return dtSc.guid().value();
        }

        @Override
        public int getRevisionNumber() {
            return dtSc.revisionNum();
        }

        @Override
        public NamespaceId getNamespaceId() {
            return dt.namespaceId();
        }

        @Override
        public Collection<Definition> getCoreComponentDefinitions() {
            return (dtSc.definition() != null) ? Arrays.asList(dtSc.definition()) : Collections.emptyList();
        }
    }

    private class BusinessDataTypeDocumentation extends AbstractBIEDocumentation {
        private final DtSummaryRecord dt;

        public BusinessDataTypeDocumentation(DtSummaryRecord dt) {
            this.dt = dt;
        }

        @Override
        public String getEntityTypeCode() {
            return "BDT";
        }

        @Override
        public String getDictionaryEntryName() {
            return dt.den();
        }

        @Override
        public String getDataTypeTermName() {
            return dt.dataTypeTerm();
        }

        @Override
        public CcType ccType() {
            return CcType.DT;
        }

        @Override
        public String guid() {
            return dt.guid().value();
        }

        @Override
        public int getRevisionNumber() {
            return dt.revisionNum();
        }

        @Override
        public NamespaceId getNamespaceId() {
            return dt.namespaceId();
        }

        @Override
        public Collection<Definition> getCoreComponentDefinitions() {
            return (dt.definition() != null) ? Arrays.asList(dt.definition()) : Collections.emptyList();
        }
    }

    /**
     * The name of the type of a code list, which is made from the code list and not from its manifest. So the code list
     * of each release makes the same name, and when a code list of another content makes it too (the same name
     * with other values) it gets a number to differ from the first.
     */
    public String getCodeListTypeName(CodeListSummaryRecord codeList,
                                      AgencyIdListValueSummaryRecord agencyIdListValue) {
        return uniqueTypeName(baseCodeListTypeName(codeList, agencyIdListValue), key(codeList));
    }

    public String getAgencyListTypeName(AgencyIdListSummaryRecord agencyIdList,
                                        AgencyIdListValueSummaryRecord agencyIdListValue) {
        return uniqueTypeName(baseAgencyListTypeName(agencyIdList, agencyIdListValue), key(agencyIdList));
    }

    private String baseCodeListTypeName(CodeListSummaryRecord codeList,
                                        AgencyIdListValueSummaryRecord agencyIdListValue) {
        return Helper.getCodeListTypeName(codeList, agencyIdListValue,
                (name) -> name.contains(" ") ? Utility.toCamelCase(name) : name);
    }

    private String baseAgencyListTypeName(AgencyIdListSummaryRecord agencyIdList,
                                          AgencyIdListValueSummaryRecord agencyIdListValue) {
        return Helper.getAgencyListTypeName(agencyIdList, agencyIdListValue,
                (name) -> name.contains(" ") ? Utility.toCamelCase(name) : name);
    }

    /**
     * Two global types of a namespace can not have the same name, so the first content that makes a name keeps it,
     * and another content that makes it gets the name with a number. The names are kept for all the files of a
     * generation request, if it has any, so that the files joined to each other do not make the same name either.
     */
    private String uniqueTypeName(String baseName, String key) {
        SharedComponentRegistry registry = (generationContext != null) ? generationContext.getSharedComponentRegistry() : null;
        TypeNames names = (registry != null)
                ? registry.sharedComponents(TypeNames.class, TypeNames::new, shared -> Collections.emptyList())
                : typeNames;
        String namespaceUri = (schemaNode != null) ? schemaNode.getAttributeValue("targetNamespace") : null;
        return names.unique((namespaceUri != null) ? namespaceUri : "", baseName, key);
    }

    static class TypeNames {

        private final Map<String, List<String>> keysByName = new HashMap<>();

        synchronized String unique(String namespaceUri, String baseName, String key) {
            List<String> keys = keysByName.computeIfAbsent(namespaceUri + "|" + baseName, k -> new ArrayList<>());
            int index = keys.indexOf(key);
            if (index < 0) {
                keys.add(key);
                index = keys.size() - 1;
            }
            return (index == 0) ? baseName : baseName + "_" + (index + 1);
        }
    }
}
