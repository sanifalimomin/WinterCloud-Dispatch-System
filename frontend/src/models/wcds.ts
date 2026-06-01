export type Service = {
  service_access_code: string;
  name: string;
  description: string;
  hourly_rate: number;
  discount_code?: string | null;
  availability: boolean;
  owner_ids: string[];
  status?: string;
};

export type StatusNote = {
  from_state: string;
  to_state: string;
  note_time: string;
  note_text: string;
};

export type Booking = {
  booking_reference_code: string;
  service_access_code: string;
  client_id: string;
  operator_id: string | null;
  worker_ids: string[];
  date: string;
  time: string;
  status: string;
  location: {
    address: string;
    lat: number;
    lng: number;
  };
  completion_time?: string;
  accept_or_reject_reason?: string;
  status_notes?: StatusNote[];
};

export type IssueTicketSummary = {
  issue_ticket_id: string;
  title: string;
  booking_reference_code: string;
  status: string;
  last_updated_at: string;
};

export type IssueTicketDetail = IssueTicketSummary & {
  client_id: string;
  operator_id: string;
  participant_ids: string[];
  created_at: string;
  messages: Array<{
    message_id: string;
    sender_id: string;
    message_text: string;
    sent_at: string;
  }>;
};

