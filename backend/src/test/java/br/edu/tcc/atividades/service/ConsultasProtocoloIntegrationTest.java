package br.edu.tcc.atividades.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;

import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import br.edu.tcc.atividades.domain.entity.CategoriaAtividade;
import br.edu.tcc.atividades.domain.entity.Protocolo;
import br.edu.tcc.atividades.domain.entity.Usuario;
import br.edu.tcc.atividades.domain.enums.EixoAcademico;
import br.edu.tcc.atividades.domain.enums.ModoCalculoCategoria;
import br.edu.tcc.atividades.domain.enums.Role;
import br.edu.tcc.atividades.domain.enums.StatusProtocolo;
import br.edu.tcc.atividades.dto.response.ProtocoloResponse;
import br.edu.tcc.atividades.dto.response.TriagemItemResponse;
import br.edu.tcc.atividades.repository.CategoriaAtividadeRepository;
import br.edu.tcc.atividades.repository.ProtocoloRepository;
import br.edu.tcc.atividades.repository.UsuarioRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;

@SpringBootTest
@ActiveProfiles({"dev", "test"})
@Transactional
class ConsultasProtocoloIntegrationTest {

    @Autowired
    private CertificadoService certificadoService;

    @Autowired
    private ProtocoloTriagemService protocoloTriagemService;

    @Autowired
    private UsuarioRepository usuarioRepository;

    @Autowired
    private CategoriaAtividadeRepository categoriaAtividadeRepository;

    @Autowired
    private ProtocoloRepository protocoloRepository;

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private EntityManagerFactory entityManagerFactory;

    private String prefixo;
    private Usuario primeiroAluno;

    @BeforeEach
    void setUp() {
        prefixo = "Consulta" + UUID.randomUUID().toString().substring(0, 8);

        for (int i = 0; i < 3; i++) {
            Usuario aluno = salvarUsuario(prefixo + " Aluno " + i, Role.ROLE_ALUNO);
            Usuario avaliador = salvarUsuario(prefixo + " Coordenador " + i, Role.ROLE_COORDENADOR);
            if (i == 0) {
                primeiroAluno = aluno;
            }
            for (int j = 0; j < 3; j++) {
                protocoloRepository.save(Protocolo.builder()
                    .aluno(aluno)
                    .categoria(salvarCategoria(prefixo + " Categoria " + i + "-" + j))
                    .avaliadoPor(avaliador)
                    .status(StatusProtocolo.APROVADO)
                    .cargaHorariaDeclarada(10)
                    .cargaHorariaAproveitada(new BigDecimal("5.00"))
                    .build());
            }
        }

        entityManager.flush();
        entityManager.clear();
    }

    @Test
    void listarHistorico_deveCarregarAsCategoriasNaMesmaConsulta() {
        List<ProtocoloResponse> historico = contarConsultas(
            () -> certificadoService.listarHistorico(primeiroAluno.getEmail()), 2);

        assertThat(historico).hasSize(3)
            .allSatisfy(item -> assertThat(item.categoriaNome()).startsWith(prefixo));
    }

    @Test
    void listarTriagem_deveCarregarAlunoCategoriaEAvaliadorNaMesmaConsulta() {
        Page<TriagemItemResponse> pagina = contarConsultas(
            () -> protocoloTriagemService.listarTriagem(
                List.of(StatusProtocolo.APROVADO), null, prefixo, PageRequest.of(0, 5)), 2);

        assertThat(pagina.getTotalElements()).isEqualTo(9);
        assertThat(pagina.getContent()).hasSize(5).allSatisfy(item -> {
            assertThat(item.alunoNome()).startsWith(prefixo);
            assertThat(item.categoriaNome()).startsWith(prefixo);
            assertThat(item.avaliadoPorNome()).startsWith(prefixo);
        });
    }

    private <T> T contarConsultas(Supplier<T> consulta, long consultasEsperadas) {
        Statistics estatisticas = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        boolean estavaHabilitado = estatisticas.isStatisticsEnabled();
        estatisticas.setStatisticsEnabled(true);
        estatisticas.clear();
        try {
            T resultado = consulta.get();
            assertThat(estatisticas.getPrepareStatementCount()).isEqualTo(consultasEsperadas);
            return resultado;
        } finally {
            estatisticas.setStatisticsEnabled(estavaHabilitado);
        }
    }

    private Usuario salvarUsuario(String nome, Role role) {
        String sufixo = UUID.randomUUID().toString().substring(0, 8);
        return usuarioRepository.save(Usuario.builder()
            .nome(nome)
            .email("consulta." + sufixo + "@teste.com")
            .senhaHash("hash-irrelevante")
            .role(role)
            .matricula(role == Role.ROLE_ALUNO ? "CQ" + sufixo : null)
            .build());
    }

    private CategoriaAtividade salvarCategoria(String nome) {
        return categoriaAtividadeRepository.save(CategoriaAtividade.builder()
            .nome(nome)
            .tetoHoras(100)
            .eixoAcademico(EixoAcademico.ENSINO)
            .modoCalculo(ModoCalculoCategoria.PERCENTUAL)
            .percentualAproveitamento(new BigDecimal("50.00"))
            .ativa(true)
            .build());
    }
}
