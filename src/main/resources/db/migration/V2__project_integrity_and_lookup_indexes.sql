-- The first project event can enqueue an alert before Hibernate flushes the project.
ALTER TABLE history ADD CONSTRAINT history_project_fk
    FOREIGN KEY (project) REFERENCES projects(id) DEFERRABLE INITIALLY DEFERRED;
ALTER TABLE notices ADD CONSTRAINT notice_project_fk
    FOREIGN KEY (project) REFERENCES projects(id) DEFERRABLE INITIALLY DEFERRED;
CREATE INDEX notices_project_created ON notices(project, created DESC);
CREATE INDEX projects_by_name ON projects ((data ->> 'name'));
