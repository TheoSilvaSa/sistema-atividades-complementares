package br.edu.tcc.atividades.repository;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import br.edu.tcc.atividades.domain.entity.CategoriaAtividade;
import br.edu.tcc.atividades.domain.enums.EixoAcademico;
import br.edu.tcc.atividades.domain.enums.ModoCalculoCategoria;

/**
 * Confirma que a migration V3 carregou a tabela oficial de Atividades Complementares
 * da FATESG corretamente: as 23 categorias ativas, distribuídas nos 3 eixos, e que as
 * categorias-semente das etapas anteriores foram desativadas (soft delete).
 */
@SpringBootTest
@ActiveProfiles({"dev", "test"})
class CategoriaAtividadeFatesgSeedTest {

    @Autowired
    private CategoriaAtividadeRepository categoriaAtividadeRepository;

    @Test
    void deveCarregarAs23CategoriasOficiaisDaFatesgAtivas() {
        List<CategoriaAtividade> ativas = categoriaAtividadeRepository.findByAtivaTrue();

        assertThat(ativas).hasSize(23);

        Map<EixoAcademico, Long> porEixo = ativas.stream()
            .collect(Collectors.groupingBy(CategoriaAtividade::getEixoAcademico, Collectors.counting()));

        assertThat(porEixo.get(EixoAcademico.ENSINO)).isEqualTo(7L);
        assertThat(porEixo.get(EixoAcademico.PESQUISA)).isEqualTo(5L);
        assertThat(porEixo.get(EixoAcademico.EXTENSAO)).isEqualTo(11L);
    }

    @Test
    void categoriasSementeAntigasDevemEstarDesativadas() {
        List<CategoriaAtividade> todas = categoriaAtividadeRepository.findAll();
        List<CategoriaAtividade> inativas = todas.stream().filter(c -> !c.isAtiva()).toList();

        assertThat(inativas).isNotEmpty();
        assertThat(inativas).allSatisfy(categoria -> assertThat(categoria.isAtiva()).isFalse());
    }

    @Test
    void monitoriaAcademicaDeveSerHorasFixasComPisoETetoDe30h() {
        CategoriaAtividade categoria = buscarPorNome("Monitoria Acadêmica");

        assertThat(categoria.getEixoAcademico()).isEqualTo(EixoAcademico.ENSINO);
        assertThat(categoria.getModoCalculo()).isEqualTo(ModoCalculoCategoria.HORAS_FIXAS);
        assertThat(categoria.getHorasFixasPorComprovante()).isEqualByComparingTo("30.00");
        assertThat(categoria.getHorasMinimasComprovante()).isEqualTo(30);
        assertThat(categoria.getHorasMaximasComprovante()).isEqualTo(30);
        assertThat(categoria.getTetoHoras()).isEqualTo(30);
        assertThat(categoria.getPercentualAproveitamento()).isNull();
    }

    @Test
    void projetoDePesquisaDeveManterTetoDe30h() {
        CategoriaAtividade categoria = buscarPorNome("Participação em Projeto de Pesquisa / Iniciação Científica");

        assertThat(categoria.getTetoHoras()).isEqualTo(30);
    }

    @Test
    void seminariosDevemSerSemLimiteNaCategoria() {
        assertThat(buscarPorNome("Participação em seminários/simpósios em outras instituições").getTetoHoras()).isNull();
        assertThat(buscarPorNome("Participação em seminários/simpósios na Fatesg").getTetoHoras()).isNull();
    }

    @Test
    void cursosMinicursosNoSenaiFatesgDeveSerPercentualDe25PorCento() {
        CategoriaAtividade categoria = buscarPorNome("Cursos/Minicursos no SENAI / Fatesg");

        assertThat(categoria.getEixoAcademico()).isEqualTo(EixoAcademico.EXTENSAO);
        assertThat(categoria.getModoCalculo()).isEqualTo(ModoCalculoCategoria.PERCENTUAL);
        assertThat(categoria.getPercentualAproveitamento()).isEqualByComparingTo("25.00");
        assertThat(categoria.getHorasMinimasComprovante()).isEqualTo(10);
        assertThat(categoria.getHorasMaximasComprovante()).isEqualTo(200);
        assertThat(categoria.getHorasFixasPorComprovante()).isNull();
    }

    @Test
    void publicacaoDeArtigoNaoDeveExigirPisoOuTetoDeComprovante() {
        CategoriaAtividade categoria = buscarPorNome("Publicação de artigo técnico-científico completo");

        assertThat(categoria.getEixoAcademico()).isEqualTo(EixoAcademico.PESQUISA);
        assertThat(categoria.getModoCalculo()).isEqualTo(ModoCalculoCategoria.HORAS_FIXAS);
        assertThat(categoria.getHorasFixasPorComprovante()).isEqualByComparingTo("20.00");
        assertThat(categoria.getHorasMinimasComprovante()).isNull();
        assertThat(categoria.getHorasMaximasComprovante()).isNull();
        assertThat(categoria.getTetoHoras()).isEqualTo(40);
    }

    private CategoriaAtividade buscarPorNome(String nome) {
        Map<String, CategoriaAtividade> porNome = categoriaAtividadeRepository.findByAtivaTrue().stream()
            .collect(Collectors.toMap(CategoriaAtividade::getNome, Function.identity()));
        CategoriaAtividade categoria = porNome.get(nome);
        assertThat(categoria).as("categoria '%s' deveria existir e estar ativa", nome).isNotNull();
        return categoria;
    }
}
