package com.eduoliva.portfolioapi;

import com.eduoliva.portfolioapi.dto.CategoryRequest;
import com.eduoliva.portfolioapi.entity.enums.TransactionType;
import com.eduoliva.portfolioapi.service.CategoryService;
import com.eduoliva.portfolioapi.service.SyncService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;

/** Version de los datos con la que la web sabe si tiene que recargar. */
@SpringBootTest
@ActiveProfiles("test")
@Transactional
class SyncTests {

    @Autowired SyncService sync;
    @Autowired CategoryService categories;

    @Test
    void versionOnlyChangesWhenDataChanges() {
        String empty = sync.version().version();
        assertThat(sync.version().version()).as("sin cambios").isEqualTo(empty);

        Long id = categories.create(new CategoryRequest("Cine", TransactionType.EXPENSE, null, null)).id();
        String created = sync.version().version();
        assertThat(created).as("alta").isNotEqualTo(empty);
        assertThat(sync.version().version()).as("sin cambios").isEqualTo(created);

        categories.update(id, new CategoryRequest("Cine y teatro", TransactionType.EXPENSE, null, null));
        String updated = sync.version().version();
        assertThat(updated).as("cambio").isNotEqualTo(created);

        categories.delete(id);
        assertThat(sync.version().version()).as("borrado").isNotEqualTo(updated);
    }
}
