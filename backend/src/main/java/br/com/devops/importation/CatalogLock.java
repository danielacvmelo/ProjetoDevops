package br.com.devops.importation;

import jakarta.persistence.*;

@Entity
@Table(name = "import_catalog_lock")
public class CatalogLock {
    @Id public Integer id;
}
