package br.edu.tcc.atividades.domain.entity;

import java.math.BigDecimal;

import br.edu.tcc.atividades.domain.enums.EixoAcademico;
import br.edu.tcc.atividades.domain.enums.ModoCalculoCategoria;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "categoria_atividade")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@EqualsAndHashCode(onlyExplicitlyIncluded = true)
public class CategoriaAtividade {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @EqualsAndHashCode.Include
    private Long id;

    @Column(nullable = false, unique = true, length = 150)
    private String nome;

    @Column(name = "teto_horas", nullable = false)
    private Integer tetoHoras;

    @Enumerated(EnumType.STRING)
    @Column(name = "eixo_academico", nullable = false, length = 20)
    private EixoAcademico eixoAcademico;

    @Enumerated(EnumType.STRING)
    @Column(name = "modo_calculo", nullable = false, length = 20)
    private ModoCalculoCategoria modoCalculo;

    @Column(name = "percentual_aproveitamento", precision = 5, scale = 2)
    private BigDecimal percentualAproveitamento;

    @Column(name = "horas_fixas_por_comprovante", precision = 6, scale = 2)
    private BigDecimal horasFixasPorComprovante;

    @Column(name = "horas_minimas_comprovante")
    private Integer horasMinimasComprovante;

    @Column(name = "horas_maximas_comprovante")
    private Integer horasMaximasComprovante;

    @Builder.Default
    @Column(nullable = false)
    private boolean ativa = true;
}
