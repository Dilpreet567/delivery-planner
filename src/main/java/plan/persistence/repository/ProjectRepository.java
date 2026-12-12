package plan.persistence.repository;

import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import plan.persistence.entity.ProjectEntity;

public interface ProjectRepository extends JpaRepository<ProjectEntity, String> {
  @Query(value = "select * from projects order by data->>'name',id", nativeQuery = true)
  List<ProjectEntity> byName();

  @Query("select p.id from ProjectEntity p order by p.id")
  List<String> ids();

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select p from ProjectEntity p where p.id=:key")
  Optional<ProjectEntity> lockById(String key);
}
