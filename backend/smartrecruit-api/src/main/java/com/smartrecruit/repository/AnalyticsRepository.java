package com.smartrecruit.repository;

import com.smartrecruit.entity.Application;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

import java.util.List;

/**
 * Lectures agrégées pour le tableau de bord avancé. Le paramètre rid vaut 0 pour « toutes les offres » (administrateur)
 * ou l'identifiant du recruteur : le périmètre des droits est ainsi appliqué dans la requête elle-même.
 */
public interface AnalyticsRepository extends Repository<Application, Long> {

    @Query("select a.id, a.createdAt, a.status, j.id, j.title from Application a join a.job j "
            + "where (:rid = 0L or j.createdBy.id = :rid)")
    List<Object[]> applications(@Param("rid") long rid);

    @Query("select i.scheduledAt, i.status, i.score from Interview i join i.application a join a.job j "
            + "where (:rid = 0L or j.createdBy.id = :rid)")
    List<Object[]> interviews(@Param("rid") long rid);

    /** Dernier résultat de matching de chaque candidature du périmètre. */
    @Query("select r.application.id, r.score, r.modelVersion, r.application.job.id, r.application.job.title, r.application.status "
            + "from MatchingResult r where r.id = (select max(r2.id) from MatchingResult r2 where r2.application.id = r.application.id) "
            + "and (:rid = 0L or r.application.job.createdBy.id = :rid)")
    List<Object[]> latestMatching(@Param("rid") long rid);

    @Query("select s, count(j) from Job j join j.requiredSkills s where (:rid = 0L or j.createdBy.id = :rid) "
            + "group by s order by count(j) desc")
    List<Object[]> requiredSkillCounts(@Param("rid") long rid);
}
