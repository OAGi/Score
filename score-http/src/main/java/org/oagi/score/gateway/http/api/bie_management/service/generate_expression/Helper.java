package org.oagi.score.gateway.http.api.bie_management.service.generate_expression;

import org.oagi.score.gateway.http.api.agency_id_management.model.AgencyIdListSummaryRecord;
import org.oagi.score.gateway.http.api.agency_id_management.model.AgencyIdListValueSummaryRecord;
import org.oagi.score.gateway.http.api.bie_management.model.Facet;
import org.oagi.score.gateway.http.api.bie_management.model.abie.AbieSummaryRecord;
import org.oagi.score.gateway.http.api.bie_management.model.asbie.AsbieSummaryRecord;
import org.oagi.score.gateway.http.api.bie_management.model.asbiep.AsbiepSummaryRecord;
import org.oagi.score.gateway.http.api.bie_management.model.bbie.BbieSummaryRecord;
import org.oagi.score.gateway.http.api.bie_management.model.expression.GenerateExpressionOption;
import org.oagi.score.gateway.http.api.cc_management.model.Definition;
import org.oagi.score.gateway.http.api.cc_management.model.acc.AccSummaryRecord;
import org.oagi.score.gateway.http.api.cc_management.model.acc.OagisComponentType;
import org.oagi.score.gateway.http.api.cc_management.model.asccp.AsccpManifestId;
import org.oagi.score.gateway.http.api.cc_management.model.asccp.AsccpSummaryRecord;
import org.oagi.score.gateway.http.api.cc_management.model.dt.DtAwdPriSummaryRecord;
import org.oagi.score.gateway.http.api.cc_management.model.dt.DtSummaryRecord;
import org.oagi.score.gateway.http.api.code_list_management.model.CodeListSummaryRecord;
import org.oagi.score.gateway.http.api.xbt_management.model.XbtSummaryRecord;
import org.oagi.score.gateway.http.common.util.Utility;
import org.springframework.util.StringUtils;

import java.util.Arrays;
import java.util.List;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

public class Helper {

    private static final String CODE_LIST_NAME_PREFIX = "cl";

    private static final String AGENCY_ID_LIST_NAME_PREFIX = "il";

    private Helper() {
    }

    public static boolean isAnyProperty(AsbieSummaryRecord asbie,
                                        GenerationContext generationContext) {
        AsbiepSummaryRecord asbiep = generationContext.queryAssocToASBIEP(asbie);
        AsccpManifestId asccpManifestId = asbiep.basedAsccpManifestId();
        AsccpSummaryRecord asccp = generationContext.getAsccp(asccpManifestId);
        if (!"Any Property. Any Structured Content".equals(asccp.den())) {
            return false;
        }

        AbieSummaryRecord abie = generationContext.queryTargetABIE(asbiep);
        AccSummaryRecord acc = generationContext.queryBasedACC(abie);
        return OagisComponentType.Embedded == acc.componentType();
    }

    public static CodeListSummaryRecord getCodeList(GenerationContext generationContext, BbieSummaryRecord bbie, DtSummaryRecord bdt) {
        if (bbie == null) {
            return null;
        }
        return generationContext.getCodeList(bbie.primitiveRestriction().codeListManifestId());
    }

    public static XbtSummaryRecord getXbt(GenerationContext generationContext,
                                          DtAwdPriSummaryRecord dtAwdPri) {
        // The default is a code list or an agency ID list, not a primitive, so there is no xbt.
        if (dtAwdPri == null || dtAwdPri.xbtManifestId() == null) {
            return null;
        }
        return generationContext.getXbt(dtAwdPri.xbtManifestId());
    }

    public static String getCodeListTypeName(CodeListSummaryRecord codeList,
                                             AgencyIdListValueSummaryRecord agencyIdListValue) {
        return getCodeListTypeName(codeList, agencyIdListValue,
                Helper::normalizeReusableDefinitionName);
    }

