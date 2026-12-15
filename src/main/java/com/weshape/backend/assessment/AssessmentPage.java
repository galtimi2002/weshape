package com.weshape.backend.assessment;

import java.util.List;

/**
 * One page of the signed-in person's assessments, newest first: at most {@link #pageSize} of them, and how many
 * there are in all (with the search, how many match), so the list can show the pages (Gál Timea, 2026-12-15).
 *
 * @param items    the assessments on this page, without their answers
 * @param total    how many there are in all (or match the search)
 * @param page     this page, from 0
 * @param pageSize at most this many on a page
 */
public record AssessmentPage(List<AssessmentDto> items, long total, int page, int pageSize) {
}
