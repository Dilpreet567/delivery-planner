package plan.persistence.entity;

import jakarta.persistence.Embeddable;
import java.io.Serializable;

@Embeddable
public record RevisionKey(String project, long revision) implements Serializable {}
