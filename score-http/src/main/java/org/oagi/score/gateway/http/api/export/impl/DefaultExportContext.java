package org.oagi.score.gateway.http.api.export.impl;

import org.oagi.score.gateway.http.api.export.ExportContext;
import org.oagi.score.gateway.http.api.export.model.SchemaModule;

import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

public class DefaultExportContext implements ExportContext {

    private Map<String, SchemaModule> schemaModules = new HashMap();

    public void addSchemaModule(SchemaModule schemaModule) {
        SchemaModule existing = schemaModules.putIfAbsent(schemaModule.getPath(), schemaModule);
        if (existing != null && existing != schemaModule) {
            throw new IllegalStateException(
                    "More than one schema module has the file path '" + schemaModule.getPath() + "'.");
        }
    }

    @Override
    public Collection<SchemaModule> getSchemaModules() {
        return Collections.unmodifiableCollection(schemaModules.values());
    }
}
