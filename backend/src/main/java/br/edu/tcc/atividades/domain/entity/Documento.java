package br.edu.tcc.atividades.domain.entity;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

import org.hibernate.annotations.CreationTimestamp;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(
    name = "documento",
    indexes = @Index(name = "idx_documento_protocolo", columnList = "protocolo_id")
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@EqualsAndHashCode(onlyExplicitlyIncluded = true)
public class Documento {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @EqualsAndHashCode.Include
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "protocolo_id", nullable = false)
    private Protocolo protocolo;

    @Column(nullable = false, length = 500)
    private String path;

    @Column(name = "nome_arquivo_original", nullable = false, length = 255)
    private String nomeArquivoOriginal;

    @Column(name = "content_type", nullable = false, length = 100)
    private String contentType;

    @Column(name = "tamanho_bytes", nullable = false)
    private Long tamanhoBytes;

    @Column(name = "hash_sha256", nullable = false, unique = true, length = 64)
    private String hashSha256;

    @Column(name = "nome_aluno_detectado", length = 255)
    private String nomeAlunoDetectado;

    @Column(name = "confianca_nome", precision = 5, scale = 2)
    private BigDecimal confiancaNome;

    @Column(name = "data_evento")
    private LocalDate dataEvento;

    @Column(name = "confianca_data_evento", precision = 5, scale = 2)
    private BigDecimal confiancaDataEvento;

    @Column(name = "carga_horaria_documento")
    private Integer cargaHorariaDocumento;

    @Column(name = "confianca_carga_horaria", precision = 5, scale = 2)
    private BigDecimal confiancaCargaHoraria;

    @Column(name = "confianca_ocr", precision = 5, scale = 2)
    private BigDecimal confiancaOcr;

    @CreationTimestamp
    @Column(name = "criado_em", nullable = false, updatable = false)
    private Instant criadoEm;
}
