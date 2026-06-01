import { apiClient } from "../api/client";

export type FeedbackRecord = {
  feedbackId?: string;
  serviceType?: string;
  service_access_code?: string;
  sentiment?: string;
  comment?: string;
  rating?: number;
};

export type FeedbackSummary = {
  count?: number;
  averageRating?: number;
  sentimentBreakdown?: Record<string, number>;
};

export type FeedbackListResponse = {
  feedback: FeedbackRecord[];
  summary?: FeedbackSummary;
};

export type SubmitFeedbackResponse = {
  feedbackId?: string;
  feedback_id?: string;
  sentiment?: string;
  submittedAt?: string;
};

export async function fetchFeedbackForService(serviceAccessCode?: string): Promise<FeedbackListResponse> {
  const params = serviceAccessCode ? { service_access_code: serviceAccessCode } : undefined;
  const res = await apiClient.get<FeedbackListResponse>("/feedback", { params });
  return res.data;
}

export async function submitFeedback(
  bookingReferenceCode: string,
  rating: number,
  comment: string
): Promise<SubmitFeedbackResponse> {
  const res = await apiClient.post<SubmitFeedbackResponse>("/feedback", {
    booking_reference_code: bookingReferenceCode,
    rating,
    comment
  });
  return res.data;
}

