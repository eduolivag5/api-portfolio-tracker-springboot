package com.eduoliva.portfolioapi.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Grupo de movimientos elegidos a mano (ej. "Viaje Alemania"), para saber cuanto ha costado en total algo que no es
 * una categoria. Cada movimiento puede estar en un grupo como mucho.
 */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "transaction_groups", uniqueConstraints = @UniqueConstraint(columnNames = "name"))
public class TransactionGroup extends BaseEntity {

    @Column(nullable = false, length = 100)
    private String name;
}
