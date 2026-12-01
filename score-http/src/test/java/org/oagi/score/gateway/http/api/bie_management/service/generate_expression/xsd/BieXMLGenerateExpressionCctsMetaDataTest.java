package org.oagi.score.gateway.http.api.bie_management.service.generate_expression.xsd;

import org.jdom2.Element;
import org.jdom2.Namespace;
import org.jdom2.filter.Filters;
import org.junit.jupiter.api.Test;
import org.oagi.score.gateway.http.api.bie_management.model.asbiep.AsbiepSummaryRecord;
import org.oagi.score.gateway.http.api.bie_management.model.bbie_sc.BbieScSummaryRecord;
import org.oagi.score.gateway.http.api.bie_management.model.bbiep.BbiepSummaryRecord;
import org.oagi.score.gateway.http.api.bie_management.model.expression.GenerateExpressionOption;
import org.oagi.score.gateway.http.api.bie_management.service.generate_expression.GenerationContext;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.StreamSupport;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class BieXMLGenerateExpressionCctsMetaDataTest {

    private static final Namespace XSD = Namespace.getNamespace("xsd", "http://www.w3.org/2001/XMLSchema");

    @Test
    void writesTheCctsMetaDataWhenItIsTheOnlyMetaDataOption() throws Exception {
        GenerateExpressionOption option = new GenerateExpressionOption();
        option.setBieCctsMetaData(true);
        BieXMLGenerateExpression generator = new BieXMLGenerateExpression();
        generator.afterPropertiesSet();
        ReflectionTestUtils.setField(generator, "generationContext", mock(GenerationContext.class, RETURNS_DEEP_STUBS));
        ReflectionTestUtils.setField(generator, "option", option);

        Class<?> documentationType = Class.forName(BieXMLGenerateExpression.class.getName() + "$AbstractBIEDocumentation");
        var method = BieXMLGenerateExpression.class.getDeclaredMethod("setOptionalDocumentation", Element.class, documentationType);
        method.setAccessible(true);
        Element node = new Element("element", XSD);
        method.invoke(generator, node, mock(documentationType, invocation ->
                invocation.getMethod().getName().equals("getEntityTypeCode") ? "BBIE"
                        : invocation.getMethod().getReturnType() == List.class ? List.of() : null));

        assertTrue(StreamSupport.stream(node.getDescendants(Filters.element()).spliterator(), false)
                .anyMatch(element -> element.getName().equals("ccts_BIEEntityTypeCode")));
    }

    /** The Legacy Business Term of the BIE editor is kept in the ASBIEP, the BBIEP and the BBIE_SC. */
    @Test
    void readsTheBusinessTermThatTheBieEditorSaves() throws Exception {
        AsbiepSummaryRecord asbiep = mock(AsbiepSummaryRecord.class);
        when(asbiep.bizTerm()).thenReturn("asbiep term");
        BbiepSummaryRecord bbiep = mock(BbiepSummaryRecord.class);
        when(bbiep.bizTerm()).thenReturn("bbiep term");
        BbieScSummaryRecord bbieSc = mock(BbieScSummaryRecord.class);
        when(bbieSc.bizTerm()).thenReturn("sc term");

        for (Map.Entry<String, Object> expected : Map.<String, Object>of(
                "ASBIEP", asbiep, "BBIEP", bbiep, "BBIESC", bbieSc).entrySet()) {
            Class<?> documentationType = Class.forName(BieXMLGenerateExpression.class.getName()
                    + "$" + expected.getKey() + "Documentation");
            var constructor = Arrays.stream(documentationType.getDeclaredConstructors())
                    .min(Comparator.comparingInt(c -> c.getParameterCount())).orElseThrow();
            constructor.setAccessible(true);
            Object[] args = new Object[constructor.getParameterCount()];
            args[0] = new BieXMLGenerateExpression();
            args[1] = expected.getValue();
            Object documentation = constructor.newInstance(args);

            assertEquals(ReflectionTestUtils.<String>invokeMethod(expected.getValue(), "bizTerm"),
                    ReflectionTestUtils.<String>invokeMethod(documentation, "getBusinessTerm"), expected.getKey());
        }
    }
}
