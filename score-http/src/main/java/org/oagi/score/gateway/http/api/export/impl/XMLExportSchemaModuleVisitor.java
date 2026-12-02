package org.oagi.score.gateway.http.api.export.impl;

import org.oagi.score.gateway.http.common.util.DenUtils;
import org.apache.commons.io.FileUtils;
import org.apache.commons.io.FilenameUtils;
import org.jdom2.CDATA;
import org.jdom2.Document;
import org.jdom2.Element;
import org.jdom2.JDOMException;
import org.jdom2.input.DOMBuilder;
import org.jdom2.input.SAXBuilder;
import org.jdom2.output.Format;
import org.jdom2.output.XMLOutputter;
import org.oagi.score.gateway.http.api.agency_id_management.model.AgencyIdListSummaryRecord;
import org.oagi.score.gateway.http.api.agency_id_management.model.AgencyIdListValueManifestId;
import org.oagi.score.gateway.http.api.agency_id_management.model.AgencyIdListValueSummaryRecord;
import org.oagi.score.gateway.http.api.cc_management.model.CcDocument;
import org.oagi.score.gateway.http.api.cc_management.model.acc.AccSummaryRecord;
import org.oagi.score.gateway.http.api.cc_management.model.ascc.AsccSummaryRecord;
import org.oagi.score.gateway.http.api.cc_management.model.asccp.AsccpSummaryRecord;
import org.oagi.score.gateway.http.api.cc_management.model.bcc.BccSummaryRecord;
import org.oagi.score.gateway.http.api.cc_management.model.bcc.EntityType;
import org.oagi.score.gateway.http.api.cc_management.model.bccp.BccpSummaryRecord;
import org.oagi.score.gateway.http.api.cc_management.model.dt.DtAwdPriSummaryRecord;
import org.oagi.score.gateway.http.api.cc_management.model.dt.DtManifestId;
import org.oagi.score.gateway.http.api.cc_management.model.dt.DtSummaryRecord;
import org.oagi.score.gateway.http.api.cc_management.model.dt_sc.DtScAwdPriSummaryRecord;
import org.oagi.score.gateway.http.api.cc_management.model.dt_sc.DtScManifestId;
import org.oagi.score.gateway.http.api.cc_management.model.dt_sc.DtScSummaryRecord;
import org.oagi.score.gateway.http.api.cc_management.model.seq_key.SeqKeySupportable;
import org.oagi.score.gateway.http.api.code_list_management.model.CodeListSummaryRecord;
import org.oagi.score.gateway.http.api.export.model.*;
import org.oagi.score.gateway.http.api.module_management.model.ModuleCcDocument;
import org.oagi.score.gateway.http.api.namespace_management.model.NamespaceId;
import org.oagi.score.gateway.http.api.namespace_management.model.NamespaceSummaryRecord;
import org.oagi.score.gateway.http.common.ScoreConstants;
import org.oagi.score.gateway.http.common.helper.Context;
import org.oagi.score.gateway.http.common.util.Utility;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Scope;
import org.springframework.util.StringUtils;
import org.xml.sax.SAXException;

import javax.xml.parsers.DocumentBuilder;
import java.io.*;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import static org.oagi.score.gateway.http.api.cc_management.model.acc.OagisComponentType.Extension;
import static org.oagi.score.gateway.http.common.util.StringUtils.hasLength;
import static org.springframework.beans.factory.config.BeanDefinition.SCOPE_PROTOTYPE;

@Scope(SCOPE_PROTOTYPE)
public class XMLExportSchemaModuleVisitor implements ExportSchemaModuleVisitor {

    private static final String ID_ATTIBUTE_PREFIX = "_";
    private final Logger logger = LoggerFactory.getLogger(getClass());

    private SchemaModule schemaModule;
    private File baseDir;

    private Document document;
    private Element rootElement;
    private org.jdom2.Namespace targetNamespace;
    private final Map<String, org.jdom2.Namespace> declaredNamespacesByUri = new HashMap<>();
    private File moduleFile;
    private final org.jdom2.Namespace OAGI_NS = org.jdom2.Namespace.getNamespace("", ScoreConstants.OAGI_NS);
    private final org.jdom2.Namespace XSD_NS = org.jdom2.Namespace.getNamespace("xsd", "http://www.w3.org/2001/XMLSchema");

    private final CcDocument ccDocument;
    private final SchemaNamingStrategy namingStrategy;

    public XMLExportSchemaModuleVisitor(CcDocument ccDocument) {
        this(ccDocument, new XmlSchemaNamingStrategy());
    }

    public XMLExportSchemaModuleVisitor(CcDocument ccDocument, SchemaNamingStrategy namingStrategy) {
        this.ccDocument = ccDocument;
        this.namingStrategy = namingStrategy;
    }

    public void setBaseDirectory(File baseDirectory) throws IOException {
        this.baseDir = baseDirectory.getCanonicalFile();
    }

    private org.jdom2.Namespace getNamespace(SchemaModule schemaModule) {
        return schemaModule.getNamespace().asJdom2Namespace();
    }

    private boolean shouldEmitCctsAnnotationElements() {
        return targetNamespace != null && ScoreConstants.OAGI_NS.equals(targetNamespace.getURI());
    }

    public void startSchemaModule(SchemaModule schemaModule) throws Exception {
        this.schemaModule = schemaModule;
        this.document = createDocument();

        Element schemaElement = new Element("schema", XSD_NS);
        this.targetNamespace = getNamespace(schemaModule);
        declaredNamespacesByUri.clear();
        declaredNamespacesByUri.put(targetNamespace.getURI(), targetNamespace);
        schemaElement.addNamespaceDeclaration(targetNamespace);
        schemaModule.getAdditionalNamespaces().stream().forEach(e -> {
            org.jdom2.Namespace namespace = resolveNamespace(e);
            if (!targetNamespace.getURI().equals(namespace.getURI())) {
                schemaElement.addNamespaceDeclaration(namespace);
            }
        });
        schemaElement.setAttribute("targetNamespace", targetNamespace.getURI());
        schemaElement.setAttribute("elementFormDefault", "qualified");
        schemaElement.setAttribute("attributeFormDefault", "unqualified");
        String versionNum = schemaModule.getVersionNum();
        if (StringUtils.hasLength(versionNum)) {
            schemaElement.setAttribute("version", versionNum);
        }

        this.document.addContent(schemaElement);
        this.rootElement = schemaElement;

        moduleFile = ExportFilePaths.moduleFile(baseDir, schemaModule.getPath(), ".xsd");
    }

    private Document createDocument() {
        return createDocument(null);
    }

    private Document createDocument(byte[] content) {
        return createDocument(content, true);
    }

    private Document createDocument(byte[] content, boolean namespaceAware) {
        DocumentBuilder documentBuilder = Context.documentBuilder(namespaceAware);
        org.w3c.dom.Document document;
        if (content == null) {
            document = documentBuilder.newDocument();
        } else {
            try (InputStream inputStream = new BufferedInputStream(new ByteArrayInputStream(content))) {
                document = documentBuilder.parse(inputStream);
            } catch (IOException e) {
                throw new IllegalArgumentException("I/O error", e);
            } catch (SAXException e) {
                throw new IllegalArgumentException("Invalid XML content", e);
            }
        }

        DOMBuilder jdomBuilder = new DOMBuilder();
        return jdomBuilder.build(document);
    }

    private Element text2Element(String text) throws IOException, JDOMException {
        SAXBuilder builder = new SAXBuilder();
        return builder.build(new StringReader(text)).getRootElement();
    }

    public void visitIncludeModule(SchemaModule includeSchemaModule) throws Exception {
        Element includeElement = new Element("include", XSD_NS);
        String schemaLocation = getRelativeSchemaLocation(includeSchemaModule);
        includeElement.setAttribute("schemaLocation", schemaLocation);
        rootElement.addContent(includeElement);

        org.jdom2.Namespace namespace = resolveNamespace(includeSchemaModule.getNamespace());
        if (!targetNamespace.getURI().equals(namespace.getURI())) {
            this.rootElement.addNamespaceDeclaration(namespace);
        }
    }