    public static String getCodeListTypeName(CodeListSummaryRecord codeList,
                                             AgencyIdListValueSummaryRecord agencyIdListValue,
                                             Function<String, String> nameConverter) {
        StringBuilder sb = new StringBuilder();

        sb.append(CODE_LIST_NAME_PREFIX);
        if (agencyIdListValue != null) {
            sb.append(toTypeNamePart(agencyIdListValue.value())).append('_');
        } else {
            sb.append('_');
        }
        sb.append(toTypeNamePart(codeList.versionId())).append('_');
        String name = codeList.name();
        if (StringUtils.hasLength(name)) {
            sb.append(toTypeNameOfList(nameConverter.apply(name))).append("ContentType").append('_');
        }
        sb.append(toTypeNamePart(codeList.listId()));

        return sb.toString().replaceAll(" ", "_");
    }

    public static String getAgencyListTypeName(AgencyIdListSummaryRecord agencyIdList,
                                               AgencyIdListValueSummaryRecord agencyIdListValue) {
        return getAgencyListTypeName(agencyIdList, agencyIdListValue,
                Helper::normalizeReusableDefinitionName);
    }

    public static String getAgencyListTypeName(AgencyIdListSummaryRecord agencyIdList,
                                               AgencyIdListValueSummaryRecord agencyIdListValue,
                                               Function<String, String> nameConverter) {
        StringBuilder sb = new StringBuilder();

        sb.append(AGENCY_ID_LIST_NAME_PREFIX);
        /*
         * Issue #589
         */
        if (agencyIdListValue != null) {
            sb.append(toTypeNamePart(agencyIdListValue.value())).append('_');
        } else {
            sb.append('_');
        }
        sb.append(toTypeNamePart(agencyIdList.versionId())).append('_');
        String name = agencyIdList.name();
        if (StringUtils.hasLength(name)) {
            sb.append(toTypeNameOfList(nameConverter.apply(name))).append("ContentType").append('_');
        }
        sb.append(toTypeNamePart(agencyIdList.listId()));

        return sb.toString().replaceAll(" ", "_");
    }

    /** What both an XML name and an OpenAPI component name allow. A space becomes {@code _}, as it always has. */
    private static final Pattern NOT_ALLOWED_IN_A_TYPE_NAME = Pattern.compile("[^A-Za-z0-9._ -]");

    /**
     * A value as typed by a user, as a part of the name of a type. A value that is allowed stays as it is. One that is not
     * gets its other characters replaced, with a hash of what it was, so that two lists that differ only in those characters
     * keep different names.
     */
    private static String toTypeNamePart(String value) {
        if (value == null) {
            return null;
        }
        Matcher notAllowed = NOT_ALLOWED_IN_A_TYPE_NAME.matcher(value);
        if (!notAllowed.find()) {
            return value;
        }
        return notAllowed.replaceAll("_") + "_" + Integer.toHexString(value.hashCode());
    }

    /** As above, but for the name of a list, of which the letters and digits of any language stay as they are. */
    private static final Pattern NOT_ALLOWED_IN_A_LIST_NAME = Pattern.compile("[^\\p{L}\\p{M}\\p{Nd}._ -]");

    /**
     * The converted name of a list, as a part of the name of a type. Like {@link #toTypeNamePart(String)}, but with no
     * {@code _} doubled or at either end, because the name of an OpenAPI schema is split at each {@code _} and an empty
     * part is refused.
     */
    private static String toTypeNameOfList(String name) {
        Matcher notAllowed = NOT_ALLOWED_IN_A_LIST_NAME.matcher(name);
        if (!notAllowed.find()) {
            return name;
        }
        String replaced = notAllowed.replaceAll("_").replace(' ', '_');
        return Stream.concat(
                        Arrays.stream(replaced.split("_")).filter(StringUtils::hasLength),
                        Stream.of(Integer.toHexString(name.hashCode())))
                .collect(Collectors.joining("_"));
    }

    public static String convertIdentifierToId(String str) {
        if (!StringUtils.hasLength(str)) {
            return str;
        }
        return str.replaceAll("Identifier", "Id")
                .replaceAll("identifier", "id");
    }

