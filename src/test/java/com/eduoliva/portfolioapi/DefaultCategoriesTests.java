package com.eduoliva.portfolioapi;

import com.eduoliva.portfolioapi.entity.Category;
import com.eduoliva.portfolioapi.entity.enums.TransactionType;
import com.eduoliva.portfolioapi.repository.CategoryRepository;
import com.eduoliva.portfolioapi.service.DefaultCategories;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class DefaultCategoriesTests {

    @Autowired CategoryRepository categories;

    @Test
    void createsCategoriesOnlyWhenThereAreNone() {
        DefaultCategories defaults = new DefaultCategories(categories);
        assertThat(categories.count()).isZero();

        defaults.run(null);
        long created = categories.count();
        assertThat(categories.findByTypeOrderByNameAsc(TransactionType.EXPENSE)).hasSize(15);
        assertThat(categories.findByTypeOrderByNameAsc(TransactionType.INCOME)).hasSize(6);

        assertThat(categories.findAll()).allSatisfy(c -> {
            assertThat(c.getIcon()).isNotBlank().hasSizeLessThanOrEqualTo(16);
            assertThat(c.getDescription()).isNotBlank();
        });

        categories.delete(categories.findAll().getFirst());
        defaults.run(null);
        assertThat(categories.count()).isEqualTo(created - 1);
    }

    @Test
    void addsIconsToExistingDefaultsWithoutTouchingTheRest() {
        DefaultCategories defaults = new DefaultCategories(categories);
        Category old = category("Supermercado", null, "Mi descripcion");
        Category custom = category("Viajes", "🏝️", null);
        Category own = category("Mascotas", null, null);

        defaults.run(null);

        assertThat(categories.count()).isEqualTo(3);
        assertThat(old.getIcon()).isEqualTo("🛒");
        assertThat(old.getDescription()).isEqualTo("Mi descripcion");
        assertThat(custom.getIcon()).isEqualTo("🏝️");
        assertThat(own.getIcon()).isNull();
    }

    private Category category(String name, String icon, String description) {
        Category category = new Category();
        category.setName(name);
        category.setType(TransactionType.EXPENSE);
        category.setIcon(icon);
        category.setDescription(description);
        return categories.save(category);
    }
}