    public void visitImportModule(SchemaModule importSchemaModule) throws Exception {
        Element importElement = new Element("import", XSD_NS);
        String schemaLocation = getRelativeSchemaLocation(importSchemaModule);
        importElement.setAttribute("schemaLocation", schemaLocation);
        importElement.setAttribute("namespace", importSchemaModule.getNamespace().getNamespaceUri());
        rootElement.addContent(importElement);

        org.jdom2.Namespace namespace = resolveNamespace(importSchemaModule.getNamespace());
        if (!targetNamespace.getURI().equals(namespace.getURI())) {
            this.rootElement.addNamespaceDeclaration(namespace);
        }
    }

    public void visitAgencyId(AgencyId agencyId) throws Exception {
        // ContentType part
        Element simpleTypeElement = new Element("simpleType", XSD_NS);
        rootElement.addContent(simpleTypeElement);

        String agencyIdName = agencyId.getName();
        simpleTypeElement.setAttribute("name", agencyIdName + "ContentType");
        simpleTypeElement.setAttribute("id", ID_ATTIBUTE_PREFIX + agencyId.getGuid());

        Element unionElement = new Element("union", XSD_NS);
        String agencyIdTypeName = attachNamespacePrefixIfExists(
                agencyIdName + "ContentEnumerationType", agencyId.getNamespaceId());
        unionElement.setAttribute("memberTypes", "xsd:token " + agencyIdTypeName);
        simpleTypeElement.addContent(unionElement);

        // ContentEnumerationType part
        Element enumerationTypeElement = new Element("simpleType", XSD_NS);
        rootElement.addContent(enumerationTypeElement);

        enumerationTypeElement.setAttribute("name", agencyIdName + "ContentEnumerationType");
        enumerationTypeElement.setAttribute("id", ID_ATTIBUTE_PREFIX + agencyId.getEnumGuid());

        Element restrictionElement = new Element("restriction", XSD_NS);
        enumerationTypeElement.addContent(restrictionElement);

        restrictionElement.setAttribute("base", "xsd:token");

        for (AgencyIdListValueSummaryRecord value : agencyId.getValues()) {
            Element enumerationElement = new Element("enumeration", XSD_NS);
            restrictionElement.addContent(enumerationElement);

            enumerationElement.setAttribute("value", value.value());

            if (!shouldEmitCctsAnnotationElements()) {
                continue;
            }

            Element annotationElement = new Element("annotation", XSD_NS);
            enumerationElement.addContent(annotationElement);

            Element documentationElement = new Element("documentation", XSD_NS);
            annotationElement.addContent(documentationElement);

            documentationElement.setAttribute("source", ScoreConstants.OAGI_NS);

            Element cctsNameElement = new Element("ccts_Name", OAGI_NS);
            documentationElement.addContent(cctsNameElement);

            cctsNameElement.setText(value.name());

            if (value.definition() != null) {
                String definition = value.definition().content();
                if (hasLength(definition)) {
                    Element cctsDefinitionElement = new Element("ccts_Definition", OAGI_NS);
                    documentationElement.addContent(cctsDefinitionElement);
                    cctsDefinitionElement.setText(definition);
                }
            }
        }
    }

    public void visitCodeList(SchemaCodeList schemaCodeList) throws Exception {
        String name = schemaCodeList.getName();
        if (schemaCodeList.getEnumTypeGuid() != null) {
            Element codeListElement = new Element("simpleType", XSD_NS);
            codeListElement.setAttribute("name", name + "EnumerationType");
            codeListElement.setAttribute("id", ID_ATTIBUTE_PREFIX + schemaCodeList.getEnumTypeGuid());

            addRestriction(codeListElement, schemaCodeList.getValues());
            rootElement.addContent(codeListElement);

            codeListElement = new Element("simpleType", XSD_NS);
            codeListElement.setAttribute("name", name + "ContentType");
            codeListElement.setAttribute("id", ID_ATTIBUTE_PREFIX + schemaCodeList.getGuid());
            Element unionElement = new Element("union", XSD_NS);
            SchemaCodeList baseCodeList = schemaCodeList.getBaseCodeList();
            if (baseCodeList == null) {
                unionElement.setAttribute("memberTypes", attachNamespacePrefixIfExists(
                        name + "EnumerationType", schemaCodeList.getNamespaceId()) + " xsd:token");
            } else {
                unionElement.setAttribute("memberTypes", attachNamespacePrefixIfExists(
                        baseCodeList.getName() + "ContentType", baseCodeList.getNamespaceId()) + " xsd:token");
            }
            codeListElement.addContent(unionElement);
            rootElement.addContent(codeListElement);

        } else {
            Element codeListElement = new Element("simpleType", XSD_NS);
            codeListElement.setAttribute("name", name + "ContentType");
            codeListElement.setAttribute("id", ID_ATTIBUTE_PREFIX + schemaCodeList.getGuid());
            Collection<String> values = schemaCodeList.getValues();
            if (values.isEmpty()) {
                Element restrictionElement = new Element("restriction", XSD_NS);
                restrictionElement.setAttribute("base", "xsd:normalizedString");
                codeListElement.addContent(restrictionElement);
            } else {
                addRestriction(codeListElement, values);
            }
            rootElement.addContent(codeListElement);
        }
    }

    public void visitXBTSimpleType(XBTSimpleType xbtSimpleType) throws Exception {
        Element simpleTypeElement = new Element("simpleType", XSD_NS);
        String name = xbtSimpleType.getName();
        simpleTypeElement.setAttribute("name", name);
        simpleTypeElement.setAttribute("id", ID_ATTIBUTE_PREFIX + xbtSimpleType.getGuid());

        String schemaDefinition = xbtSimpleType.getSchemaDefinition();
        schemaDefinition =
                "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n" +
                        "<xsd:schema xmlns:xsd=\"http://www.w3.org/2001/XMLSchema\">" +
                        schemaDefinition +
                        "</xsd:schema>";

        Document document = createDocument(schemaDefinition.getBytes());
        for (Element child : document.getRootElement().getChildren()) {
            child = child.clone();
            simpleTypeElement.addContent(child);
        }

        rootElement.addContent(simpleTypeElement);
    }

    public void visitBDTSimpleType(BDTSimpleType bdtSimpleType) throws Exception {
        Element simpleTypeElement = new Element("simpleType", XSD_NS);
        String name = bdtSimpleType.getName();
        simpleTypeElement.setAttribute("name", name);
        simpleTypeElement.setAttribute("id", ID_ATTIBUTE_PREFIX + bdtSimpleType.getGuid());

        if (bdtSimpleType.isDefaultBDT()) {
            setDocumentation(simpleTypeElement, bdtSimpleType);
        }
        setRestriction(simpleTypeElement, bdtSimpleType);

        rootElement.addContent(simpleTypeElement);
    }

