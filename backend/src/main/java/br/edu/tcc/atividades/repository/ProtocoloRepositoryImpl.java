package br.edu.tcc.atividades.repository;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.Query;

class ProtocoloRepositoryImpl implements ProtocoloRepositoryCustom {

    @PersistenceContext
    private EntityManager entityManager;

    @Override
    public List<Long> contarEnviosPorPeriodo(List<Instant> limites) {
        if (limites.size() < 2) {
            throw new IllegalArgumentException("São necessários ao menos dois limites para formar um período.");
        }
        int periodos = limites.size() - 1;

        List<String> somas = new ArrayList<>(periodos);
        for (int i = 0; i < periodos; i++) {
            somas.add("sum(case when p.dataEnvio >= :limite" + i + " and p.dataEnvio < :limite" + (i + 1)
                + " then 1 else 0 end)");
        }
        Query consulta = entityManager.createQuery("select " + String.join(", ", somas) + " from Protocolo p "
            + "where p.dataEnvio >= :limite0 and p.dataEnvio < :limite" + periodos);
        for (int i = 0; i < limites.size(); i++) {
            consulta.setParameter("limite" + i, limites.get(i));
        }

        Object resultado = consulta.getSingleResult();
        Object[] valores = resultado instanceof Object[] linha ? linha : new Object[] {resultado};
        List<Long> quantidades = new ArrayList<>(periodos);
        for (Object valor : valores) {
            quantidades.add(valor == null ? 0L : ((Number) valor).longValue());
        }
        return quantidades;
    }
}
