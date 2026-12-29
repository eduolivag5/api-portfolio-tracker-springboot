package com.eduoliva.portfolioapi.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

/**
 * Navegador de confianza: en el, la clave escrita se sustituye por una clave criptografica propia del dispositivo
 * (ECDSA P-256 creada con WebCrypto como no exportable, asi que no se puede copiar a otro sitio). Para entrar
 * desde el hace falta firmar con esa clave y, ademas, con una passkey (Face ID...). Solo se guarda la clave publica.
 */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "trusted_devices")
public class TrustedDevice extends BaseEntity {

    /** Identificador publico y aleatorio que guarda el navegador (no es el id de la tabla, que es predecible). */
    @Column(name = "device_id", nullable = false, unique = true, length = 64)
    private String deviceId;

    /** Nombre para reconocerlo (p. ej. "iPhone"). */
    @Column(nullable = false, length = 100)
    private String name;

    /** Clave publica del dispositivo (SubjectPublicKeyInfo en Base64). */
    @Column(name = "public_key", nullable = false, length = 512)
    private String publicKey;

    /** A partir de aqui deja de ser de confianza y vuelve a pedir la clave. */
    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(name = "last_used_at")
    private Instant lastUsedAt;

    public boolean isExpired(Instant now) {
        return !now.isBefore(expiresAt);
    }
}
