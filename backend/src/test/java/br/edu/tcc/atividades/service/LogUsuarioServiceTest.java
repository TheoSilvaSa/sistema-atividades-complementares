package br.edu.tcc.atividades.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import br.edu.tcc.atividades.domain.entity.LogUsuario;
import br.edu.tcc.atividades.domain.entity.Usuario;
import br.edu.tcc.atividades.domain.enums.AcaoUsuario;
import br.edu.tcc.atividades.domain.enums.Role;
import br.edu.tcc.atividades.repository.LogUsuarioRepository;

class LogUsuarioServiceTest {

    private LogUsuarioRepository logUsuarioRepository;
    private LogUsuarioService logUsuarioService;

    @BeforeEach
    void setUp() {
        logUsuarioRepository = mock(LogUsuarioRepository.class);
        logUsuarioService = new LogUsuarioService(logUsuarioRepository);
    }

    @Test
    void registrar_deveGravarAutorAlvoAcaoEIpSemDetalhe() {
        Usuario coordenador = Usuario.builder().id(1L).role(Role.ROLE_COORDENADOR).build();
        Usuario aluno = Usuario.builder().id(2L).role(Role.ROLE_ALUNO).build();

        logUsuarioService.registrar(coordenador, aluno, AcaoUsuario.EXTRATO_CSV_BAIXADO, "203.0.113.7");

        LogUsuario log = capturarLog();
        assertThat(log.getId()).isNull();
        assertThat(log.getAutor()).isSameAs(coordenador);
        assertThat(log.getUsuarioAlvo()).isSameAs(aluno);
        assertThat(log.getAcao()).isEqualTo(AcaoUsuario.EXTRATO_CSV_BAIXADO);
        assertThat(log.getIpOrigem()).isEqualTo("203.0.113.7");
        assertThat(log.getDetalhe()).isNull();
    }

    @Test
    void registrar_comAcaoSobreOProprioUsuario_deveUsarOMesmoUsuarioComoAutorEAlvo() {
        Usuario aluno = Usuario.builder().id(2L).role(Role.ROLE_ALUNO).build();

        logUsuarioService.registrar(aluno, aluno, AcaoUsuario.SENHA_ALTERADA, "10.0.0.1");

        LogUsuario log = capturarLog();
        assertThat(log.getAutor()).isSameAs(aluno);
        assertThat(log.getUsuarioAlvo()).isSameAs(aluno);
        assertThat(log.getAcao()).isEqualTo(AcaoUsuario.SENHA_ALTERADA);
    }

    private LogUsuario capturarLog() {
        ArgumentCaptor<LogUsuario> captor = ArgumentCaptor.forClass(LogUsuario.class);
        verify(logUsuarioRepository).save(captor.capture());
        return captor.getValue();
    }
}