    private void setDocumentation(Element typeElement, BDTSimple bdtSimple) {
        if (!shouldEmitCctsAnnotationElements()) {
            return;
        }

        DtSummaryRecord dataType = bdtSimple.getDataType();

        Element annotationElement = new Element("annotation", XSD_NS);
        typeElement.addContent(annotationElement);

        Element documentationElement = new Element("documentation", XSD_NS);
        annotationElement.addContent(documentationElement);

        documentationElement.setAttribute("lang", "en", org.jdom2.Namespace.XML_NAMESPACE);

        String den = dataType.den();

        if (bdtSimple.isDefaultBDT()) {
            Element ccts_UniqueID = new Element("ccts_UniqueID", OAGI_NS);
            documentationElement.addContent(ccts_UniqueID);
            String uniqueId = den.substring(den.indexOf('_') + 1, den.indexOf(". Type"));
            ccts_UniqueID.setText(uniqueId);

            Element ccts_VersionID = new Element("ccts_VersionID", OAGI_NS);
            documentationElement.addContent(ccts_VersionID);
            ccts_VersionID.setText("1.0");

            Element ccts_DictionaryEntryName = new Element("ccts_DictionaryEntryName", OAGI_NS);
            documentationElement.addContent(ccts_DictionaryEntryName);
            String dictionaryEntryName = den.replaceAll("_" + uniqueId, "");
            ccts_DictionaryEntryName.setText(dictionaryEntryName);
        } else {
            Element ccts_UniqueID = new Element("ccts_UniqueID", OAGI_NS);
            documentationElement.addContent(ccts_UniqueID);
            ccts_UniqueID.setText("BDT000000");

            Element ccts_CategoryCode = new Element("ccts_CategoryCode", OAGI_NS);
            documentationElement.addContent(ccts_CategoryCode);
            ccts_CategoryCode.setText("BDT");

            Element ccts_DictionaryEntryName = new Element("ccts_DictionaryEntryName", OAGI_NS);
            documentationElement.addContent(ccts_DictionaryEntryName);
            ccts_DictionaryEntryName.setText(den);

            Element ccts_VersionID = new Element("ccts_VersionID", OAGI_NS);
            documentationElement.addContent(ccts_VersionID);
            ccts_VersionID.setText("1.0");
        }

        if (dataType.definition() != null) {
            String definition = dataType.definition().content();
            if (hasLength(definition)) {
                Element ccts_Definition = new Element("ccts_Definition", OAGI_NS);
                documentationElement.addContent(ccts_Definition);
                ccts_Definition.setText(definition);
            }
        }

        Element ccts_DataTypeTermName = new Element("ccts_DataTypeTermName", OAGI_NS);
        documentationElement.addContent(ccts_DataTypeTermName);
        String dataTypeTerm = dataType.dataTypeTerm();
        ccts_DataTypeTermName.setText(dataTypeTerm);

        String qualifier = dataType.qualifier();
        if (StringUtils.hasLength(qualifier)) {
            Element ccts_QualifierTerm = new Element("ccts_QualifierTerm", OAGI_NS);
            documentationElement.addContent(ccts_QualifierTerm);
            ccts_QualifierTerm.setText(qualifier);
        }
    }

    private void setRestriction(Element simpleTypeElement, BDTSimpleType bdtSimpleType) {
        Element targetElement;
        if (bdtSimpleType.isTimepointCDT() && bdtSimpleType.isBaseDT_CDT() && bdtSimpleType.count_BDT_PRI_RESTRI() > 1) {
            Element unionElement = new Element("union", XSD_NS);
            simpleTypeElement.addContent(unionElement);

            String memberTypes = String.join(" ",
                    bdtSimpleType.getXbtBuiltInTypes().stream()
                            .filter(e -> !"xsd:token".equals(e))
                            .map(e -> {
                                if (e.startsWith(XSD_NS.getPrefix())) {
                                    return e;
                                }
                                if (!hasLength(targetNamespace.getPrefix())) {
                                    return e;
                                }
                                return targetNamespace.getPrefix() + ":" + e;
                            })
                            .collect(Collectors.toList())
            );
            unionElement.setAttribute("memberTypes", memberTypes);
            simpleTypeElement.setAttribute("final", "union");

            targetElement = unionElement;

            setDocumentationForRestrictionOrUnionOrExtension(targetElement, bdtSimpleType, true);
        } else {
            Element restrictionElement = new Element("restriction", XSD_NS);
            simpleTypeElement.addContent(restrictionElement);
            String name = bdtSimpleType.getName();

            DtAwdPriSummaryRecord selectedDtAwdPri = getSelectedDtAwdPri(bdtSimpleType);
            if (selectedDtAwdPri.codeListManifestId() != null) {
                restrictionElement.setAttribute("base", getCodeListName(bdtSimpleType) + "ContentType");
            } else if (selectedDtAwdPri.agencyIdListManifestId() != null) {
                restrictionElement.setAttribute("base", getAgencyIdName(bdtSimpleType) + "ContentType");
            } else {
                if (bdtSimpleType.isDefaultBDT()) {
                    String xbtName = bdtSimpleType.getXbtName();
                    // TODO:
                    // xbtName = attachNamespacePrefixIfExists(xbtName, xbt.getNamespaceId());
                    if (!xbtName.startsWith(XSD_NS.getPrefix()) && hasLength(targetNamespace.getPrefix())) {
                        xbtName = targetNamespace.getPrefix() + ":" + xbtName;
                    }
                    restrictionElement.setAttribute("base", xbtName);
                } else {
                    DtSummaryRecord baseDataType = bdtSimpleType.getBaseDataType();
                    restrictionElement.setAttribute("base", attachNamespacePrefixIfExists(
                            bdtSimpleType.getBaseDTName(), baseDataType.namespaceId()));
                }
            }

            targetElement = restrictionElement;

            if (selectedDtAwdPri.codeListManifestId() == null &&
                    selectedDtAwdPri.agencyIdListManifestId() == null) {
                setDocumentationForRestrictionOrUnionOrExtension(targetElement, bdtSimpleType, false);
            }
        }
    }

    private void setDocumentationForRestrictionOrUnionOrExtension(Element extensionElement, BDTSimple bdtSimple, boolean union) {
        if (!shouldEmitCctsAnnotationElements()) {
            return;
        }

        DtSummaryRecord dataType = bdtSimple.getDataType();

        Element annotationElement = new Element("annotation", XSD_NS);
        extensionElement.addContent(annotationElement);

        Element documentationElement = new Element("documentation", XSD_NS);
        annotationElement.addContent(documentationElement);

        if (dataType.definition() != null) {
            String definitionSource = dataType.definition().source();
            if (StringUtils.hasLength(definitionSource)) {
                documentationElement.setAttribute("source", definitionSource);
            }
        }

        Element ccts_ContentComponentValueDomain = new Element("ccts_ContentComponentValueDomain", OAGI_NS);
        documentationElement.addContent(ccts_ContentComponentValueDomain);

        String contentComponentDefinition = dataType.contentComponentDefinition();
        if (hasLength(contentComponentDefinition)) {
            Element ccts_Definition = new Element("ccts_Definition", OAGI_NS);
            ccts_ContentComponentValueDomain.addContent(ccts_Definition);
            ccts_Definition.setText(contentComponentDefinition);
        }

        DtAwdPriSummaryRecord selectedDtAwdPri = getSelectedDtAwdPri(bdtSimple);
        if (selectedDtAwdPri != null) {
            boolean defaultIndicator;
            DtSummaryRecord cdt = getCDT(bdtSimple.getBdtManifestId());
            if (cdt != null) {
                DtAwdPriSummaryRecord cdtAwdPri =
                        this.ccDocument.getDtAwdPriList(cdt.dtManifestId()).stream()
                                .filter(e -> e.isDefault())
                                .findAny().orElse(null);
                defaultIndicator = cdtAwdPri != null && isSamePrimitive(selectedDtAwdPri, cdtAwdPri);
            } else {
                defaultIndicator = false;
            }

            Element ccts_DefaultIndicator = new Element("ccts_DefaultIndicator", OAGI_NS);
            ccts_ContentComponentValueDomain.addContent(ccts_DefaultIndicator);
            ccts_DefaultIndicator.setText(defaultIndicator ? "True" : "False");

            Element ccts_PrimitiveTypeName = new Element("ccts_PrimitiveTypeName", OAGI_NS);
            ccts_ContentComponentValueDomain.addContent(ccts_PrimitiveTypeName);
            String primitiveTypeName = selectedDtAwdPri.cdtPriName();
            ccts_PrimitiveTypeName.setText(primitiveTypeName);
        }
    }

