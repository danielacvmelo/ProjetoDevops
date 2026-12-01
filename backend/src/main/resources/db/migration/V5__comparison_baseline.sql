ALTER TABLE imports ADD COLUMN comparison_import_id UUID REFERENCES imports(id) ON DELETE SET NULL;

UPDATE imports current_batch
SET comparison_import_id = (
    SELECT previous.id FROM imports previous
    WHERE previous.supplier_id = current_batch.supplier_id
      AND previous.status = 'CONCLUIDA'
      AND previous.created_at < current_batch.created_at
    ORDER BY previous.created_at DESC, previous.id DESC
    LIMIT 1
)
WHERE current_batch.status = 'CONCLUIDA';

CREATE INDEX imports_supplier_status_date ON imports(supplier_id, status, created_at);
CREATE INDEX price_history_supplier_product ON price_history(supplier_id, product_id);