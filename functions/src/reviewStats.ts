export type ReviewStatus = "PENDING" | "APPROVED" | "HIDDEN";

export interface ReviewDocLike {
  rating?: unknown;
  status?: unknown;
}

export interface ReviewStatsSummary {
  totalReviews: number;
  approvedCount: number;
  pendingCount: number;
  hiddenCount: number;
  approvedRatingSum: number;
  averageApprovedRating: number;
  star5Count: number;
  star4Count: number;
  star3Count: number;
  star2Count: number;
  star1Count: number;
}

export function emptyReviewStats(): ReviewStatsSummary {
  return {
    totalReviews: 0,
    approvedCount: 0,
    pendingCount: 0,
    hiddenCount: 0,
    approvedRatingSum: 0,
    averageApprovedRating: 0,
    star5Count: 0,
    star4Count: 0,
    star3Count: 0,
    star2Count: 0,
    star1Count: 0,
  };
}

function normalizeStatus(raw: unknown): ReviewStatus {
  const s = typeof raw === "string" ? raw.trim().toUpperCase() : "";
  if (s === "APPROVED") return "APPROVED";
  if (s === "HIDDEN") return "HIDDEN";
  return "PENDING";
}

function normalizeRating(raw: unknown): number | null {
  const n = typeof raw === "number" ? raw : NaN;
  if (!Number.isInteger(n) || n < 1 || n > 5) return null;
  return n;
}

function applyContribution(
  stats: ReviewStatsSummary,
  doc: ReviewDocLike | null | undefined,
  sign: 1 | -1
): ReviewStatsSummary {
  if (!doc) return stats;
  const next = { ...stats };
  next.totalReviews = Math.max(0, next.totalReviews + sign);
  const status = normalizeStatus(doc.status);
  if (status === "PENDING") {
    next.pendingCount = Math.max(0, next.pendingCount + sign);
  } else if (status === "HIDDEN") {
    next.hiddenCount = Math.max(0, next.hiddenCount + sign);
  } else {
    next.approvedCount = Math.max(0, next.approvedCount + sign);
    const rating = normalizeRating(doc.rating);
    if (rating !== null) {
      next.approvedRatingSum = Math.max(0, next.approvedRatingSum + sign * rating);
      if (rating === 5) next.star5Count = Math.max(0, next.star5Count + sign);
      if (rating === 4) next.star4Count = Math.max(0, next.star4Count + sign);
      if (rating === 3) next.star3Count = Math.max(0, next.star3Count + sign);
      if (rating === 2) next.star2Count = Math.max(0, next.star2Count + sign);
      if (rating === 1) next.star1Count = Math.max(0, next.star1Count + sign);
    }
  }
  next.averageApprovedRating =
    next.approvedCount > 0 ? next.approvedRatingSum / next.approvedCount : 0;
  return next;
}

/**
 * Pure transactional state transition helper for `onDocumentWritten("appReviews/{userId}")`.
 * Handles create, edit (including rating changes), status moderation, and delete atomically.
 * Average and star distribution strictly include APPROVED reviews only.
 */
export function applyReviewStatsTransition(
  current: Partial<ReviewStatsSummary> | null | undefined,
  beforeDoc: ReviewDocLike | null | undefined,
  afterDoc: ReviewDocLike | null | undefined
): ReviewStatsSummary {
  const base: ReviewStatsSummary = {
    ...emptyReviewStats(),
    ...(current ?? {}),
  };
  const removed = applyContribution(base, beforeDoc, -1);
  return applyContribution(removed, afterDoc, 1);
}
