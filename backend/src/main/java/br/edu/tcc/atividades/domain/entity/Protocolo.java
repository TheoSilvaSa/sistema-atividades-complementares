package br.edu.tcc.atividades.domain.entity;

import java.math.BigDecimal;
import java.time.Instant;

import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import br.edu.tcc.atividades.domain.enums.MotivoRevisao;
import br.edu.tcc.atividades.domain.enums.StatusProtocolo;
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
import jakarta.persistence.Version;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(
    name = "protocolo",
    indexes = {
        @Index(name = "idx_protocolo_status", columnList = "status"),
        @Index(name = "idx_protocolo_aluno", columnList = "aluno_id")
    }
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@EqualsAndHashCode(onlyExplicitlyIncluded = true)
public class Protocolo {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @EqualsAndHashCode.Include
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "aluno_id", nullable = false)
    private Usuario aluno;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "categoria_id", nullable = false)
    private CategoriaAtividade categoria;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "avaliado_por_id")
    private Usuario avaliadoPor;

    @Enumerated(EnumType.STRING)
    @Builder.Default
    @Column(nullable = false, length = 30)
    private StatusProtocolo status = StatusProtocolo.ENVIADO;

    @Enumerated(EnumType.STRING)
    @Column(name = "motivo_revisao", length = 40)
    private MotivoRevisao motivoRevisao;

    @Column(name = "carga_horaria_declarada")
    private Integer cargaHorariaDeclarada;

    @Column(name = "carga_horaria_aproveitada", precision = 7, scale = 2)
    private BigDecimal cargaHorariaAproveitada;

    @Column(name = "justificativa_decisao", columnDefinition = "TEXT")
    private String justificativaDecisao;

    @CreationTimestamp
    @Column(name = "data_envio", nullable = false, updatable = false)
    private Instant dataEnvio;

    @UpdateTimestamp
    @Column(name = "data_atualizacao", nullable = false)
    private Instant dataAtualizacao;

    @Version
    @Setter(AccessLevel.NONE)
    @Column(nullable = false)
    private Long versao;
}