    private DtAwdPriSummaryRecord getSelectedDtAwdPri(BDTSimple bdtSimple) {
        DtSummaryRecord dt = ccDocument.getDt(bdtSimple.getBdtManifestId());
        List<DtAwdPriSummaryRecord> dtAwdPriList = ccDocument.getDtAwdPriList(dt.dtManifestId());

        List<DtAwdPriSummaryRecord> agencyIdDtAwdPriList = dtAwdPriList.stream()
                .filter(e -> e.agencyIdListManifestId() != null)
                .collect(Collectors.toList());
        if (agencyIdDtAwdPriList.size() > 1) {
            throw new IllegalStateException();
        }
        if (!agencyIdDtAwdPriList.isEmpty()) {
            return agencyIdDtAwdPriList.get(0);
        }

        List<DtAwdPriSummaryRecord> codeListDtAwdPriList = dtAwdPriList.stream()
                .filter(e -> e.codeListManifestId() != null)
                .collect(Collectors.toList());
        if (codeListDtAwdPriList.size() > 1) {
            throw new IllegalStateException();
        }
        if (!codeListDtAwdPriList.isEmpty()) {
            return codeListDtAwdPriList.get(0);
        }

        List<DtAwdPriSummaryRecord> defaultDtAwdPriList = dtAwdPriList.stream()
                .filter(DtAwdPriSummaryRecord::isDefault)
                .collect(Collectors.toList());
        if (defaultDtAwdPriList.size() != 1) {
            throw new IllegalStateException();
        }
        return defaultDtAwdPriList.get(0);
    }

    private boolean isSamePrimitive(DtAwdPriSummaryRecord dtAwdPri, DtAwdPriSummaryRecord cdtAwdPri) {
        if (dtAwdPri.dtAwdPriId().equals(cdtAwdPri.dtAwdPriId())) {
            return true;
        }

        if (dtAwdPri.xbtManifestId() != null && cdtAwdPri.xbtManifestId() != null) {
            return dtAwdPri.xbtName().equals(cdtAwdPri.xbtName());
        } else if (dtAwdPri.codeListManifestId() != null && cdtAwdPri.codeListManifestId() != null) {
            return dtAwdPri.codeListName().equals(cdtAwdPri.codeListName());
        } else if (dtAwdPri.agencyIdListManifestId() != null && cdtAwdPri.agencyIdListManifestId() != null) {
            return dtAwdPri.agencyIdListName().equals(cdtAwdPri.agencyIdListName());
        }

        return false;
    }

    private DtSummaryRecord getCDT(DtManifestId dtManifestId) {
        DtSummaryRecord dt = ccDocument.getDt(dtManifestId);
        if (dt.basedDtManifestId() == null) {
            return dt;
        }
        return getCDT(dt.basedDtManifestId());
    }

    private String getCodeListName(BDTSimpleType bdtSimpleType) {
        DtAwdPriSummaryRecord selectedDtAwdPri = getSelectedDtAwdPri(bdtSimpleType);
        if (selectedDtAwdPri.codeListManifestId() == null) {
            throw new IllegalStateException();
        }
        CodeListSummaryRecord codeList = ccDocument.getCodeList(
                selectedDtAwdPri.codeListManifestId());
        String codeListName = namingStrategy.codeListName(codeList);
        return attachNamespacePrefixIfExists(codeListName, codeList.namespaceId());
    }

    public String getAgencyIdName(BDTSimpleType bdtSimpleType) {
        DtAwdPriSummaryRecord selectedDtAwdPri = getSelectedDtAwdPri(bdtSimpleType);
        if (selectedDtAwdPri.agencyIdListManifestId() == null) {
            throw new IllegalStateException();
        }

        AgencyIdListSummaryRecord agencyIdList = ccDocument.getAgencyIdList(
                selectedDtAwdPri.agencyIdListManifestId());
        String agencyIdListName = namingStrategy.agencyIdListName(agencyIdList);
        return attachNamespacePrefixIfExists(agencyIdListName, agencyIdList.namespaceId());
    }


    public void visitBDTSimpleContent(BDTSimpleContent bdtSimpleContent) throws Exception {
        Element complexTypeElement = new Element("complexType", XSD_NS);
        complexTypeElement.setAttribute("name", bdtSimpleContent.getName());
        complexTypeElement.setAttribute("id", ID_ATTIBUTE_PREFIX + bdtSimpleContent.getGuid());

        setDocumentation(complexTypeElement, bdtSimpleContent);
        setSimpleContent(complexTypeElement, bdtSimpleContent);

        rootElement.addContent(complexTypeElement);
    }

    private void setSimpleContent(Element complexTypeElement, BDTSimpleContent bdtSimpleContent) {
        Element simpleContentElement = new Element("simpleContent", XSD_NS);
        complexTypeElement.addContent(simpleContentElement);

        Element extensionElement = new Element("extension", XSD_NS);
        setDocumentationForRestrictionOrUnionOrExtension(extensionElement, bdtSimpleContent, false);

        String baseName = bdtSimpleContent.getBaseDTName();
        String name = bdtSimpleContent.getName();
        if (bdtSimpleContent.isDefaultBDT()) {
            String xbtName = bdtSimpleContent.getXbtName();
            // TODO:
            // xbtName = attachNamespacePrefixIfExists(xbtName, xbt.getNamespaceId());
            if (!xbtName.startsWith(XSD_NS.getPrefix()) && hasLength(targetNamespace.getPrefix())) {
                xbtName = targetNamespace.getPrefix() + ":" + xbtName;
            }
            extensionElement.setAttribute("base", xbtName);
        } else {
            DtSummaryRecord baseDataType = bdtSimpleContent.getBaseDataType();
            extensionElement.setAttribute("base", attachNamespacePrefixIfExists(
                    baseName, baseDataType.namespaceId()));
        }

        List<BDTSC> dtScList;
        if (baseName.endsWith("CodeContentType")) {
            dtScList = bdtSimpleContent.getDtScList();
        } else {
            dtScList = new ArrayList();
            for (BDTSC dtSc : bdtSimpleContent.getDtScList()) {
                if (bdtSimpleContent.isDefaultBDT() || !dtSc.hasBasedBDTSC()) {
                    dtScList.add(dtSc);
                }
            }
        }

        for (BDTSC dtSc : dtScList) {
            Element attributeElement = new Element("attribute", XSD_NS);

            String attrName = dtSc.getName();
            attributeElement.setAttribute("name", attrName);

            String typeName = dtSc.getTypeName();
            attributeElement.setAttribute("type", attachNamespacePrefixIfExists(
                    typeName, dtSc.getNamespaceId()));

            String useVal;
            if (bdtSimpleContent.isDefaultBDT() && "timeZoneCode".equals(name)) {
                useVal = "required";
            } else {
                int useInt = dtSc.getMinCardinality() * 2 + dtSc.getMaxCardinality();
                useVal = getUseAttributeValue(useInt);
            }
            if (bdtSimpleContent.isDefaultBDT() && useVal == null) {
                useVal = "optional";
            }

            if (useVal != null) {
                attributeElement.setAttribute("use", useVal);
            }

            attributeElement.setAttribute("id", ID_ATTIBUTE_PREFIX + dtSc.getGuid());

            if (!schemaModule.getPath().contains("Meta")) {
                setDocumentationForBdtSc(attributeElement, bdtSimpleContent, dtSc);
            }

            extensionElement.addContent(attributeElement);
        }

        simpleContentElement.addContent(extensionElement);
    }

    /**
     * The name of an Agency ID List that states the agency, the ID and the version of the list, such as
     * {@code clm63055D16B_AgencyIdentification}. A list may be named otherwise.
     */
    static final Pattern AGENCY_ID_LIST_NAME = Pattern.compile("clm([0-9])([^D_]+)(D[^_]*)_.*");

