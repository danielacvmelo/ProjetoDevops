package br.com.devops.importation;

import java.util.List;

public record ImportView(ImportBatch batch, List<ImportItem> items, List<ImportItem> absentItems) {
    public ImportView(ImportBatch batch, List<ImportItem> items) {
        this(batch, items, List.of());
    }
}
