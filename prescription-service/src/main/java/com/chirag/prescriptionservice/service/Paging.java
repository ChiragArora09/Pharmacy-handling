package com.chirag.prescriptionservice.service;

// Keeps page numbers and page sizes sane, so a typo in the URL (page=-1, size=100000) cannot cause an
// error or load the whole table.
final class Paging {

    static final int MAX_SIZE = 100;

    private Paging() {
    }

    // Pages count from 0. Anything below 0 becomes 0.
    static int page(int page) {
        return Math.max(0, page);
    }

    // At least 1 and at most 100.
    static int size(int size) {
        return Math.min(MAX_SIZE, Math.max(1, size));
    }
}