    private void setDocumentationForBdtSc(Element attributeElement, BDTSimple bdtSimple, BDTSC dtSc) {
        if (!shouldEmitCctsAnnotationElements()) {
            return;
        }

        Element annotationElement = new Element("annotation", XSD_NS);
        attributeElement.addContent(annotationElement);

        DtScSummaryRecord bdtSc = dtSc.getDtSc();

        Element documentationElement = new Element("documentation", XSD_NS);
        annotationElement.addContent(documentationElement);

        documentationElement.setAttribute("lang", "en", org.jdom2.Namespace.XML_NAMESPACE);

        if (bdtSc.definition() != null) {
            String definitionSource = bdtSc.definition().source();
            if (StringUtils.hasLength(definitionSource)) {
                documentationElement.setAttribute("source", definitionSource);
            }
        }

        Element ccts_Cardinality = new Element("ccts_Cardinality", OAGI_NS);
        documentationElement.addContent(ccts_Cardinality);

        if (dtSc.getCodeList() != null && dtSc.getCodeList().name().equals("clm6DateTimeFormatCode1_DateTimeFormatCode")) {
            ccts_Cardinality.setText("1..1");
        } else {
            ccts_Cardinality.setText(bdtSc.cardinality().min() + ".." + bdtSc.cardinality().max());
        }

        Element ccts_DictionaryEntryName = new Element("ccts_DictionaryEntryName", OAGI_NS);
        documentationElement.addContent(ccts_DictionaryEntryName);

        String dataTypeTerm = bdtSimple.getDataType().dataTypeTerm();
        String propertyTerm = bdtSc.propertyTerm();
        String representationTerm = bdtSc.representationTerm();
        String dictionaryEntryName = DenUtils.dtScQualifiedDen(dataTypeTerm, propertyTerm, representationTerm);
        ccts_DictionaryEntryName.setText(dictionaryEntryName);

        if (bdtSc.definition() != null) {
            String definition = bdtSc.definition().content();
            if (hasLength(definition)) {
                Element ccts_Definition = new Element("ccts_Definition", OAGI_NS);
                documentationElement.addContent(ccts_Definition);
                ccts_Definition.setText(definition);
            }
        }

        Element ccts_PropertyTermName = new Element("ccts_PropertyTermName", OAGI_NS);
        documentationElement.addContent(ccts_PropertyTermName);
        ccts_PropertyTermName.setText(propertyTerm);

        Element ccts_RepresentationTermName = new Element("ccts_RepresentationTermName", OAGI_NS);
        documentationElement.addContent(ccts_RepresentationTermName);
        ccts_RepresentationTermName.setText(representationTerm);

        Element ccts_DataTypeTermName = new Element("ccts_DataTypeTermName", OAGI_NS);
        documentationElement.addContent(ccts_DataTypeTermName);
        ccts_DataTypeTermName.setText(dataTypeTerm);

        Element ccts_SupplementaryComponentValueDomain = new Element("ccts_SupplementaryComponentValueDomain", OAGI_NS);
        documentationElement.addContent(ccts_SupplementaryComponentValueDomain);

        DtScAwdPriSummaryRecord defaultDtScAwdPri = dtSc.getDtScAwdPri();
        if (defaultDtScAwdPri != null) {
            DtScSummaryRecord cdtSc = getCDTSC(dtSc.getDtSc().dtScManifestId());
            Element ccts_DefaultIndicator = new Element("ccts_DefaultIndicator", OAGI_NS);
            ccts_SupplementaryComponentValueDomain.addContent(ccts_DefaultIndicator);
            boolean defaultIndicator;
            if (cdtSc != null) {
                DtScAwdPriSummaryRecord cdtScAwdPri =
                        this.ccDocument.getDtScAwdPriList(cdtSc.dtScManifestId()).stream()
                                .filter(e -> e.isDefault())
                                .findAny().orElse(null);

                defaultIndicator = cdtScAwdPri.cdtPriName().equals(defaultDtScAwdPri.cdtPriName());
            } else {

                // For CDT_SCs not defined in CCTS, the corresponding CDT is identified through the Representation Term,
                // and the default status is determined based on the CDT_AWD_PRI.
                List<DtSummaryRecord> dtList = ccDocument.getDtList();
                DtSummaryRecord cdtByRepresentationTerm = dtList.stream()
                        .filter(e -> e.library().name().equals("CCTS Data Type Catalogue v3") &&
                                e.release().releaseNum().equals("3.1"))
                        .filter(e -> e.dataTypeTerm().equals(dtSc.getDtSc().representationTerm()))
                        .filter(e -> e.basedDtManifestId() == null)
                        .findAny().orElse(null);
                DtAwdPriSummaryRecord defaultCdtAwdPri = null;
                if (cdtByRepresentationTerm != null) {
                    defaultCdtAwdPri = this.ccDocument.getDtAwdPriList(cdtByRepresentationTerm.dtManifestId()).stream()
                            .filter(e -> e.isDefault())
                            .findAny().orElse(null);
                }

                // If the CDT for a CDT_SC cannot be found, the default is set to False.
                defaultIndicator = (defaultCdtAwdPri != null) ?
                        defaultCdtAwdPri.cdtPriName().equals(defaultDtScAwdPri.cdtPriName()) : false;
            }

            ccts_DefaultIndicator.setText(defaultIndicator ? "True" : "False");

            Element ccts_PrimitiveTypeName = new Element("ccts_PrimitiveTypeName", OAGI_NS);
            ccts_SupplementaryComponentValueDomain.addContent(ccts_PrimitiveTypeName);
            String cdtPriName = dtSc.getCdtPriName();
            ccts_PrimitiveTypeName.setText(cdtPriName);
        } else {
            AgencyIdListSummaryRecord agencyIdList = dtSc.getAgencyIdList();
            CodeListSummaryRecord codeList = dtSc.getCodeList();

            Element ccts_DefaultIndicator = new Element("ccts_DefaultIndicator", OAGI_NS);
            ccts_SupplementaryComponentValueDomain.addContent(ccts_DefaultIndicator);
            ccts_DefaultIndicator.setText("True");

            SchemeOrListInfo info = resolveSchemeOrList(agencyIdList, codeList, bdtSimple);
            if (info == null || (!hasLength(info.id()) && !hasLength(info.versionId()) && !hasLength(info.agencyId()))) {
                return;
            }

            if (hasLength(info.id())) {
                Element ccts_SchemeOrListID = new Element("ccts_SchemeOrListID", OAGI_NS);
                ccts_SupplementaryComponentValueDomain.addContent(ccts_SchemeOrListID);
                ccts_SchemeOrListID.setText(info.id());
            }

            if (hasLength(info.versionId())) {
                Element ccts_SchemeOrListVersionID = new Element("ccts_SchemeOrListVersionID", OAGI_NS);
                ccts_SupplementaryComponentValueDomain.addContent(ccts_SchemeOrListVersionID);
                ccts_SchemeOrListVersionID.setText(info.versionId());
            }

            if (hasLength(info.agencyId())) {
                Element ccts_SchemeOrListAgencyID = new Element("ccts_SchemeOrListAgencyID", OAGI_NS);
                ccts_SupplementaryComponentValueDomain.addContent(ccts_SchemeOrListAgencyID);
                ccts_SchemeOrListAgencyID.setText(info.agencyId());
            }

            if (hasLength(info.modificationAllowedIndicator())) {
                Element ccts_SchemeOrListModificationAllowedIndicator = new Element("ccts_SchemeOrListModificationAllowedIndicator", OAGI_NS);
                ccts_SupplementaryComponentValueDomain.addContent(ccts_SchemeOrListModificationAllowedIndicator);
                ccts_SchemeOrListModificationAllowedIndicator.setText(info.modificationAllowedIndicator());
            }
        }
    }

    record SchemeOrListInfo(
            String id,
            String versionId,
            String agencyId,
            String modificationAllowedIndicator) {
    }

