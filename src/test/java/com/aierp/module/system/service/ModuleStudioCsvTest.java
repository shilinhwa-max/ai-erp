package com.aierp.module.system.service;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ModuleStudioCsvTest {

    @Test
    void neutralizesSpreadsheetFormulaPrefixesButKeepsNegativeNumbers() {
        assertEquals("'=1+1", ModuleStudioService.csv("=1+1"));
        assertEquals("'+SUM(A1:A2)", ModuleStudioService.csv("+SUM(A1:A2)"));
        assertEquals("'@SUM(A1:A2)", ModuleStudioService.csv("@SUM(A1:A2)"));
        assertEquals("'-1+1", ModuleStudioService.csv("-1+1"));
        assertEquals("-12.5", ModuleStudioService.csv("-12.5"));
        assertEquals("'  =1+1", ModuleStudioService.csv("  =1+1"));
        assertEquals("'\t=1+1", ModuleStudioService.csv("\t=1+1"));
    }

    @Test
    void escapesCsvQuotesCommasAndLineBreaksAfterNeutralizing() {
        assertEquals("\"'=1,\"\"x\"\"\r\ny\"", ModuleStudioService.csv("=1,\"x\"\r\ny"));
    }
}
