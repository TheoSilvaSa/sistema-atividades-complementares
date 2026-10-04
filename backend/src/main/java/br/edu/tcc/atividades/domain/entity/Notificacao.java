package br.edu.tcc.atividades.domain.entity;

import java.time.Instant;

import org.hibernate.annotations.CreationTimestamp;

import br.edu.tcc.atividades.domain.enums.TipoNotificacao;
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
import jakarta.persistence.UniqueConstraint;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * Notificação ao aluno (RF14). Título e mensagem são gravados prontos no momento do evento;
 * o único estado alterável depois disso é a leitura.
 */
@Entity
@Table(
    name = "notificacao",
    uniqueConstraints = @UniqueConstraint(name = "uk_notificacao_protocolo_tipo", columnNames = {"protocolo_id", "tipo"}),
    indexes = @Index(name = "idx_notificacao_usuario_data", columnList = "usuario_id, data_criacao DESC")
)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor
@Builder
public class Notificacao {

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
    @Column(nullable = false, length = 30)
    private TipoNotificacao tipo;

    @Column(nullable = false, length = 150)
    private String titulo;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String mensagem;

    @Column(nullable = false)
    private boolean lida;

    @CreationTimestamp
    @Column(name = "data_criacao", nullable = false, updatable = false)
    private Instant dataCriacao;

    @Column(name = "data_leitura")
    private Instant dataLeitura;

    public void marcarComoLida(Instant momento) {
        if (lida) {
            return;
        }
        this.lida = true;
        this.dataLeitura = momento;
    }
}