    SchemeOrListInfo resolveSchemeOrList(
            AgencyIdListSummaryRecord agencyIdList,
            CodeListSummaryRecord codeList,
            BDTSimple bdtSimple) {
        if (agencyIdList != null) {
            String rawName = agencyIdList.name();
            if (rawName != null) {
                Matcher name = AGENCY_ID_LIST_NAME.matcher(rawName);
                if (name.matches()) {
                    return new SchemeOrListInfo(name.group(2), name.group(3), name.group(1), "False");
                }
            }
            return new SchemeOrListInfo(
                    agencyIdList.listId(),
                    agencyIdList.versionId(),
                    agencyIdValueOf(agencyIdList.agencyIdListValueManifestId()),
                    "False");
        } else if (codeList != null) {
            CodeListSummaryRecord resolved = codeList;
            String name = resolved.name();

            while (name != null && name.startsWith("oacl")) {
                CodeListSummaryRecord based = ccDocument.getCodeList(resolved.basedCodeListManifestId());
                if (based == null) {
                    break;
                }
                resolved = based;
                name = resolved.name();
            }

            if (name != null && name.startsWith("clm") && name.indexOf('_') > "clm".length() + 1) {
                String trimmed = name.substring("clm".length());
                String schemeOrListAgencyID;
                if (Character.isDigit(trimmed.charAt(0))) {
                    schemeOrListAgencyID = "" + trimmed.charAt(0);
                    trimmed = trimmed.substring(1);
                } else if (trimmed.length() >= 4) {
                    schemeOrListAgencyID = "IANA";
                    trimmed = trimmed.substring(4);
                } else {
                    return fallbackCodeListInfo(resolved, bdtSimple);
                }

                int underscoreIdx = trimmed.indexOf('_');
                if (underscoreIdx <= 0) {
                    return fallbackCodeListInfo(resolved, bdtSimple);
                }
                trimmed = trimmed.substring(0, underscoreIdx);

                String schemeOrListVersionID;
                if (trimmed.length() > 8 && trimmed.substring(trimmed.length() - 8).matches("[0-9]{8}")) {
                    String lastEightChars = trimmed.substring(trimmed.length() - 8);
                    schemeOrListVersionID =
                            lastEightChars.substring(0, 4) + "-" +
                                    lastEightChars.substring(4, 6) + "-" +
                                    lastEightChars.substring(6, 8);
                    trimmed = trimmed.substring(0, trimmed.length() - 8);
                } else if (trimmed.length() > 1) {
                    schemeOrListVersionID = "" + trimmed.charAt(trimmed.length() - 1);
                    trimmed = trimmed.substring(0, trimmed.length() - 1);
                } else {
                    return fallbackCodeListInfo(resolved, bdtSimple);
                }

                String schemeOrListID = trimmed;
                return new SchemeOrListInfo(
                        schemeOrListID,
                        schemeOrListVersionID,
                        schemeOrListAgencyID,
                        modificationAllowedIndicator(schemeOrListID, bdtSimple));
            }

            return fallbackCodeListInfo(resolved, bdtSimple);
        }
        return null;
    }

    private SchemeOrListInfo fallbackCodeListInfo(CodeListSummaryRecord codeList, BDTSimple bdtSimple) {
        String id = codeList.listId();
        return new SchemeOrListInfo(
                id,
                codeList.versionId(),
                agencyIdValueOf(codeList.agencyIdListValueManifestId()),
                modificationAllowedIndicator(id, bdtSimple));
    }

    private String agencyIdValueOf(AgencyIdListValueManifestId manifestId) {
        if (manifestId == null || ccDocument == null) {
            return null;
        }
        AgencyIdListValueSummaryRecord value = ccDocument.getAgencyIdListValue(manifestId);
        return (value != null) ? value.value() : null;
    }

    private static String modificationAllowedIndicator(String schemeOrListID, BDTSimple bdtSimple) {
        if (schemeOrListID == null) {
            return "False";
        }
        switch (schemeOrListID) {
            case "CharacterSetCode":
            case "MIMEMediaType":
                return "True";
            case "42173A":
                if (bdtSimple != null && bdtSimple.getName() != null && bdtSimple.getName().startsWith("Rate")) {
                    return "False";
                }
                return "True";
            default:
                return "False";
        }
    }

    private DtScSummaryRecord getCDTSC(DtScManifestId dtScManifestId) {
        DtScSummaryRecord dtSc = ccDocument.getDtSc(dtScManifestId);
        if (dtSc.basedDtScManifestId() == null) {
            DtSummaryRecord ownerDt = ccDocument.getDt(dtSc.ownerDtManifestId());
            // If the ownerDt is not CDT, DT_SC is not a CDT_SC.
            return (ownerDt.basedDtManifestId() == null) ? dtSc : null;
        }
        return getCDTSC(dtSc.basedDtScManifestId());
    }

    private boolean isSamePrimitive(DtScAwdPriSummaryRecord dtScAwdPri, DtScAwdPriSummaryRecord cdtScAwdPri) {
        if (dtScAwdPri.dtScAwdPriId().equals(cdtScAwdPri.dtScAwdPriId())) {
            return true;
        }

        if (dtScAwdPri.xbtManifestId() != null && cdtScAwdPri.xbtManifestId() != null) {
            return dtScAwdPri.xbtName().equals(cdtScAwdPri.xbtName());
        } else if (dtScAwdPri.codeListManifestId() != null && cdtScAwdPri.codeListManifestId() != null) {
            return dtScAwdPri.codeListName().equals(cdtScAwdPri.codeListName());
        } else if (dtScAwdPri.agencyIdListManifestId() != null && cdtScAwdPri.agencyIdListManifestId() != null) {
            return dtScAwdPri.agencyIdListName().equals(cdtScAwdPri.agencyIdListName());
        }

        return false;
    }

    private void setDocumentation(Element element, Component component) {
        String definition = component.getDefinition();
        String definitionSource = component.getDefinitionSource();

        setDocumentation(element, definition, definitionSource);
    }

    private void setDocumentation(Element element, String definition, String definitionSource) {
        if (!StringUtils.hasLength(definition)) {
            return;
        }

        Element annotationElement = new Element("annotation", XSD_NS);
        element.addContent(annotationElement);

        Element documentationElement = new Element("documentation", XSD_NS);
        annotationElement.addContent(documentationElement);

        documentationElement.setAttribute("lang", "en", org.jdom2.Namespace.XML_NAMESPACE);

        if (StringUtils.hasLength(definitionSource)) {
            documentationElement.setAttribute("source", definitionSource);
        }

        // @TODO:
        // Currently, there are an assumption that the `content` property must be
        // either a 'XML' formatted text or a plain text.
        // In order to have a flexibility of this,
        // The `content` property should have a 'Content-Type',
        // so that can be used for finding an appropriate parsing logic.
        if (definition.startsWith("<") && definition.endsWith(">")) {
            try {
                Element doc = text2Element("<doc>" + definition + "</doc>");
                doc.getChildren().forEach(e -> {
                    Element clone = e.clone();
                    setNamespaceRecursively(clone, org.jdom2.Namespace.getNamespace(ScoreConstants.OAGI_NS));
                    documentationElement.addContent(clone);
                });
            } catch (IOException | JDOMException e) {
                logger.warn("Can't parse a given text: " + definition, e);
            }
        } else {
            if (Pattern.compile("[<>&'\"]").matcher(definition).find()) {
                documentationElement.setContent(new CDATA(definition));
            } else {
                documentationElement.setText(definition);
            }
        }
    }

    private void setNamespaceRecursively(Element element, org.jdom2.Namespace namespace) {
        element.setNamespace(namespace);
        for (Element child : element.getChildren()) {
            setNamespaceRecursively(child, namespace);
        }
    }

    public void visitBCCP(BCCP bccp) throws Exception {
        Element element = addSimpleElement(bccp);
        if (bccp.isNillable()) {
            element.setAttribute("nillable", "true");
        }
        String defaultValue = bccp.getDefaultValue();
        if (StringUtils.hasLength(defaultValue)) {
            element.setAttribute("default", defaultValue);
        }
    }

