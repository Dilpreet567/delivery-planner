package plan.persistence.repository;

import java.util.List;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import plan.persistence.entity.NoticeEntity;

public interface NoticeRepository extends Repository<NoticeEntity, String> {
  List<NoticeEntity> findByProjectOrderByCreatedDesc(String project);

  @Modifying
  @Query(
      value =
          """
           insert into notices(id,project,recipient,subject,body,state)
           values (:key,:project,:recipient,:subject,:body,:state)
           on conflict(id) do nothing
          """,
      nativeQuery = true)
  int enqueue(
      String key, String project, String recipient, String subject, String body, String state);

  @Query(
      value =
          """
           select * from notices where state=:state and retry<=now()
           order by retry,id limit :batchSize for update skip locked
          """,
      nativeQuery = true)
  List<NoticeEntity> claim(String state, int batchSize);
}
