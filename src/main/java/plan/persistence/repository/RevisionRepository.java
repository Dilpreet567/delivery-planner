package plan.persistence.repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import plan.persistence.entity.RevisionEntity;
import plan.persistence.entity.RevisionKey;

public interface RevisionRepository extends Repository<RevisionEntity, RevisionKey> {
  Optional<RevisionEntity> findById(RevisionKey id);

  interface Summary {
    long getRevision();

    String getActor();

    String getEvent();

    Instant getRecorded();

    String getForecast();
  }

  @Query(
      value =
          """
          select revision,actor,event,recorded,snapshot->>'forecast' as forecast
          from history where project=:key order by revision desc
          """,
      nativeQuery = true)
  List<Summary> timeline(String key);
}
