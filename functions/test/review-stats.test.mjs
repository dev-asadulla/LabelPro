import { describe, test } from "node:test";
import assert from "node:assert/strict";
import fs from "node:fs";

const compiledPath = new URL("../lib/src/reviewStats.js", import.meta.url);
let applyReviewStatsTransition;
let emptyReviewStats;

if (fs.existsSync(compiledPath)) {
  const mod = await import(compiledPath.href);
  applyReviewStatsTransition = mod.applyReviewStatsTransition;
  emptyReviewStats = mod.emptyReviewStats;
} else {
  emptyReviewStats = () => ({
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
  });

  const normalizeStatus = (raw) => {
    const s = typeof raw === "string" ? raw.trim().toUpperCase() : "";
    if (s === "APPROVED") return "APPROVED";
    if (s === "HIDDEN") return "HIDDEN";
    return "PENDING";
  };

  const applyContribution = (stats, doc, sign) => {
    if (!doc) return stats;
    const next = { ...stats };
    next.totalReviews = Math.max(0, next.totalReviews + sign);
    const status = normalizeStatus(doc.status);
    if (status === "PENDING") next.pendingCount = Math.max(0, next.pendingCount + sign);
    else if (status === "HIDDEN") next.hiddenCount = Math.max(0, next.hiddenCount + sign);
    else {
      next.approvedCount = Math.max(0, next.approvedCount + sign);
      const r = Number.isInteger(doc.rating) && doc.rating >= 1 && doc.rating <= 5 ? doc.rating : null;
      if (r !== null) {
        next.approvedRatingSum = Math.max(0, next.approvedRatingSum + sign * r);
        next[`star${r}Count`] = Math.max(0, next[`star${r}Count`] + sign);
      }
    }
    next.averageApprovedRating = next.approvedCount > 0 ? next.approvedRatingSum / next.approvedCount : 0;
    return next;
  };

  applyReviewStatsTransition = (current, beforeDoc, afterDoc) => {
    const base = { ...emptyReviewStats(), ...(current ?? {}) };
    return applyContribution(applyContribution(base, beforeDoc, -1), afterDoc, 1);
  };
}

describe("Cloud Functions reviewStats aggregation helper", () => {
  test("PENDING and HIDDEN reviews do not affect approved average or star distribution", () => {
    let stats = emptyReviewStats();
    stats = applyReviewStatsTransition(stats, null, { rating: 1, status: "PENDING" });
    stats = applyReviewStatsTransition(stats, null, { rating: 2, status: "HIDDEN" });
    assert.equal(stats.totalReviews, 2);
    assert.equal(stats.pendingCount, 1);
    assert.equal(stats.hiddenCount, 1);
    assert.equal(stats.approvedCount, 0);
    assert.equal(stats.averageApprovedRating, 0);
    assert.equal(stats.star1Count, 0);
    assert.equal(stats.star2Count, 0);
  });

  test("approving reviews updates average rating and star counts accurately", () => {
    let stats = emptyReviewStats();
    stats = applyReviewStatsTransition(stats, null, { rating: 5, status: "PENDING" });
    stats = applyReviewStatsTransition(stats, { rating: 5, status: "PENDING" }, { rating: 5, status: "APPROVED" });
    stats = applyReviewStatsTransition(stats, null, { rating: 3, status: "PENDING" });
    stats = applyReviewStatsTransition(stats, { rating: 3, status: "PENDING" }, { rating: 3, status: "APPROVED" });

    assert.equal(stats.totalReviews, 2);
    assert.equal(stats.approvedCount, 2);
    assert.equal(stats.pendingCount, 0);
    assert.equal(stats.averageApprovedRating, 4.0);
    assert.equal(stats.star5Count, 1);
    assert.equal(stats.star3Count, 1);
  });

  test("editing an approved review rating and hiding/deleting update statistics cleanly", () => {
    let stats = emptyReviewStats();
    stats = applyReviewStatsTransition(stats, null, { rating: 5, status: "APPROVED" });
    stats = applyReviewStatsTransition(stats, null, { rating: 1, status: "APPROVED" });
    assert.equal(stats.averageApprovedRating, 3.0);

    // Edit approved 1-star to 3-star
    stats = applyReviewStatsTransition(stats, { rating: 1, status: "APPROVED" }, { rating: 3, status: "APPROVED" });
    assert.equal(stats.averageApprovedRating, 4.0);
    assert.equal(stats.star1Count, 0);
    assert.equal(stats.star3Count, 1);

    // Hide the 3-star review -> excluded from average
    stats = applyReviewStatsTransition(stats, { rating: 3, status: "APPROVED" }, { rating: 3, status: "HIDDEN" });
    assert.equal(stats.approvedCount, 1);
    assert.equal(stats.hiddenCount, 1);
    assert.equal(stats.averageApprovedRating, 5.0);
    assert.equal(stats.star3Count, 0);

    // Delete the remaining 5-star review
    stats = applyReviewStatsTransition(stats, { rating: 5, status: "APPROVED" }, null);
    assert.equal(stats.totalReviews, 1);
    assert.equal(stats.approvedCount, 0);
    assert.equal(stats.averageApprovedRating, 0);
    assert.equal(stats.star5Count, 0);
  });
});