    private static String normalizeReusableDefinitionName(String name) {
        StringBuilder sb = new StringBuilder(name.length());
        StringBuilder segment = new StringBuilder();
        for (int i = 0; i < name.length(); i++) {
            char ch = name.charAt(i);
            if (Character.isLetterOrDigit(ch) || Character.isWhitespace(ch)) {
                segment.append(ch);
            } else {
                if (segment.length() > 0) {
                    String normalized = Utility.toLowerCamelCase(
                            Utility.spaceSeparator(segment.toString().trim()));
                    if (StringUtils.hasLength(normalized)) {
                        sb.append(normalized);
                    }
                }
                segment.setLength(0);
                sb.append(ch);
            }
        }
        if (segment.length() > 0) {
            String normalized = Utility.toLowerCamelCase(
                    Utility.spaceSeparator(segment.toString().trim()));
            if (StringUtils.hasLength(normalized)) {
                sb.append(normalized);
            }
        }
        return sb.toString();
    }

    public static String camelCase(String... terms) {
        String term = Arrays.stream(terms).collect(Collectors.joining());
        if (terms.length == 1) {
            term = _camelCase(terms[0]);
        } else if (term.contains(" ")) {
            term = Arrays.stream(terms).map(e -> _camelCase(e)).collect(Collectors.joining());
        }

        if (!StringUtils.hasLength(term)) {
            throw new IllegalArgumentException();
        }

        return Character.toLowerCase(term.charAt(0)) + term.substring(1);
    }

    private static String _camelCase(String term) {
        return Arrays.stream(term.split(" ")).filter(e -> StringUtils.hasLength(e))
                .map(e -> {
                    if (e.length() > 1) {
                        return Character.toUpperCase(e.charAt(0)) + e.substring(1).toLowerCase();
                    } else {
                        return e.toUpperCase();
                    }
                }).collect(Collectors.joining());
    }

    public static boolean hasAnyValuesInFacets(Facet facet) {
        if (facet == null) {
            return false;
        }
        return facet.minLength() != null ||
                facet.maxLength() != null ||
                StringUtils.hasLength(facet.pattern());
    }

    public static String resolveDescription(GenerateExpressionOption option,
                                            String[] bieDefinitions,
                                            Object... basedCcDefinitions) {
        if (option.isBieDefinition()) {
            for (String bieDefinition : bieDefinitions) {
                if (StringUtils.hasLength(bieDefinition)) {
                    return bieDefinition;
                }
            }
        }
        if (option.isBasedCcMetaData()) {
            for (Object basedCcDefinition : basedCcDefinitions) {
                String definitionText;
                if (basedCcDefinition == null) {
                    definitionText = null;
                } else if (basedCcDefinition instanceof String) {
                    definitionText = (String) basedCcDefinition;
                } else if (basedCcDefinition instanceof Definition) {
                    definitionText = ((Definition) basedCcDefinition).content();
                } else {
                    throw new IllegalArgumentException(
                            "Unsupported definition type: " + basedCcDefinition.getClass().getName());
                }
                if (StringUtils.hasLength(definitionText)) {
                    return definitionText;
                }
            }
        }
        return null;
    }

    public static String toName(String propertyTerm, String representationTerm,
                                Function<String, String> representationTermMapper,
                                boolean includedAbbr) {
        if (!StringUtils.hasLength(propertyTerm) || !StringUtils.hasLength(representationTerm)) {
            throw new IllegalArgumentException();
        }

        representationTerm = representationTermMapper.apply(representationTerm);

        List<String> s = Stream.concat(
                Stream.of(propertyTerm.split(" ")),
                Stream.of(representationTerm.split(" "))
        ).distinct().collect(Collectors.toList());
        s.set(0, s.get(0).toLowerCase());
        if (s.size() > 1) {
            for (int i = 1, len = s.size(); i < len; ++i) {
                s.set(i, Utility.camelCase(s.get(i), includedAbbr));
            }
        }
        return String.join("", s);
    }

}
