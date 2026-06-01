resource "google_project_service" "firestore" {
  project = var.project_id
  service = "firestore.googleapis.com"
  
  disable_on_destroy = false
}

resource "google_firestore_database" "database" {
  count       = var.database_id == "(default)" ? 0 : 1
  project     = var.project_id
  name        = var.database_id
  location_id = var.region
  type        = "FIRESTORE_NATIVE"
  
  depends_on = [google_project_service.firestore]
}

resource "google_firestore_index" "sessions_user_created" {
  project    = var.project_id
  database   = var.database_id
  collection = "sessions"
  
  fields {
    field_path = "userID"
    order      = "ASCENDING"
  }
  
  fields {
    field_path = "createdAt"
    order      = "DESCENDING"
  }
  
  depends_on = [google_firestore_database.database]
}

resource "google_firestore_index" "issue_tickets_client" {
  project    = var.project_id
  database   = var.database_id
  collection = "issue_tickets"
  
  fields {
    field_path = "clientID"
    order      = "ASCENDING"
  }
  
  fields {
    field_path = "createdAt"
    order      = "DESCENDING"
  }
  
  depends_on = [google_firestore_database.database]
}

resource "google_firestore_index" "issue_tickets_operator" {
  project    = var.project_id
  database   = var.database_id
  collection = "issue_tickets"
  
  fields {
    field_path = "operatorID"
    order      = "ASCENDING"
  }
  
  fields {
    field_path = "createdAt"
    order      = "DESCENDING"
  }
  
  depends_on = [google_firestore_database.database]
}

resource "google_firestore_index" "issue_tickets_participants_updated" {
  project    = var.project_id
  database   = var.database_id
  collection = "issue_tickets"

  fields {
    field_path   = "participant_ids"
    array_config = "CONTAINS"
  }

  fields {
    field_path = "last_updated_at"
    order      = "DESCENDING"
  }

  depends_on = [google_firestore_database.database]
}

resource "google_firestore_index" "messages_ticket" {
  project    = var.project_id
  database   = var.database_id
  collection = "messages"
  
  fields {
    field_path = "issueTicketID"
    order      = "ASCENDING"
  }
  
  fields {
    field_path = "timestamp"
    order      = "ASCENDING"
  }
  
  depends_on = [google_firestore_database.database]
}
