package com.eduoliva.portfolioapi.service;

import com.eduoliva.portfolioapi.entity.Category;
import com.eduoliva.portfolioapi.entity.enums.TransactionType;
import com.eduoliva.portfolioapi.repository.CategoryRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/** Crea unas categorias iniciales al arrancar si no hay ninguna. Se desactiva con app.default-categories=false. */
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.default-categories", havingValue = "true", matchIfMissing = true)
public class DefaultCategories implements ApplicationRunner {

    private final CategoryRepository categoryRepository;

    @Override
    public void run(ApplicationArguments args) {
        List<Category> existing = categoryRepository.findAll();
        if (existing.isEmpty()) {
            categoryRepository.saveAll(defaults());
        } else {
            addMissingIcons(existing);
        }
    }

    /** Pone el icono a las categorias iniciales creadas antes de que existiera ese campo. */
    private void addMissingIcons(List<Category> existing) {
        List<Category> changed = new ArrayList<>();
        for (Category category : existing) {
            if (category.getIcon() != null) {
                continue;
            }
            defaults().stream()
                    .filter(d -> d.getType() == category.getType() && d.getName().equals(category.getName()))
                    .findFirst()
                    .ifPresent(d -> {
                        category.setIcon(d.getIcon());
                        if (category.getDescription() == null) {
                            category.setDescription(d.getDescription());
                        }
                        changed.add(category);
                    });
        }
        categoryRepository.saveAll(changed);
    }

    private static List<Category> defaults() {
        return List.of(
                expense("Supermercado", "🛒", "Comida y productos del hogar"),
                expense("Vivienda", "🏠", "Alquiler, hipoteca, comunidad y reparaciones"),
                expense("Suministros", "💡", "Luz, agua, gas, internet y telefono"),
                expense("Transporte", "🚌", "Transporte publico, gasolina, parking y taxis"),
                expense("Restaurantes", "🍽️", "Restaurantes, bares y comida a domicilio"),
                expense("Ocio", "🎬", "Cine, conciertos, aficiones y salidas"),
                expense("Suscripciones", "🔁", "Servicios de pago periodico"),
                expense("Salud", "💊", "Medicos, farmacia y gimnasio"),
                expense("Ropa", "👕", "Ropa y calzado"),
                expense("Educacion", "📚", "Cursos, libros y material"),
                expense("Viajes", "✈️", "Vuelos, hoteles y vacaciones"),
                expense("Seguros", "🛡️", "Hogar, coche, vida y salud"),
                expense("Regalos", "🎁", "Regalos y donaciones"),
                expense("Impuestos y comisiones", "🏛️", "Impuestos, tasas y comisiones bancarias"),
                expense("Otros gastos", "📦", "Gastos que no encajan en otra categoria"),
                income("Nomina", "💼", "Sueldo y pagas extra"),
                income("Trabajos extra", "🛠️", "Trabajos por cuenta propia"),
                income("Intereses y dividendos", "📈", "Cuentas remuneradas, depositos e inversiones"),
                income("Ventas", "🏷️", "Venta de articulos de segunda mano"),
                income("Regalos recibidos", "🎉", "Dinero recibido como regalo"),
                income("Otros ingresos", "💰", "Ingresos que no encajan en otra categoria"));
    }

    private static Category expense(String name, String icon, String description) {
        return category(name, TransactionType.EXPENSE, icon, description);
    }

    private static Category income(String name, String icon, String description) {
        return category(name, TransactionType.INCOME, icon, description);
    }

    private static Category category(String name, TransactionType type, String icon, String description) {
        Category category = new Category();
        category.setName(name);
        category.setType(type);
        category.setIcon(icon);
        category.setDescription(description);
        return category;
    }
}
