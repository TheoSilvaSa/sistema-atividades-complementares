package br.edu.tcc.atividades.service.strategy;

@FunctionalInterface
public interface RegraAproveitamentoStrategy {

    ResultadoCalculoCategoria calcular(ContextoCalculoAproveitamento contexto);
}
