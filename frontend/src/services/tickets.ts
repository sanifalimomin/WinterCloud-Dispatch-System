import { apiClient } from "../api/client";
import type { IssueTicketSummary, IssueTicketDetail } from "../models/wcds";

export async function fetchIssueTickets(userId: string) {
  const res = await apiClient.get<{ issue_tickets: IssueTicketSummary[] }>("/issue-tickets", {
    params: { user_id: userId }
  });
  return res.data.issue_tickets;
}

export async function fetchIssueTicket(issueTicketId: string) {
  const res = await apiClient.get<IssueTicketDetail>("/issue-tickets", {
    params: { id: issueTicketId }
  });
  return res.data;
}

export async function createIssueTicket(bookingReferenceCode: string, title: string) {
  const res = await apiClient.post("/create-issue-ticket", {
    booking_reference_code: bookingReferenceCode,
    title,
  });
  return res.data;
}

export type { IssueTicketSummary, IssueTicketDetail };

