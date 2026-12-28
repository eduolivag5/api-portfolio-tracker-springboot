package com.eduoliva.portfolioapi.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

/**
 * Passkey registrada como segundo factor (Face ID, Touch ID, Windows Hello, llave de seguridad...).
 * Solo se guarda la clave publica: la privada nunca sale del dispositivo.
 */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "passkey_credentials")
public class PasskeyCredential extends BaseEntity {

    /** Identificador de la credencial que da el dispositivo, en Base64URL. */
    @Column(name = "credential_id", nullable = false, unique = true, length = 1024)
    private String credentialId;

    /** Nombre para reconocerla (p. ej. "iPhone"). */
    @Column(nullable = false, length = 100)
    private String name;

    /** Datos de la credencial con la clave publica (AttestedCredentialData de WebAuthn, binario). */
    @Column(name = "attested_credential_data", nullable = false, length = 4096)
    private byte[] attestedCredentialData;

    /** Contador de firmas del dispositivo; si retrocede, la credencial podria estar clonada. */
    @Column(name = "sign_count", nullable = false)
    private long signCount;

    @Column(name = "uv_initialized", nullable = false)
    private boolean uvInitialized;

    /** La passkey se puede sincronizar entre dispositivos (p. ej. por iCloud Llavero). */
    @Column(name = "backup_eligible", nullable = false)
    private boolean backupEligible;

    /** La passkey esta sincronizada (tiene copia en la nube del fabricante). */
    @Column(name = "backup_state", nullable = false)
    private boolean backupState;

    /** Formas de conectar con el dispositivo (internal, hybrid, usb...), separadas por comas. */
    @Column(length = 200)
    private String transports;

    @Column(name = "last_used_at")
    private Instant lastUsedAt;
}
