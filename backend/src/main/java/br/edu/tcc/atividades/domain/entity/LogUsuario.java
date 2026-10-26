package br.edu.tcc.atividades.domain.entity;

import java.time.Instant;

import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.Immutable;

import br.edu.tcc.atividades.domain.enums.AcaoUsuario;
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
 * Trilha de ações sobre usuários (LGPD): append-only, sem setters e imutável para o Hibernate.
 */
@Entity
@Immutable
@Table(
    name = "log_usuario",
    indexes = {
        @Index(name = "idx_log_usuario_alvo_data", columnList = "usuario_alvo_id, timestamp DESC"),
        @Index(name = "idx_log_usuario_autor_data", columnList = "autor_id, timestamp DESC")
    }
)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor
@Builder
public class LogUsuario {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "autor_id", nullable = false)
    private Usuario autor;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "usuario_alvo_id")
    private Usuario usuarioAlvo;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 40)
    private AcaoUsuario acao;

    @Column(columnDefinition = "TEXT")
    private String detalhe;

    @Column(name = "ip_origem", nullable = false, length = 45)
    private String ipOrigem;

    @CreationTimestamp
    @Column(nullable = false, updatable = false)
    private Instant timestamp;
}
