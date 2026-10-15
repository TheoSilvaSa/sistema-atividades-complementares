package br.edu.tcc.atividades.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import br.edu.tcc.atividades.domain.entity.CategoriaAtividade;
import br.edu.tcc.atividades.domain.entity.Protocolo;
import br.edu.tcc.atividades.domain.entity.Usuario;
import br.edu.tcc.atividades.domain.enums.EixoAcademico;
import br.edu.tcc.atividades.domain.enums.ModoCalculoCategoria;
import br.edu.tcc.atividades.domain.enums.Role;
import br.edu.tcc.atividades.domain.enums.StatusProtocolo;
import jakarta.persistence.EntityManager;

@SpringBootTest
@ActiveProfiles({"dev", "test"})
@Transactional
class ProtocoloRepositoryEnviosPorPeriodoIntegrationTest {

    private static final Instant SETEMBRO_2001 = Instant.parse("2001-09-01T03:00:00Z");
    private static final Instant OUTUBRO_2001 = Instant.parse("2001-10-01T03:00:00Z");
    private static final Instant NOVEMBRO_2001 = Instant.parse("2001-11-01T03:00:00Z");

    @Autowired
    private ProtocoloRepository protocoloRepository;

    @Autowired
    private UsuarioRepository usuarioRepository;

    @Autowired
    private CategoriaAtividadeRepository categoriaAtividadeRepository;

    @Autowired
    private EntityManager entityManager;

    private Usuario aluno;
    private CategoriaAtividade categoria;

    @BeforeEach
    void setUp() {
        aluno = usuarioRepository.save(Usuario.builder()
            .nome("Aluno Envios")
            .email("envios.periodo@teste.com")
            .senhaHash("hash")
            .role(Role.ROLE_ALUNO)
            .matricula("ENVIOS001")
            .build());
        categoria = categoriaAtividadeRepository.save(CategoriaAtividade.builder()
            .nome("Envios por período")
            .eixoAcademico(EixoAcademico.ENSINO)
            .modoCalculo(ModoCalculoCategoria.PERCENTUAL)
            .percentualAproveitamento(new BigDecimal("100.00"))
            .build());
    }

    @Test
    void contarEnviosPorPeriodo_deveContarCadaIntervaloSemIncluirOLimiteFinal() {
        salvarEnviadoEm("2001-08-31T23:59:59Z");
        salvarEnviadoEm("2001-09-01T03:00:00Z");
        salvarEnviadoEm("2001-09-15T12:00:00Z");
        salvarEnviadoEm("2001-10-01T02:59:59Z");
        salvarEnviadoEm("2001-10-01T03:00:00Z");
        salvarEnviadoEm("2001-11-01T03:00:00Z");

        List<Long> quantidades = protocoloRepository.contarEnviosPorPeriodo(List.of(SETEMBRO_2001, OUTUBRO_2001, NOVEMBRO_2001));

        assertThat(quantidades).containsExactly(3L, 1L);
    }

    @Test
    void contarEnviosPorPeriodo_semEnviosDeveRetornarZeroEmCadaIntervalo() {
        assertThat(protocoloRepository.contarEnviosPorPeriodo(List.of(SETEMBRO_2001, OUTUBRO_2001, NOVEMBRO_2001)))
            .containsExactly(0L, 0L);
        assertThat(protocoloRepository.contarEnviosPorPeriodo(List.of(SETEMBRO_2001, OUTUBRO_2001)))
            .containsExactly(0L);
    }

    @Test
    void contarEnviosPorPeriodo_exigeAoMenosDoisLimites() {
        assertThatThrownBy(() -> protocoloRepository.contarEnviosPorPeriodo(List.of(SETEMBRO_2001)))
            .hasMessageContaining("ao menos dois limites");
    }

    private void salvarEnviadoEm(String instante) {
        Protocolo protocolo = protocoloRepository.saveAndFlush(Protocolo.builder()
            .aluno(aluno)
            .categoria(categoria)
            .status(StatusProtocolo.AGUARDANDO_AUDITORIA)
            .build());
        entityManager.createQuery("update Protocolo p set p.dataEnvio = :dataEnvio where p.id = :id")
            .setParameter("dataEnvio", Instant.parse(instante))
            .setParameter("id", protocolo.getId())
            .executeUpdate();
    }
}
