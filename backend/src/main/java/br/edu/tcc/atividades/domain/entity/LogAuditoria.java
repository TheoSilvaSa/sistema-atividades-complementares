package br.edu.tcc.atividades.domain.entity;

import java.time.Instant;

import org.hibernate.annotations.CreationTimestamp;

import br.edu.tcc.atividades.domain.enums.AcaoAuditoria;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * Trilha de auditoria (RF12): tabela append-only, sem setters nem update timestamp.
 */
@Entity
@Table(
    name = "log_auditoria",
    indexes = @Index(name = "idx_log_auditoria_protocolo", columnList = "protocolo_id")
)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor
@Builder
public class LogAuditoria {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "usuario_id", nullable = false)
    private Usuario usuario;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "protocolo_id", nullable = false)
    private Protocolo protocolo;

    @Enumerated(EnumType.STRING)
    @Column(name = "acao_realizada", nullable = false, length = 20)
    private AcaoAuditoria acaoRealizada;

    @Column(columnDefinition = "TEXT")
    private String justificativa;

    @Column(name = "ip_origem", nullable = false, length = 45)
    private String ipOrigem;

    @CreationTimestamp
    @Column(nullable = false, updatable = false)
    private Instant timestamp;
}
