package plan.service;

import static plan.config.PlannerConstants.*;

import java.time.Instant;
import org.springframework.mail.MailException;
import org.springframework.mail.MailSender;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import plan.config.PlannerSettings;
import plan.persistence.repository.NoticeRepository;

@Service
public class DeliveryService {
  private final NoticeRepository notices;
  private final PlannerSettings settings;
  private final MailSender mail;

  public DeliveryService(NoticeRepository notices, PlannerSettings settings, MailSender mail) {
    this.notices = notices;
    this.settings = settings;
    this.mail = mail;
  }

  @Scheduled(
      fixedDelayString = "${planner.delivery-ms}",
      initialDelayString = "${planner.startup-ms}")
  @Transactional
  public void deliver() {
    if (!settings.mailEnabled()) return;
    for (var notice : notices.claim(QUEUED, BATCH_SIZE)) {
      var message = new SimpleMailMessage();
      message.setFrom(settings.fromAddress());
      message.setTo(notice.getRecipient());
      message.setSubject(notice.getSubject());
      message.setText(notice.getBody());
      try {
        mail.send(message);
        notice.sent();
      } catch (MailException error) {
        notice.failed(Instant.now());
      }
    }
  }
}