    private Element addSimpleElement(Component component) {
        Element element = new Element("element", XSD_NS);

        element.setAttribute("name", component.getName());
        element.setAttribute("type", attachNamespacePrefixIfExists(
                component.getTypeName(), component.getTypeNamespaceId()));
        element.setAttribute("id", ID_ATTIBUTE_PREFIX + component.getGuid());

        setDocumentation(element, component);

        rootElement.addContent(element);

        return element;
    }

    private boolean isGloballyAssignedAsccp(AsccpSummaryRecord asccp) {
        if (!(ccDocument instanceof ModuleCcDocument moduleCcDocument)) {
            return true;
        }
        ModuleCCID<?> moduleCCID = moduleCcDocument.getModuleAsccp(asccp.asccpManifestId());
        return moduleCCID != null && moduleCCID.moduleId().equals(schemaModule.getModuleId());
    }

    private boolean isGloballyAssignedBccp(BccpSummaryRecord bccp) {
        if (!(ccDocument instanceof ModuleCcDocument moduleCcDocument)) {
            return true;
        }
        ModuleCCID<?> moduleCCID = moduleCcDocument.getModuleBccp(bccp.bccpManifestId());
        return moduleCCID != null && moduleCCID.moduleId().equals(schemaModule.getModuleId());
    }

    public void visitACCComplexType(ACCComplexType accComplexType) throws Exception {
        switch (accComplexType.getOagisComponentType()) {
            case OAGIS10Nouns:
            case OAGIS10BODs:
                processOAGIS10(accComplexType);
                break;
            default:
                processACCComplexType(accComplexType);
        }
    }

    private void processOAGIS10(ACCComplexType accComplexType) throws Exception {
        Element complexTypeElement = new Element("complexType", XSD_NS);

        String name = accComplexType.getName();
        complexTypeElement.setAttribute("name", name + "Type");
        complexTypeElement.setAttribute("id", ID_ATTIBUTE_PREFIX + accComplexType.getGuid());

        Element sequenceElement = new Element("sequence", XSD_NS);
        complexTypeElement.addContent(sequenceElement);

        String delimiter;
        switch (accComplexType.getOagisComponentType()) {
            case OAGIS10Nouns:
                delimiter = "Nouns";
                break;
            case OAGIS10BODs:
                delimiter = "BODs";
                break;
            default:
                throw new IllegalStateException();
        }
        for (SchemaModule dependedModule : schemaModule.getDependedModules()) {
            String path = dependedModule.getPath();
            if (path.contains(delimiter + File.separator)) {
                Element element = new Element("element", XSD_NS);

                String bodName = path.substring(path.lastIndexOf(File.separator) + 1, path.length());
                element.setAttribute("ref", attachNamespacePrefixIfExists(bodName, dependedModule.getNamespace().getNamespaceId()));
                element.setAttribute("id", ID_ATTIBUTE_PREFIX + Utility.generateGUID((name + path).getBytes()));
                element.setAttribute("minOccurs", "0");

                sequenceElement.addContent(element);
            }
        }

        rootElement.addContent(complexTypeElement);
    }

    private void processACCComplexType(ACCComplexType accComplexType) throws Exception {
        Element complexTypeElement;
        if (accComplexType.isGroup()) {
            complexTypeElement = new Element("group", XSD_NS);
            complexTypeElement.setAttribute("name", accComplexType.getName());
        } else {
            complexTypeElement = new Element("complexType", XSD_NS);
            complexTypeElement.setAttribute("name", accComplexType.getName() + "Type");
        }

        if (accComplexType.isAbstract()) {
            complexTypeElement.setAttribute("abstract", "true");
        }
        complexTypeElement.setAttribute("id", ID_ATTIBUTE_PREFIX + accComplexType.getGuid());

        Element sequenceElement = new Element("sequence", XSD_NS);

        List<SeqKeySupportable> associations = ccDocument.getAssociationListByFromAccManifestId(accComplexType.accManifestId());

        // for ASCC or BCC (Sequence Key != 0)
        for (SeqKeySupportable assoc : associations) {
            if (assoc instanceof AsccSummaryRecord) {
                AsccSummaryRecord ascc = (AsccSummaryRecord) assoc;
                if (ascc.den().endsWith("Any Structured Content")) {
                    Element anyElement = new Element("any", XSD_NS);

                    anyElement.setAttribute("namespace", "##any");
                    anyElement.setAttribute("processContents", "strict");
                    setCardinalities(anyElement, ascc.cardinality().min(), ascc.cardinality().max());
                    anyElement.setAttribute("id", ID_ATTIBUTE_PREFIX + ascc.guid());

                    sequenceElement.addContent(anyElement);

                } else {
                    AsccpSummaryRecord asccp = ccDocument.getAsccp(ascc.toAsccpManifestId());
                    AccSummaryRecord acc = ccDocument.getAcc(asccp.roleOfAccManifestId());

                    if (acc.isGroup()) {
                        Element groupElement = new Element("group", XSD_NS);

                        String ref = Utility.toCamelCase(asccp.propertyTerm());
                        groupElement.setAttribute("ref", attachNamespacePrefixIfExists(ref, acc.namespaceId()));
                        groupElement.setAttribute("id", ID_ATTIBUTE_PREFIX + ascc.guid());
                        setCardinalities(groupElement, ascc.cardinality().min(), ascc.cardinality().max());

                        sequenceElement.addContent(groupElement);
                        if (ascc.definition() != null) {
                            setDocumentation(groupElement, ascc.definition().content(), ascc.definition().source());
                        }
                    } else {
                        Element element = new Element("element", XSD_NS);

                        if (asccp.reusable() && isGloballyAssignedAsccp(asccp)) {
                            String ref = Utility.toCamelCase(asccp.propertyTerm());
                            element.setAttribute("ref", attachNamespacePrefixIfExists(ref, asccp.namespaceId()));
                        } else {
                            element.setAttribute("name", Utility.toCamelCase(asccp.propertyTerm()));
                            String typeName = Utility.toCamelCase(asccp.den().substring((asccp.propertyTerm() + ". ").length())) + "Type";
                            element.setAttribute("type", attachNamespacePrefixIfExists(typeName, acc.namespaceId()));
                        }

                        element.setAttribute("id", ID_ATTIBUTE_PREFIX + ascc.guid());
                        setCardinalities(element, ascc.cardinality().min(), ascc.cardinality().max());

                        sequenceElement.addContent(element);
                        if (ascc.definition() != null) {
                            setDocumentation(element, ascc.definition().content(), ascc.definition().source());
                        }
                    }
                }
            } else {
                BccSummaryRecord bcc = (BccSummaryRecord) assoc;

                if (bcc.entityType() == EntityType.Element) {
                    BccpSummaryRecord bccp = ccDocument.getBccp(bcc.toBccpManifestId());
                    Element element = new Element("element", XSD_NS);

                    if (isGloballyAssignedBccp(bccp)) {
                        String ref = namingStrategy.bccpName(bccp);
                        element.setAttribute("ref", attachNamespacePrefixIfExists(ref, bccp.namespaceId()));
                    } else {
                        DtSummaryRecord dt = ccDocument.getDt(bccp.dtManifestId());
                        element.setAttribute("name", namingStrategy.bccpName(bccp));
                        element.setAttribute("type", attachNamespacePrefixIfExists(
                                namingStrategy.dtName(dt), dt.namespaceId()));
                    }
                    element.setAttribute("id", ID_ATTIBUTE_PREFIX + bcc.guid());
                    setCardinalities(element, bcc.cardinality().min(), bcc.cardinality().max());

                    sequenceElement.addContent(element);
                    if (bcc.definition() != null) {
                        setDocumentation(element, bcc.definition().content(), bcc.definition().source());
                    }
                }
            }
        }

        ACC basedACC = accComplexType.getBasedACC();
        if (basedACC != null) {
            Element complexContentElement = new Element("complexContent", XSD_NS);
            complexTypeElement.addContent(complexContentElement);

            Element extensionElement = new Element("extension", XSD_NS);
            extensionElement.setAttribute("base", attachNamespacePrefixIfExists(
                    basedACC.getTypeName(), basedACC.getNamespaceId()));
            complexContentElement.addContent(extensionElement);

            if (!sequenceElement.getContent().isEmpty() || accComplexType.getOagisComponentType() == Extension) {
                extensionElement.addContent(sequenceElement);
            }
        } else {
            if (!sequenceElement.getContent().isEmpty()) {
                complexTypeElement.addContent(sequenceElement);
            } else if (accComplexType.isGroup()) {
                // B2MML extension schemas intentionally declare empty global groups with
                // an empty sequence placeholder for downstream customization.
                complexTypeElement.addContent(sequenceElement);
            }
        }

        for (SeqKeySupportable assoc : associations) {
            if (assoc instanceof BccSummaryRecord) {
                BccSummaryRecord bcc = (BccSummaryRecord) assoc;

                if (bcc.entityType() == EntityType.Attribute) {
                    BccpSummaryRecord bccp = ccDocument.getBccp(bcc.toBccpManifestId());
                    DtSummaryRecord dt = ccDocument.getDt(bccp.dtManifestId());

                    Element attributeElement = new Element("attribute", XSD_NS);

                    attributeElement.setAttribute("name", toLowerCamelCase(namingStrategy.bccpName(bccp)));
                    attributeElement.setAttribute("type", attachNamespacePrefixIfExists(
                            namingStrategy.dtName(dt), dt.namespaceId()));

                    int useInt = bcc.cardinality().min() * 2 + bcc.cardinality().max();
                    String useVal = getUseAttributeValue(useInt);
                    if (useVal != null) {
                        attributeElement.setAttribute("use", useVal);
                    }

                    attributeElement.setAttribute("id", ID_ATTIBUTE_PREFIX + bcc.guid());
                    // Attribute 'nillable' is not allowed in element <xsd:attribute>
//                    if (bcc.getIsNillable() == 1) {
//                        attributeElement.setAttribute("nillable", "true");
//                    }
                    if (bcc.valueConstraint() != null) {
                        String defaultValue = bcc.valueConstraint().defaultValue();
                        if (StringUtils.hasLength(defaultValue)) {
                            attributeElement.setAttribute("default", defaultValue);
                        }
                    }

                    if (basedACC != null) {
                        Element complexContentElement = complexTypeElement.getChild("complexContent", XSD_NS);
                        Element extensionElement = complexContentElement.getChild("extension", XSD_NS);

                        extensionElement.addContent(attributeElement);
                    } else {
                        complexTypeElement.addContent(attributeElement);
                    }

                    if (bcc.definition() != null) {
                        setDocumentation(attributeElement, bcc.definition().content(), bcc.definition().source());
                    }
                }
            }
        }

        rootElement.addContent(complexTypeElement);
    }

