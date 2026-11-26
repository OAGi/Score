package org.oagi.score.gateway.http.api.bie_management.service.generate_expression.xsd;

import org.jdom2.Element;
import org.jdom2.Namespace;
import org.jdom2.filter.Filters;
import org.junit.jupiter.api.Test;
import org.oagi.score.gateway.http.api.bie_management.model.expression.GenerateExpressionOption;
import org.oagi.score.gateway.http.api.bie_management.service.generate_expression.GenerationContext;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.stream.StreamSupport;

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
}
