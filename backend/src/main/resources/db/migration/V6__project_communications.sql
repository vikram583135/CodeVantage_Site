CREATE TABLE project_messages (
    id UUID PRIMARY KEY,
    project_id UUID NOT NULL REFERENCES active_projects(id),
    sender_id UUID NOT NULL REFERENCES accounts(id),
    body VARCHAR(3000) NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX project_messages_project_created ON project_messages(project_id,created_at DESC,id DESC);
CREATE TABLE account_notifications (
    id UUID PRIMARY KEY,
    recipient_id UUID NOT NULL REFERENCES accounts(id),
    project_id UUID REFERENCES active_projects(id),
    kind VARCHAR(40) NOT NULL,
    summary VARCHAR(240) NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    read_at TIMESTAMP WITH TIME ZONE
);
CREATE INDEX account_notifications_recipient_created ON account_notifications(recipient_id,created_at DESC,id DESC);
CREATE INDEX account_notifications_unread ON account_notifications(recipient_id) WHERE read_at IS NULL;