    private void setCardinalities(Element element, Integer min, Integer max) {
        element.setAttribute("minOccurs", Integer.toString(min));
        switch (max) {
            case -1:
                element.setAttribute("maxOccurs", "unbounded");
                break;
            default:
                element.setAttribute("maxOccurs", Integer.toString(max));
                break;
        }
    }

    private String getUseAttributeValue(int useInt) {
        switch (useInt) {
            case 0:
                return "prohibited";
            case 3:
                return "required";
            case 2:
                throw new IllegalStateException();
        }
        return null;
    }

    private String toLowerCamelCase(String value) {
        if (!StringUtils.hasLength(value)) {
            return value;
        }
        return Character.toLowerCase(value.charAt(0)) + value.substring(1);
    }

    public void visitACCGroup(ACCGroup accGroup) throws Exception {
        // not implemented yet
    }

    public void visitASCCPComplexType(ASCCPComplexType asccpComplexType) throws Exception {
        /*
         * <xsd:group> element doesn't need to be created here.
         * it already created on #visitACCComplexType(ACCComplexType)
         */
        if (asccpComplexType.isGroup()) {
            return;
        }
        Element element = addSimpleElement(asccpComplexType);
        if (asccpComplexType.isNillable()) {
            element.setAttribute("nillable", "true");
        }
    }

    public void visitASCCPGroup(ASCCPGroup asccpGroup) throws Exception {
        // not implemented yet
    }

    public void visitBlobContent(byte[] content) throws Exception {
        this.document = createDocument(content);
        this.rootElement = this.document.getRootElement();
    }

    private void addRestriction(Element codeListElement, Collection<String> values) {
        Element restrictionElement = new Element("restriction", XSD_NS);
        restrictionElement.setAttribute("base", "xsd:token");
        codeListElement.addContent(restrictionElement);

        for (String value : values) {
            Element enumerationElement = new Element("enumeration", XSD_NS);
            enumerationElement.setAttribute("value", value);
            restrictionElement.addContent(enumerationElement);
        }
    }

    private String getRelativeSchemaLocation(SchemaModule schemaModule) throws IOException {
        File moduleFile = new File(baseDir, schemaModule.getPath());

        Path pathAbsolute = Paths.get(moduleFile.getCanonicalPath());
        Path pathBase = Paths.get(this.moduleFile.getParentFile().getCanonicalPath());
        Path pathRelative = pathBase.relativize(pathAbsolute);

        return FilenameUtils.separatorsToUnix(pathRelative.toString()) + ".xsd";
    }

    public File endSchemaModule(SchemaModule schemaModule) throws Exception {
        FileUtils.forceMkdir(this.moduleFile.getParentFile());

        XMLOutputter outputter = new XMLOutputter(Format.getPrettyFormat().setIndent("\t"));
        try (OutputStream outputStream = new BufferedOutputStream(new FileOutputStream(this.moduleFile))) {
            outputter.output(this.document, outputStream);
            outputStream.flush();
        }

        return this.moduleFile;
    }

    private String attachNamespacePrefixIfExists(String str, NamespaceId namespaceId) {
        if (str == null || namespaceId == null) {
            return str;
        }
        // Built-in/simple QNames such as xsd:string and already qualified names
        // must remain untouched.
        if (str.contains(":")) {
            return str;
        }
        NamespaceSummaryRecord namespace = ccDocument.getNamespace(namespaceId);
        org.jdom2.Namespace resolvedNamespace = resolveNamespace(Namespace.newNamespace(namespace));
        if (StringUtils.hasLength(resolvedNamespace.getPrefix())) {
            return resolvedNamespace.getPrefix() + ":" + str;
        }
        return str;
    }

    private org.jdom2.Namespace resolveNamespace(Namespace namespace) {
        if (namespace == null || !StringUtils.hasLength(namespace.getNamespaceUri())) {
            return org.jdom2.Namespace.NO_NAMESPACE;
        }
        if (declaredNamespacesByUri.containsKey(namespace.getNamespaceUri())) {
            return declaredNamespacesByUri.get(namespace.getNamespaceUri());
        }

        String prefix = namespace.getNamespacePrefix();
        if (!StringUtils.hasLength(prefix)) {
            prefix = guessNamespacePrefix(namespace.getNamespaceUri());
        }
        org.jdom2.Namespace resolvedNamespace = org.jdom2.Namespace.getNamespace(prefix, namespace.getNamespaceUri());
        declaredNamespacesByUri.put(namespace.getNamespaceUri(), resolvedNamespace);
        return resolvedNamespace;
    }

    private String guessNamespacePrefix(String namespaceUri) {
        if (targetNamespace != null && namespaceUri.equals(targetNamespace.getURI())) {
            return targetNamespace.getPrefix();
        }
        return "ns" + declaredNamespacesByUri.size();
    }
}
